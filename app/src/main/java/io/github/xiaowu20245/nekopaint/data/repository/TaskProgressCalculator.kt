package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueSnapshot
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskProgress
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * TaskManager 的纯进度/列表计算，抽离后便于单独测试并控制主文件体积。
 */
internal fun buildTaskProgress(
    promptId: String,
    status: String,
    currentNode: String?,
    currentNodeLabel: String?,
    value: Double?,
    max: Double?,
    nodeStartedAt: Long?,
    completedNodes: Int,
    totalNodes: Int,
): TaskProgress {
    val nodeFraction = if (max != null && max > 0) {
        ((value ?: 0.0) / max).coerceIn(0.0, 1.0)
    } else {
        0.0
    }
    return TaskProgress(
        promptId = promptId,
        status = status,
        currentNode = currentNode,
        currentNodeLabel = currentNodeLabel,
        value = value,
        max = max,
        completedNodes = completedNodes,
        totalNodes = totalNodes,
        overallPercent = TaskProgressPolicy.overallPercent(
            completed = completedNodes,
            runningFraction = nodeFraction,
            total = totalNodes,
        ),
        nodeStartedAt = nodeStartedAt,
    )
}

/** 同一节点重复收到进度事件时保留起点；切换节点才重新计时。 */
internal fun nextNodeStartedAt(old: TaskProgress?, nodeId: String?): Long? = when {
    nodeId == null -> null
    old?.currentNode == nodeId -> old.nodeStartedAt
    else -> System.currentTimeMillis()
}

internal fun queueNodeTotal(snapshot: QueueSnapshot?, promptId: String): Int =
    snapshot?.let { queue ->
        (queue.running + queue.pending)
            .firstOrNull { it.promptId == promptId }
            ?.prompt
            ?.size
    } ?: 0

internal fun queueNodeLabel(
    snapshot: QueueSnapshot?,
    promptId: String,
    nodeId: String?,
): String? {
    if (nodeId == null) return null
    return snapshot?.let { queue ->
        (queue.running + queue.pending)
            .firstOrNull { it.promptId == promptId }
            ?.nodeTitles
            ?.get(nodeId)
    }
}

internal fun recomputeOverallProgress(
    progress: Map<String, TaskProgress>,
    completedNodes: (String) -> Int,
    totalNodes: (String) -> Int,
): Map<String, TaskProgress> = progress.mapValues { (promptId, old) ->
    buildTaskProgress(
        promptId = promptId,
        status = old.status,
        currentNode = old.currentNode,
        currentNodeLabel = old.currentNodeLabel,
        value = old.value,
        max = old.max,
        nodeStartedAt = old.nodeStartedAt,
        completedNodes = completedNodes(promptId),
        totalNodes = totalNodes(promptId),
    )
}

/**
 * 把 TaskManager 内的进度/队列同步细节收拢到单独类，主类只保留事件编排。
 */
internal class TaskProgressController(
    private val executedNodeIds: Map<String, Set<String>>,
    private val queue: StateFlow<QueueSnapshot?>,
    private val progress: MutableStateFlow<Map<String, TaskProgress>>,
    private val tasks: MutableStateFlow<List<TaskRecord>>,
    private val persist: (TaskRecord) -> Unit,
) {

    fun build(
        promptId: String,
        status: String,
        currentNode: String?,
        currentNodeLabel: String?,
        value: Double?,
        max: Double?,
        nodeStartedAt: Long? = null,
    ): TaskProgress = buildTaskProgress(
        promptId = promptId,
        status = status,
        currentNode = currentNode,
        currentNodeLabel = currentNodeLabel,
        value = value,
        max = max,
        nodeStartedAt = nodeStartedAt,
        completedNodes = executedNodeIds[promptId]?.size ?: 0,
        totalNodes = queueNodeTotal(queue.value, promptId),
    )

    fun updateOverall(promptId: String) {
        progress.update { current ->
            val old = current[promptId] ?: return@update current
            current + (
                promptId to build(
                    promptId = promptId,
                    status = old.status,
                    currentNode = old.currentNode,
                    currentNodeLabel = old.currentNodeLabel,
                    value = old.value,
                    max = old.max,
                    nodeStartedAt = old.nodeStartedAt,
                )
                )
        }
    }

    fun refreshOverall() {
        progress.update { current ->
            recomputeOverallProgress(
                progress = current,
                completedNodes = { id -> executedNodeIds[id]?.size ?: 0 },
                totalNodes = { id -> queueNodeTotal(queue.value, id) },
            )
        }
    }

    fun syncQueue(snapshot: QueueSnapshot) {
        val result = TaskListSyncPolicy.applyQueue(
            tasks = tasks.value,
            snapshot = snapshot,
            now = System.currentTimeMillis(),
        )
        tasks.value = result.tasks
        result.changed.forEach(persist)
    }

    fun syncHistory(entries: List<HistoryEntry>) {
        val result = TaskListSyncPolicy.applyHistory(
            tasks = tasks.value,
            entries = entries,
            now = System.currentTimeMillis(),
        )
        tasks.value = result.tasks
        result.changed.forEach(persist)
    }
}
