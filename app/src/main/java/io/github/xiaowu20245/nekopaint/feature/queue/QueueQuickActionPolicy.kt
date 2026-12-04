package io.github.xiaowu20245.nekopaint.feature.queue

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.common.toNekoMessage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 队列快捷操作（重新生成上次 / 修改 / 中断并重新生成）的纯选择规则。
 */
internal object QueueQuickActionPolicy {

    /** 只有带有效模板与参数快照、且未被新记录接管的本机任务才可重新生成或回填修改。 */
    fun canRegenerate(task: TaskRecord?): Boolean =
        task != null &&
            task.templateId.isNotBlank() &&
            task.values.isNotEmpty() &&
            task.supersededBy == null

    /** 返回当前服务器下最近一次提交的可重放本机任务。 */
    fun latestRegeneratableTask(tasks: List<TaskRecord>): TaskRecord? =
        tasks.asSequence()
            .filter(::canRegenerate)
            .maxWithOrNull(
                compareBy<TaskRecord>(
                    { maxOf(it.submittedAt, it.requestedAt ?: 0L) },
                    { it.submittedAt },
                ),
            )
}

/**
 * 队列页“重新生成上次”与“中断并重新生成”的独立协程控制器。
 *
 * 运行在 operationScope，保证用户切页或退出弹窗后操作仍完整收敛；
 * 通过 [submitting] 防重入，避免双击触发重复提交。
 */
internal class QueueQuickActionController(
    private val scope: CoroutineScope,
    private val resubmit: suspend (TaskRecord) -> WorkflowSubmitResult,
    private val interrupt: suspend (String) -> Result<Unit>,
    private val refresh: () -> Unit,
    private val onNotice: (QueueNotice) -> Unit,
) {
    private val _submitting = MutableStateFlow(false)
    val submitting: StateFlow<Boolean> = _submitting.asStateFlow()

    fun regenerate(task: TaskRecord) {
        if (_submitting.value) return
        if (!QueueQuickActionPolicy.canRegenerate(task)) {
            onNotice(QueueNotice.Message(NekoMessage(NekoMessageKey.WORKFLOW_RECORD_NO_VALUES)))
            return
        }
        _submitting.value = true
        scope.launch {
            var notice: QueueNotice? = null
            try {
                notice = mapRegenerateResult(
                    result = resubmit(task),
                    afterInterrupt = false,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                notice = QueueNotice.Message(
                    throwable.toNekoMessage(NekoMessageKey.GENERIC_ERROR),
                )
            } finally {
                _submitting.value = false
                notice?.let(onNotice)
            }
            runCatching { refresh() }
        }
    }

    /**
     * 先串行中断当前任务，确认中断请求成功后再以新随机种子重新提交，
     * 避免并发竞态或在中断失败时意外堆叠重复任务。
     */
    fun interruptAndRegenerate(promptId: String, task: TaskRecord) {
        if (_submitting.value) return
        if (!QueueQuickActionPolicy.canRegenerate(task)) {
            onNotice(QueueNotice.Message(NekoMessage(NekoMessageKey.WORKFLOW_RECORD_NO_VALUES)))
            return
        }
        _submitting.value = true
        scope.launch {
            var notice: QueueNotice? = null
            try {
                val interruptResult = interrupt(promptId)
                val interruptError = interruptResult.exceptionOrNull()
                notice = if (interruptError != null) {
                    QueueNotice.InterruptFailed(
                        interruptError.toNekoMessage(NekoMessageKey.QUEUE_INTERRUPT_FAILED),
                    )
                } else {
                    mapRegenerateResult(
                        result = resubmit(task),
                        afterInterrupt = true,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                notice = QueueNotice.Message(
                    throwable.toNekoMessage(NekoMessageKey.GENERIC_ERROR),
                )
            } finally {
                _submitting.value = false
                notice?.let(onNotice)
            }
            runCatching { refresh() }
        }
    }

    private fun mapRegenerateResult(
        result: WorkflowSubmitResult,
        afterInterrupt: Boolean,
    ): QueueNotice = when (result) {
        is WorkflowSubmitResult.Success -> if (afterInterrupt) {
            QueueNotice.InterruptRegenerated(
                promptId = result.promptId,
                warning = result.localRecordWarning,
            )
        } else {
            QueueNotice.Regenerated(
                promptId = result.promptId,
                warning = result.localRecordWarning,
            )
        }

        else -> queueRetryNotice(result)
    }
}
