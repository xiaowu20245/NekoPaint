package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowModelMatcher
import io.github.xiaowu20245.nekopaint.core.workflow.ModelInputResolver
import io.github.xiaowu20245.nekopaint.data.repository.ModelFolderResult
import io.github.xiaowu20245.nekopaint.data.repository.ModelsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 工作流模型/LoRA 候选项的纯合并规则，便于单测验证。
 */
internal object WorkflowModelOptionsPolicy {

    fun foldersFor(template: WorkflowTemplate): Map<String, String> =
        template.candidates.mapNotNull { candidate ->
            ModelInputResolver.folderFor(candidate.classType, candidate.inputName)
                ?.let { candidate.id to it }
        }.toMap()

    fun applyResult(
        template: WorkflowTemplate,
        folderByCandidate: Map<String, String>,
        result: ModelFolderResult,
    ): WorkflowTemplate = template.copy(
        candidates = template.candidates.map { candidate ->
            val folder = folderByCandidate[candidate.id] ?: return@map candidate
            val snapshot = result.folders[folder] ?: return@map candidate
            val remote = snapshot.models
            val preferredUnet = currentUnetHint(template, folderByCandidate, result)
            val resolvedValue = if (candidate.value.isBlank() && remote.isNotEmpty()) {
                pickDefaultModelForFolder(
                    folder = folder,
                    remote = remote,
                    preferredUnet = preferredUnet,
                )
            } else {
                candidate.value
            }
            val options = when {
                remote.isEmpty() -> candidate.constraints.options
                // LoRA 堆的值是 JSON，不能当成当前文件名塞进候选列表。
                candidate.type == ParameterType.LORA_STACK ||
                    candidate.inputName == "lora_str" -> remote.distinct()

                else -> (
                    listOf(resolvedValue).filter { it.isNotBlank() } +
                        remote +
                        candidate.constraints.options
                    ).distinct()
            }
            candidate.copy(
                value = resolvedValue,
                constraints = candidate.constraints.copy(
                    options = options,
                    optionsSource = snapshot.source.name,
                ),
            )
        },
    )

    private fun currentUnetHint(
        template: WorkflowTemplate,
        folderByCandidate: Map<String, String>,
        result: ModelFolderResult,
    ): String? = template.candidates
        .firstOrNull { folderByCandidate[it.id] == "diffusion_models" && it.value.isNotBlank() }
        ?.value
        ?: result.folders["diffusion_models"]?.models
            ?.let(BuiltinWorkflowModelMatcher::pickPreferredUnet)

    private fun pickDefaultModelForFolder(
        folder: String,
        remote: List<String>,
        preferredUnet: String?,
    ): String = when (folder) {
        "checkpoints" -> BuiltinWorkflowModelMatcher.pickPreferredCheckpoint(remote).orEmpty()
        "diffusion_models" -> BuiltinWorkflowModelMatcher.pickPreferredUnet(remote).orEmpty()
        "text_encoders" -> BuiltinWorkflowModelMatcher.pickPreferredClip(remote, preferredUnet = preferredUnet).orEmpty()
        "vae" -> BuiltinWorkflowModelMatcher.pickPreferredVae(remote, preferredUnet = preferredUnet).orEmpty()
        else -> ""
    }

    /**
     * 切换预设、保存预设或手动绑定返回磁盘模板后，保留内存中已拉取的最新模型选项，
     * 避免被磁盘里上次保存的旧 options 快照覆盖。
     */
    fun preserveOptions(
        previous: WorkflowTemplate?,
        incoming: WorkflowTemplate,
    ): WorkflowTemplate {
        if (previous == null || previous.id != incoming.id) return incoming
        val previousById = previous.candidates.associateBy { it.id }
        return incoming.copy(
            candidates = incoming.candidates.map { candidate ->
                val old = previousById[candidate.id] ?: return@map candidate
                val keepSource = old.constraints.optionsSource != null
                val keepOptions = old.constraints.options.isNotEmpty() &&
                    (keepSource || candidate.constraints.options.isEmpty())
                if (!keepSource && !keepOptions) return@map candidate
                val mergedOptions = when {
                    !keepOptions -> candidate.constraints.options
                    candidate.type == ParameterType.LORA_STACK ||
                        candidate.inputName == "lora_str" -> old.constraints.options

                    candidate.value.isNotBlank() &&
                        candidate.value !in old.constraints.options ->
                        listOf(candidate.value) + old.constraints.options

                    else -> old.constraints.options
                }
                candidate.copy(
                    constraints = candidate.constraints.copy(
                        options = mergedOptions,
                        optionsSource = old.constraints.optionsSource
                            ?: candidate.constraints.optionsSource,
                    ),
                )
            },
        )
    }
}

/**
 * 负责工作流详情页的模型与 LoRA 列表加载、手动/前台刷新与并发防重入。
 */
internal class WorkflowModelOptionsController(
    private val state: MutableStateFlow<WorkflowDetailUiState>,
    private val modelsRepository: ModelsRepository,
    private val scope: CoroutineScope,
    private val initialDelayMs: Long,
) {
    private var activeJob: Job? = null
    private var activeToken = 0L

    fun loadInitial(template: WorkflowTemplate) {
        load(template = template, delayMs = initialDelayMs)
    }

    fun refresh() {
        val current = state.value.template ?: return
        load(template = current, delayMs = 0L)
    }

    private fun load(template: WorkflowTemplate, delayMs: Long) {
        val folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(template)
        val needsDynamicLoras = template.compatibility?.dynamicLoraTarget != null
        val requestedFolders = folderByCandidate.values.toMutableSet().apply {
            if (needsDynamicLoras) add("loras")
        }
        if (requestedFolders.isEmpty()) return
        if (activeJob?.isActive == true) {
            if (delayMs > 0L) return
            // 手动/切前台立即刷新优先于尚未结束的旧请求。
            activeJob?.cancel()
        }
        val token = ++activeToken
        activeJob = scope.launch {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            state.update { it.copy(refreshingModels = true) }
            try {
                val result = modelsRepository.load(requestedFolders)
                if (token != activeToken) return@launch
                val loraSnapshot = result.folders["loras"]
                state.update { current ->
                    val latest = current.template ?: return@update current
                    if (latest.id != template.id) return@update current
                    current.copy(
                        template = WorkflowModelOptionsPolicy.applyResult(
                            template = latest,
                            folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(latest),
                            result = result,
                        ),
                        dynamicLoraOptions = loraSnapshot?.models
                            ?.filterNot { it == "None" || it.isBlank() }
                            ?.distinct()
                            ?.takeIf { it.isNotEmpty() }
                            ?: current.dynamicLoraOptions,
                        dynamicLoraOptionsSource = loraSnapshot?.source?.name
                            ?: current.dynamicLoraOptionsSource,
                    )
                }
            } finally {
                if (token == activeToken) {
                    state.update { it.copy(refreshingModels = false) }
                }
            }
        }
    }
}
