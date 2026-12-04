package io.github.xiaowu20245.nekopaint.feature.chat

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.NodeInstallPackage
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.ServerBinding
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.QueueRepository
import io.github.xiaowu20245.nekopaint.data.repository.SubmissionRunContext
import io.github.xiaowu20245.nekopaint.data.repository.TaskManager
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitResult
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitter
import kotlinx.serialization.Serializable
import java.math.BigDecimal

@Serializable
enum class ChatTaskAction(val apiValue: String) {
    RETRY("retry"),
    INTERRUPT("interrupt"),
    DELETE("delete"),
    SUBMIT("submit"),
    BATCH_RETRY("batch_retry"),
    BATCH_DELETE("batch_delete"),
    INSTALL_NODES("install_nodes"),
    ;

    companion object {
        fun fromApiValue(value: String?): ChatTaskAction? =
            entries.firstOrNull { it.apiValue == value }
    }
}

@Serializable
enum class ChatActionState {
    PENDING,
    EXECUTING,
    SUCCESS,
    FAILED,
    CANCELLED,
}

@Serializable
data class ChatPromptOption(
    val id: String,
    val label: String,
    val nodeId: String,
)

@Serializable
data class ChatSubmissionParameter(
    val candidateId: String,
    val value: String,
)

@Serializable
data class ChatParameterOverride(
    val candidateId: String,
    val label: String,
    val oldValue: String,
    val newValue: String,
)

@Serializable
enum class ChatTaskSource {
    LOCAL,
    OTHER,
    UNKNOWN,
}

internal fun sourceFor(
    task: TaskRecord?,
    queueClientId: String?,
    localClientId: String?,
): ChatTaskSource {
    // 其他客户端任务通常只存在于 Queue，没有本地 TaskRecord；必须回退队列 clientId。
    val sourceClient = task?.clientId?.trim().orEmpty()
        .ifBlank { queueClientId?.trim().orEmpty() }
    val local = localClientId?.trim().orEmpty()
    return when {
        sourceClient.isBlank() || local.isBlank() -> ChatTaskSource.UNKNOWN
        sourceClient == local -> ChatTaskSource.LOCAL
        else -> ChatTaskSource.OTHER
    }
}

@Serializable
data class ChatBatchTarget(
    val promptId: String,
    val title: String,
    val status: String,
    val source: ChatTaskSource = ChatTaskSource.UNKNOWN,
)

@Serializable
data class ChatActionProposal(
    val id: String,
    /** 动作所属会话；旧数据为空时按当前会话兼容。 */
    val sessionId: String? = null,
    val action: ChatTaskAction,
    val promptId: String,
    val title: String,
    val status: String,
    val source: ChatTaskSource = ChatTaskSource.UNKNOWN,
    val state: ChatActionState = ChatActionState.PENDING,
    val resultMessage: String? = null,
    val workflowId: String? = null,
    val promptText: String? = null,
    val promptCandidateId: String? = null,
    val promptCandidateLabel: String? = null,
    val promptOptions: List<ChatPromptOption> = emptyList(),
    val parameterOverrides: List<ChatParameterOverride> = emptyList(),
    val presetSaved: Boolean = false,
    val presetName: String? = null,
    val presetSaving: Boolean = false,
    val presetError: String? = null,
    val batchTargets: List<ChatBatchTarget> = emptyList(),
    val installPackages: List<NodeInstallPackage> = emptyList(),
    val unresolvedNodeTypes: List<String> = emptyList(),
    val missingNodeTypeCount: Int = 0,
    val restartAfterInstall: Boolean = true,
    /** 生成安装建议时绑定的服务器；旧建议为 null，必须重新生成。 */
    val binding: ServerBinding? = null,
) {
    val shortId: String
        get() = if (promptId.length <= 8) promptId else promptId.take(8)

    val hasOtherClientSource: Boolean
        get() = source == ChatTaskSource.OTHER ||
            batchTargets.any { it.source == ChatTaskSource.OTHER }

    val requiresOtherClientConfirmation: Boolean
        get() = hasOtherClientSource && action in setOf(
            ChatTaskAction.INTERRUPT,
            ChatTaskAction.DELETE,
            ChatTaskAction.BATCH_DELETE,
        )
}

/**
 * 校验模型提交的参数覆盖，只允许非提示词、非只读、非图片字段，并检查类型与范围。
 */
