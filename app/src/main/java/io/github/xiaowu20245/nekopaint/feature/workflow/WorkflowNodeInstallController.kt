package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.NodeInstallRepository
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class WorkflowNodeInstallController(
    private val templateId: String,
    private val state: MutableStateFlow<WorkflowDetailUiState>,
    private val nodeState: MutableStateFlow<NodeInstallUiState>,
    private val repository: WorkflowRepository,
    private val nodeInstallRepository: NodeInstallRepository,
    private val compatibilityFresh: () -> Boolean,
    private val scope: CoroutineScope,
) {

    fun openNodeInstall() {
        if (state.value.template == null) return
        nodeState.value = NodeInstallUiState(visible = true, loading = true)
        scope.launch {
            nodeInstallRepository.preparePlan(
                templateId = templateId,
                reanalyze = !compatibilityFresh(),
            ).fold(
                onSuccess = { plan ->
                    nodeState.update {
                        it.copy(
                            loading = false,
                            plan = plan,
                            binding = plan.binding,
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    val message = error.toWorkflowMessage(NekoMessageKey.NODE_INSTALL_CHECK_FAILED)
                    if (message.key == NekoMessageKey.NODE_INSTALL_ALREADY_COMPLETE) {
                        repository.getTemplate(templateId)?.let(::applyCompatibilityUpdate)
                    }
                    nodeState.update {
                        it.copy(
                            loading = false,
                            error = message,
                        )
                    }
                },
            )
        }
    }

    fun dismissNodeInstall() {
        if (nodeState.value.installing) return
        nodeState.value = NodeInstallUiState()
    }

    fun setRestartAfterInstall(value: Boolean) {
        nodeState.update { it.copy(restartAfterInstall = value) }
    }

    fun confirmNodeInstall() {
        val current = nodeState.value
        val plan = current.plan ?: return
        if (current.installing) return
        nodeState.update {
            it.copy(
                installing = true,
                error = null,
                progress = "正在提交安装请求…",
            )
        }
        scope.launch {
            nodeInstallRepository.install(
                plan = plan,
                restartAfterInstall = current.restartAfterInstall,
                onProgress = { message ->
                    nodeState.update { it.copy(progress = message) }
                },
            ).fold(
                onSuccess = { outcome ->
                    outcome.updatedTemplate?.let(::applyCompatibilityUpdate)
                    nodeState.update {
                        it.copy(
                            installing = false,
                            plan = null,
                            binding = current.plan?.binding ?: current.binding,
                            progress = null,
                            result = outcome.summary(),
                            remainingMissing = outcome.remainingMissingNodeTypes,
                        )
                    }
                },
                onFailure = { error ->
                    nodeState.update {
                        it.copy(
                            installing = false,
                            progress = null,
                            error = error.toWorkflowMessage(NekoMessageKey.NODE_INSTALL_FAILED),
                        )
                    }
                },
            )
        }
    }

    fun recheckNodeInstall() {
        val current = nodeState.value
        if (current.installing) return
        nodeState.update {
            it.copy(loading = true, error = null, result = null)
        }
        scope.launch {
            nodeInstallRepository.recheck(templateId, current.recheckBinding()).fold(
                onSuccess = { updated ->
                    applyCompatibilityUpdate(updated)
                    val remaining = updated.missingNodeTypes
                    nodeState.update {
                        it.copy(
                            loading = false,
                            plan = null,
                            result = if (remaining.isEmpty()) {
                                "节点已齐全。"
                            } else {
                                "仍有 ${remaining.size} 个节点缺失：" +
                                    remaining.take(8).joinToString("、")
                            },
                            remainingMissing = remaining,
                        )
                    }
                },
                onFailure = { error ->
                    nodeState.update {
                        it.copy(
                            loading = false,
                            error = error.toWorkflowMessage(
                                NekoMessageKey.NODE_INSTALL_RECHECK_FAILED,
                            ),
                        )
                    }
                },
            )
        }
    }

    private fun applyCompatibilityUpdate(updated: WorkflowTemplate) {
        state.update { state ->
            val current = state.template ?: return@update state
            if (current.id != updated.id) return@update state
            state.copy(
                template = current.copy(
                    missingNodeTypes = updated.missingNodeTypes,
                    catalogChecked = updated.catalogChecked,
                    compatibility = updated.compatibility,
                ),
            )
        }
    }
}
