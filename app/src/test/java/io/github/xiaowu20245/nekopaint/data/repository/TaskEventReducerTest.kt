package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueSnapshot
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskProgress
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TaskEventReducerTest {

    @Test
    fun statusTransitionZeroToOneAndBackTriggersRefreshAndCallback() = runTest {
        val harness = Harness()

        harness.reducer.handle(ComfyEvent.Status(queueRemaining = 1))
        assertEquals(1, harness.queueRemaining.value)
        assertEquals(1, harness.queueStatusCount)
        assertEquals(1, harness.refreshCount)

        harness.reducer.handle(ComfyEvent.Status(queueRemaining = 0))
        assertEquals(0, harness.queueRemaining.value)
        assertEquals(2, harness.queueStatusCount)
        assertEquals(2, harness.refreshCount)
    }

    @Test
    fun statusNegativeQueueRemainingIsClampedToZero() = runTest {
        val harness = Harness(initialRemaining = 2)

        harness.reducer.handle(ComfyEvent.Status(queueRemaining = -3))

        assertEquals(0, harness.queueRemaining.value)
        assertEquals(1, harness.queueStatusCount)
        assertEquals(1, harness.refreshCount)
    }

    @Test
    fun duplicateStatusWithMatchingQueueSnapshotSkipsRedundantRefresh() = runTest {
        val harness = Harness(
            initialRemaining = 1,
            initialQueue = QueueSnapshot(
                running = listOf(queueItem("p1")),
                pending = emptyList(),
                updatedAt = 1L,
            ),
        )

        harness.reducer.handle(ComfyEvent.Status(queueRemaining = 1))

        assertEquals(1, harness.queueRemaining.value)
        assertEquals(1, harness.queueStatusCount)
        assertEquals(0, harness.refreshCount)
    }

    @Test
    fun statusZeroWithStaleNonEmptyQueueSnapshotTriggersRefresh() = runTest {
        val harness = Harness(
            initialRemaining = 0,
            initialQueue = QueueSnapshot(
                running = emptyList(),
                pending = listOf(queueItem("p1")),
                updatedAt = 1L,
            ),
        )

        harness.reducer.handle(ComfyEvent.Status(queueRemaining = 0))

        assertEquals(0, harness.queueRemaining.value)
        assertEquals(1, harness.queueStatusCount)
        assertEquals(1, harness.refreshCount)
    }

    @Test
    fun errorEventClearsProgressMarksFailedAndTriggersRefresh() = runTest {
        val harness = Harness(
            initialTasks = listOf(taskRecord("p1")),
            initialProgress = mapOf("p1" to taskProgress("p1")),
        )

        harness.reducer.handle(
            ComfyEvent.Error(
                promptId = "p1",
                nodeId = "3",
                message = "OOM",
            ),
        )

        assertFalse(harness.progress.value.containsKey("p1"))
        val updated = harness.tasks.value.first { it.promptId == "p1" }
        assertEquals("failed", updated.status)
        assertEquals("OOM", updated.errorMessage)
        assertEquals(1, harness.refreshCount)
    }

    @Test
    fun interruptedEventClearsProgressMarksInterruptedAndTriggersRefresh() = runTest {
        val harness = Harness(
            initialTasks = listOf(taskRecord("p1")),
            initialProgress = mapOf("p1" to taskProgress("p1")),
        )

        harness.reducer.handle(ComfyEvent.Interrupted(promptId = "p1"))

        assertFalse(harness.progress.value.containsKey("p1"))
        val updated = harness.tasks.value.first { it.promptId == "p1" }
        assertEquals("interrupted", updated.status)
        assertEquals(1, harness.refreshCount)
    }

    private class Harness(
        initialTasks: List<TaskRecord> = emptyList(),
        initialProgress: Map<String, TaskProgress> = emptyMap(),
        initialQueue: QueueSnapshot? = null,
        initialRemaining: Int = 0,
    ) {
        val tasks = MutableStateFlow(initialTasks)
        val progress = MutableStateFlow(initialProgress)
        val queue = MutableStateFlow(initialQueue)
        val queueRemaining = MutableStateFlow(initialRemaining)
        val executedNodeIds = mutableMapOf<String, MutableSet<String>>()
        var refreshCount = 0
        var queueStatusCount = 0

        private val progressController = TaskProgressController(
            executedNodeIds = executedNodeIds,
            queue = queue,
            progress = progress,
            tasks = tasks,
            persist = {},
        )

        val reducer = TaskEventReducer(
            tasks = tasks,
            progress = progress,
            queue = queue,
            queueRemaining = queueRemaining,
            executedNodeIds = executedNodeIds,
            progressController = progressController,
            updateTask = { promptId, transform ->
                tasks.value = tasks.value.map { record ->
                    if (record.promptId == promptId) transform(record) else record
                }
            },
            onTaskFinished = { _, _, _ -> },
            refresh = { refreshCount += 1 },
            onQueueStatus = { queueStatusCount += 1 },
        )
    }

    private fun queueItem(promptId: String) = QueueItem(
        number = 1,
        promptId = promptId,
        clientId = "client",
        prompt = null,
        nodeTitles = emptyMap(),
    )

    private fun taskRecord(promptId: String) = TaskRecord(
        promptId = promptId,
        templateId = "tpl",
        templateName = "Test",
        clientId = "client",
        submittedAt = 1L,
        status = "running",
    )

    private fun taskProgress(promptId: String) = TaskProgress(
        promptId = promptId,
        status = "running",
        currentNode = "3",
        currentNodeLabel = "KSampler",
        value = 1.0,
        max = 10.0,
    )
}
