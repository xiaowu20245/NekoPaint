package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueSnapshot
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskProgress
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * 把 ComfyUI WebSocket 事件折叠为 TaskManager 的进度与任务状态。
 *
 * 调用方仍在 stateMutex 内串行调用；这里只负责事件语义，便于独立测试和主类瘦身。
 */
internal class TaskEventReducer(
    private val tasks: StateFlow<List<TaskRecord>>,
    private val progress: MutableStateFlow<Map<String, TaskProgress>>,
    private val queue: StateFlow<QueueSnapshot?>,
    private val queueRemaining: MutableStateFlow<Int>,
    private val executedNodeIds: MutableMap<String, MutableSet<String>>,
    private val progressController: TaskProgressController,
    private val updateTask: suspend (String, (TaskRecord) -> TaskRecord) -> Unit,
    private val onTaskFinished: (String?, Boolean, String) -> Unit,
    private val refresh: () -> Unit,
    private val onQueueStatus: () -> Unit = {},
) {

    suspend fun handle(event: ComfyEvent) {
        when (event) {
            is ComfyEvent.Status -> {
                val normalized = event.queueRemaining.coerceAtLeast(0)
                val changed = queueRemaining.value != normalized
                queueRemaining.value = normalized
                onQueueStatus()
                val snapshotCount = queue.value?.let { it.running.size + it.pending.size }
                if (changed || (snapshotCount != null && snapshotCount != normalized)) {
                    refresh()
                }
            }

            is ComfyEvent.ExecutionStart -> {
                // 新任务开始，重置节点完成集合，避免 promptId 复用时串数据。
                executedNodeIds[event.promptId] = mutableSetOf()
                updateTask(event.promptId) {
                    it.copy(
                        status = "running",
                        startedAt = it.startedAt ?: System.currentTimeMillis(),
                    )
                }
            }

            is ComfyEvent.Executing -> {
                // node 为 null 表示执行器正在收尾，保留上一个节点的进度即可。
                val nodeId = event.nodeId ?: return
                val label = queueNodeLabel(queue.value, event.promptId, nodeId)
                progress.update { current ->
                    val old = current[event.promptId]
                    current + (
                        event.promptId to progressController.build(
                            promptId = event.promptId,
                            status = "running",
                            currentNode = nodeId,
                            currentNodeLabel = label,
                            value = old?.value,
                            max = old?.max,
                            nodeStartedAt = nextNodeStartedAt(old, nodeId),
                        )
                        )
                }
            }

            is ComfyEvent.Progress -> {
                val label = queueNodeLabel(queue.value, event.promptId, event.nodeId)
                progress.update { current ->
                    val old = current[event.promptId]
                    current + (
                        event.promptId to progressController.build(
                            promptId = event.promptId,
                            status = "running",
                            currentNode = event.nodeId,
                            currentNodeLabel = label,
                            value = event.value,
                            max = event.max,
                            nodeStartedAt = nextNodeStartedAt(old, event.nodeId),
                        )
                        )
                }
            }

            is ComfyEvent.ProgressState -> {
                val completed = executedNodeIds.getOrPut(event.promptId) { mutableSetOf() }
                TaskProgressPolicy.recordProgressState(completed, event.nodes)
                val running = TaskProgressPolicy.runningNode(event.nodes)
                if (running != null) {
                    val label = queueNodeLabel(queue.value, event.promptId, running.nodeId)
                    progress.update { current ->
                        val old = current[event.promptId]
                        current + (
                            event.promptId to progressController.build(
                                promptId = event.promptId,
                                status = "running",
                                currentNode = running.nodeId,
                                currentNodeLabel = label,
                                value = running.value,
                                max = running.max,
                                nodeStartedAt = nextNodeStartedAt(old, running.nodeId),
                            )
                            )
                    }
                } else {
                    // 全部节点已 finished 时不要继续显示旧 currentNode；
                    // 保留完成数/百分比，等待 Success 事件移除进度。
                    progress.update { current ->
                        val old = current[event.promptId] ?: return@update current
                        current + (
                            event.promptId to TaskProgressPolicy.finishing(
                                progressController.build(
                                    promptId = event.promptId,
                                    status = old.status,
                                    currentNode = null,
                                    currentNodeLabel = null,
                                    value = old.value,
                                    max = old.max,
                                    nodeStartedAt = null,
                                ),
                            )
                            )
                    }
                }
            }

            is ComfyEvent.Success -> {
                val templateName = tasks.value.firstOrNull { it.promptId == event.promptId }?.templateName
                progress.update { it - event.promptId }
                executedNodeIds.remove(event.promptId)
                updateTask(event.promptId) {
                    it.copy(
                        status = "success",
                        finishedAt = System.currentTimeMillis(),
                    )
                }
                onTaskFinished(templateName, true, event.promptId)
                refresh()
            }

            is ComfyEvent.Error -> {
                val templateName = tasks.value.firstOrNull { it.promptId == event.promptId }?.templateName
                progress.update { it - event.promptId }
                executedNodeIds.remove(event.promptId)
                updateTask(event.promptId) {
                    it.copy(
                        status = "failed",
                        finishedAt = System.currentTimeMillis(),
                        errorMessage = event.message,
                    )
                }
                onTaskFinished(templateName, false, event.promptId)
                refresh()
            }

            is ComfyEvent.Interrupted -> {
                progress.update { it - event.promptId }
                executedNodeIds.remove(event.promptId)
                updateTask(event.promptId) {
                    it.copy(
                        status = "interrupted",
                        finishedAt = System.currentTimeMillis(),
                    )
                }
                refresh()
            }

            is ComfyEvent.ExecutionCached -> {
                // 命中缓存的节点不会再执行，直接计入已完成。
                executedNodeIds.getOrPut(event.promptId) { mutableSetOf() }
                    .addAll(event.nodes)
                progressController.updateOverall(event.promptId)
            }

            is ComfyEvent.Executed -> {
                executedNodeIds.getOrPut(event.promptId) { mutableSetOf() }
                    .add(event.nodeId)
                progressController.updateOverall(event.promptId)
            }
        }
    }
}