internal fun validateParameterOverrides(
    template: WorkflowTemplate,
    requests: List<ChatSubmissionParameter>,
): Result<List<ChatParameterOverride>> {
    if (requests.size > MAX_PARAMETER_OVERRIDES) {
        return Result.failure(
            IllegalStateException("一次最多覆盖 $MAX_PARAMETER_OVERRIDES 个参数"),
        )
    }
    val seen = mutableSetOf<String>()
    val overrides = mutableListOf<ChatParameterOverride>()
    requests.forEach { request ->
        val candidateId = request.candidateId.trim()
        if (candidateId.isEmpty()) {
            return Result.failure(IllegalStateException("参数 ID 不能为空"))
        }
        if (!seen.add(candidateId)) {
            return Result.failure(IllegalStateException("参数重复：$candidateId"))
        }
        val candidate = template.candidates.firstOrNull { it.id == candidateId }
            ?: return Result.failure(IllegalStateException("未知参数：$candidateId"))
        if (candidate.readOnly) {
            return Result.failure(
                IllegalStateException("参数「${candidate.label}」是只读的"),
            )
        }
        if (candidate.group == ParameterGroup.PROMPT) {
            return Result.failure(
                IllegalStateException("提示词请使用 prompt 字段，不要放进 parameters"),
            )
        }
        if (candidate.type == ParameterType.IMAGE) {
            return Result.failure(IllegalStateException("暂不支持覆盖图片参数"))
        }
        val normalized = normalizeParameterValue(candidate, request.value)
            ?: return Result.failure(
                IllegalStateException(
                    "参数「${candidate.label}」的值「${request.value.take(40)}」不符合要求",
                ),
            )
        overrides += ChatParameterOverride(
            candidateId = candidate.id,
            label = candidate.label,
            oldValue = candidate.value,
            newValue = normalized,
        )
    }
    return Result.success(overrides)
}

internal fun applyParameterOverrides(
    original: WorkflowTemplate,
    target: WorkflowTemplate,
    overrides: List<ChatParameterOverride>,
): Result<WorkflowTemplate> {
    val validated = validateParameterOverrides(
        template = original,
        requests = overrides.map { override ->
            ChatSubmissionParameter(
                candidateId = override.candidateId,
                value = override.newValue,
            )
        },
    ).getOrElse { return Result.failure(it) }
    val byId = validated.associateBy { it.candidateId }
    return Result.success(
        target.copy(
            candidates = target.candidates.map { candidate ->
                byId[candidate.id]?.let { override ->
                    candidate.copy(value = override.newValue, selected = true)
                } ?: candidate
            },
        ),
    )
}

internal fun renderParameterSchema(
    template: WorkflowTemplate,
    includeAdvanced: Boolean,
): String = buildString {
    appendLine("本地状态：工作流参数")
    appendLine("模板：${template.name}（${template.compatibility?.mode ?: WorkflowMode.UNKNOWN}）")
    appendLine("格式：candidateId | 标签 | 类型 | 当前值 | 约束")
    val parameters = template.candidates
        .asSequence()
        .filter { candidate ->
            !candidate.readOnly &&
                candidate.group != ParameterGroup.PROMPT &&
                candidate.type != ParameterType.IMAGE &&
                (
                    includeAdvanced ||
                        (candidate.group != ParameterGroup.ADVANCED &&
                            candidate.group != ParameterGroup.OTHER)
                    )
        }
        .take(MAX_PARAMETER_SCHEMA_ENTRIES)
        .toList()
    if (parameters.isEmpty()) {
        appendLine("没有可覆盖的参数。")
    } else {
        parameters.forEach { candidate ->
            append("- ${candidate.id} | ${candidate.label} | ${candidate.type.name} | ")
            append(candidate.value.replace(Regex("\\s+"), " ").take(80))
            parameterConstraintText(candidate)?.let { append(" | $it") }
            appendLine()
        }
    }
    append("覆盖参数时使用 candidateId 和字符串值，不要编造未列出的参数。")
}

private fun normalizeParameterValue(
    candidate: ParameterCandidate,
    rawValue: String,
): String? {
    val value = rawValue.trim()
    if (value.length > MAX_PARAMETER_VALUE_LENGTH) return null
    return when (candidate.type) {
        ParameterType.INT -> {
            if (!INTEGER_PATTERN.matches(value)) return null
            val number = value.toLongOrNull() ?: return null
            value.takeIf { withinConstraints(BigDecimal.valueOf(number), candidate) }
        }

        ParameterType.FLOAT -> {
            if (value.toDoubleOrNull()?.isFinite() != true) return null
            val number = value.toBigDecimalOrNull() ?: return null
            value.takeIf { withinConstraints(number, candidate) }
        }

        ParameterType.BOOLEAN -> value.lowercase().takeIf { it == "true" || it == "false" }

        ParameterType.ENUM -> candidate.constraints.options
            .firstOrNull { option -> option.equals(value, ignoreCase = true) }

        ParameterType.TEXT,
        ParameterType.MULTILINE_TEXT -> value

        ParameterType.IMAGE,
        ParameterType.LORA_STACK,
        ParameterType.UNKNOWN -> null
    }
}

private fun withinConstraints(
    value: BigDecimal,
    candidate: ParameterCandidate,
): Boolean {
    candidate.constraints.min?.takeIf { it.isFinite() }?.let { min ->
        if (value < BigDecimal.valueOf(min)) return false
    }
    candidate.constraints.max?.takeIf { it.isFinite() }?.let { max ->
        if (value > BigDecimal.valueOf(max)) return false
    }
    return true
}

