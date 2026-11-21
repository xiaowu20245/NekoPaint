package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 历史记录/未知结果的重提交编排。
 *
 * 保留原 promptId 的幂等约束由 submitSelected 与本类共同保证。
 */
internal interface WorkflowSubmitSelected {
    suspend fun submit(
        template: WorkflowTemplate,
        selected: List<ParameterCandidate>,
        context: SubmissionRunContext = SubmissionRunContext(),
        existingPromptId: String? = null,
        preservedRequestedPromptId: String? = null,
    ): WorkflowSubmitResult
}

internal class WorkflowRetryService(
    private val templateStore: WorkflowTemplateStore,
    private val taskRecordRepository: TaskRecordRepository,
    private val activeServerIdProvider: suspend () -> String?,
    private val submitSelected: WorkflowSubmitSelected,
) {

    suspend fun resubmit(task: TaskRecord): WorkflowSubmitResult = withContext(Dispatchers.IO) {
        if (task.values.isEmpty()) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_RECORD_NO_VALUES),
            )
        }
        val template = templateStore.getTemplate(task.templateId)
            ?: return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_TEMPLATE_NOT_FOUND),
            )
        val selected = template.candidates.mapNotNull { candidate ->
            val value = task.values[candidate.id] ?: return@mapNotNull null
            if (candidate.readOnly) null else candidate.copy(value = value, selected = true)
        }
        if (selected.isEmpty()) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_PARAMS_CHANGED),
            )
        }
        submitSelected.submit(template, selected)
    }

    /**
     * 结果未知时复用原 promptId 重试，避免服务器实际已受理却生成第二个任务。
     *
     * 历史记录里的“再次生成”仍然走 [resubmit] 并使用新 attempt。
     */
    suspend fun retryUnknown(task: TaskRecord): WorkflowSubmitResult = withContext(Dispatchers.IO) {
        val serverId = task.serverId.ifBlank {
            runCatching { activeServerIdProvider() }.getOrNull().orEmpty()
        }
        if (serverId.isBlank()) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.SERVER_NOT_CONFIGURED),
            )
        }
        // 队列/历史可能已把该记录升级；必须用磁盘当前状态而不是调用方持有的旧对象。
        val current = taskRecordRepository.get(serverId, task.promptId)
            ?: return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_TASK_RECORD_MISSING),
            )
        if (current.supersededBy != null) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(
                    NekoMessageKey.WORKFLOW_TASK_SUPERSEDED,
                    listOf(current.supersededBy.take(8)),
                ),
            )
        }
        if (current.status != TaskStatus.UNKNOWN && current.status != TaskStatus.SUBMITTING) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(
                    NekoMessageKey.WORKFLOW_TASK_NOT_RETRYABLE,
                    listOf(current.status),
                ),
            )
        }
        val requestedPromptId = current.requestedPromptId?.takeIf { it.isNotBlank() }
            ?: current.promptId
        // 只有原始请求记录（promptId == requestedPromptId）才需要向后寻找迁移新记录；
        // 迁移后的新记录本身使用自己的 promptId 重试，不能被旧记录反向阻断。
        if (current.promptId == requestedPromptId) {
            val migrated = taskRecordRepository.list(serverId).firstOrNull { record ->
                record.promptId != current.promptId &&
                    record.requestedPromptId == requestedPromptId
            }
            if (migrated != null) {
                return@withContext WorkflowSubmitResult.Error(
                    NekoMessage(
                        NekoMessageKey.WORKFLOW_TASK_SUPERSEDED,
                        listOf(migrated.promptId.take(8)),
                    ),
                )
            }
        }
        if (current.values.isEmpty()) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_RECORD_NO_VALUES),
            )
        }
        val template = templateStore.getTemplate(current.templateId)
            ?: return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_TEMPLATE_NOT_FOUND),
            )
        val selected = template.candidates.mapNotNull { candidate ->
            val value = current.values[candidate.id] ?: return@mapNotNull null
            if (candidate.readOnly) null else candidate.copy(value = value, selected = true)
        }
        if (selected.isEmpty()) {
            return@withContext WorkflowSubmitResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_PARAMS_CHANGED),
            )
        }
        submitSelected.submit(
            template = template,
            selected = selected,
            context = SubmissionRunContext(
                runIndex = 0,
                batchIndex = current.batchIndex ?: 0,
                batchCount = current.batchCount ?: 1,
            ),
            // 迁移后的新记录必须复用自身 new ID；原始请求两者相同。
            existingPromptId = current.promptId,
            // 但记录里的 requestedPromptId 要保留 old→new 映射，供旧记录阻断使用。
            preservedRequestedPromptId = current.requestedPromptId
                ?.takeIf { it.isNotBlank() }
                ?: current.promptId,
        )
    }

}