private fun parameterConstraintText(candidate: ParameterCandidate): String? = buildList {
    val constraints = candidate.constraints
    if (constraints.min != null || constraints.max != null) {
        add("范围=${constraints.min ?: "-"}..${constraints.max ?: "-"}")
    }
    if (constraints.options.isNotEmpty()) {
        val options = constraints.options.take(8).joinToString(", ")
        val suffix = if (constraints.options.size > 8) ", ..." else ""
        add("选项=$options$suffix")
    }
}.takeIf { it.isNotEmpty() }?.joinToString("; ")

private val INTEGER_PATTERN = Regex("^-?\\d+$")
private const val MAX_PARAMETER_OVERRIDES = 20
private const val MAX_PARAMETER_VALUE_LENGTH = 2000
private const val MAX_PARAMETER_SCHEMA_ENTRIES = 80
internal const val MAX_PRESET_NAME_LENGTH = 60
internal const val MAX_BATCH_TASKS = 10

/**
 * 把模型的动作建议转换成经过本地校验的确认卡片，并在用户确认后执行。
 *
 * 校验与执行都重新读取任务数据源的实时状态，不信任模型提供的任务名或状态。
 */
interface ChatTaskActionDataSource {
    val localClientId: String?

    /** Queue-only 任务没有本地 TaskRecord 时用于判断来源。 */
    fun queueClientId(promptId: String): String?

    fun findTask(promptId: String): TaskRecord?

    fun findHistory(promptId: String): HistoryEntry?

    fun isRunning(promptId: String): Boolean

    fun isPending(promptId: String): Boolean

    suspend fun resubmit(task: TaskRecord): WorkflowSubmitResult

    suspend fun interrupt(promptId: String): Result<Unit>

    suspend fun deletePending(promptId: String): Result<Unit>

    suspend fun listTemplates(): List<WorkflowTemplate>

    suspend fun getTemplate(templateId: String): WorkflowTemplate?

    suspend fun submit(template: WorkflowTemplate): WorkflowSubmitResult

    suspend fun submit(
        template: WorkflowTemplate,
        overrides: List<ParameterCandidate>,
        context: SubmissionRunContext,
    ): WorkflowSubmitResult = submit(template)

    suspend fun updateTemplate(template: WorkflowTemplate): Result<Unit>

    fun refresh()
}

class DefaultChatTaskActionDataSource(
    private val taskManager: TaskManager,
    private val workflowRepository: WorkflowRepository,
    private val queueRepository: QueueRepository,
    private val submitter: WorkflowSubmitter,
) : ChatTaskActionDataSource {

    override val localClientId: String?
        get() = taskManager.localClientId.value

    override fun queueClientId(promptId: String): String? {
        val queue = taskManager.queue.value ?: return null
        return (queue.running.firstOrNull { it.promptId == promptId }
            ?: queue.pending.firstOrNull { it.promptId == promptId })
            ?.clientId
    }

    override fun findTask(promptId: String): TaskRecord? =
        taskManager.tasks.value.firstOrNull { it.promptId == promptId }

    override fun findHistory(promptId: String): HistoryEntry? =
        taskManager.history.value.firstOrNull { it.promptId == promptId }

    override fun isRunning(promptId: String): Boolean =
        taskManager.queue.value?.running?.any { it.promptId == promptId } == true

    override fun isPending(promptId: String): Boolean =
        taskManager.queue.value?.pending?.any { it.promptId == promptId } == true

    override suspend fun resubmit(task: TaskRecord): WorkflowSubmitResult =
        workflowRepository.resubmit(task)

    override suspend fun interrupt(promptId: String): Result<Unit> =
        queueRepository.interrupt(promptId)

    override suspend fun deletePending(promptId: String): Result<Unit> =
        queueRepository.deletePending(promptId)

    override suspend fun listTemplates(): List<WorkflowTemplate> =
        workflowRepository.listTemplates()

    override suspend fun getTemplate(templateId: String): WorkflowTemplate? =
        workflowRepository.getTemplate(templateId)

    override suspend fun submit(template: WorkflowTemplate): WorkflowSubmitResult =
        submitter.submit(template)

    override suspend fun submit(
        template: WorkflowTemplate,
        overrides: List<ParameterCandidate>,
        context: SubmissionRunContext,
    ): WorkflowSubmitResult = submitter.submit(
        template = template,
        overrides = overrides,
        seedStrategy = SeedStrategy.FIXED,
        context = context,
    )

    override suspend fun updateTemplate(template: WorkflowTemplate): Result<Unit> =
        runCatching { workflowRepository.updateTemplate(template) }

    override fun refresh() {
        taskManager.refreshSilently()
    }
}
