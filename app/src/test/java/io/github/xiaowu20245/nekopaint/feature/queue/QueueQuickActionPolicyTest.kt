package io.github.xiaowu20245.nekopaint.feature.queue

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.data.repository.TaskStatus
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueueQuickActionPolicyTest {

    @Test
    fun latestRegeneratableTaskSkipsInvalidAndSupersededRecords() {
        val older = task(promptId = "old", submittedAt = 100L)
        val latestValid = task(promptId = "latest", submittedAt = 200L)
        val noValues = task(promptId = "empty", submittedAt = 300L, values = emptyMap())
        val superseded = task(promptId = "old-id", submittedAt = 400L, supersededBy = "new-id")
        val blankTemplate = task(promptId = "blank", submittedAt = 500L, templateId = " ")

        val picked = QueueQuickActionPolicy.latestRegeneratableTask(
            listOf(older, noValues, superseded, latestValid, blankTemplate),
        )

        assertEquals("latest", picked?.promptId)
        assertFalse(QueueQuickActionPolicy.canRegenerate(null))
        assertFalse(QueueQuickActionPolicy.canRegenerate(noValues))
        assertFalse(QueueQuickActionPolicy.canRegenerate(superseded))
        assertFalse(QueueQuickActionPolicy.canRegenerate(blankTemplate))
        assertTrue(QueueQuickActionPolicy.canRegenerate(latestValid))
    }

    @Test
    fun regeneratePreventsDuplicateSubmissionsWhileInFlight() = runTest {
        val gate = CompletableDeferred<Unit>()
        var submitCalls = 0
        var refreshCalls = 0
        val notices = mutableListOf<QueueNotice>()
        val controller = QueueQuickActionController(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            resubmit = {
                submitCalls += 1
                gate.await()
                WorkflowSubmitResult.Success("regen-1234", 2)
            },
            interrupt = { Result.success(Unit) },
            refresh = { refreshCalls += 1 },
            onNotice = { notices += it },
        )

        controller.regenerate(task())
        assertTrue(controller.submitting.value)
        controller.regenerate(task())
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, submitCalls)
        assertEquals(1, refreshCalls)
        assertFalse(controller.submitting.value)
        val notice = notices.single() as QueueNotice.Regenerated
        assertEquals("regen-1234", notice.promptId)
    }

    @Test
    fun interruptAndRegenerateRunsInterruptBeforeResubmit() = runTest {
        val events = mutableListOf<String>()
        val notices = mutableListOf<QueueNotice>()
        val controller = QueueQuickActionController(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            resubmit = {
                events += "resubmit:${it.promptId}"
                WorkflowSubmitResult.Success("new-id-999", 1)
            },
            interrupt = { promptId ->
                events += "interrupt:$promptId"
                Result.success(Unit)
            },
            refresh = { events += "refresh" },
            onNotice = { notices += it },
        )

        controller.interruptAndRegenerate("running-1", task(promptId = "running-1"))

        assertEquals(
            listOf("interrupt:running-1", "resubmit:running-1", "refresh"),
            events,
        )
        assertFalse(controller.submitting.value)
        val notice = notices.single() as QueueNotice.InterruptRegenerated
        assertEquals("new-id-999", notice.promptId)
    }

    @Test
    fun interruptFailureStopsBeforeResubmitting() = runTest {
        var resubmitCalls = 0
        val notices = mutableListOf<QueueNotice>()
        val controller = QueueQuickActionController(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            resubmit = {
                resubmitCalls += 1
                WorkflowSubmitResult.Success("should-not-run", 1)
            },
            interrupt = { Result.failure(IllegalStateException("timeout")) },
            refresh = {},
            onNotice = { notices += it },
        )

        controller.interruptAndRegenerate("running-1", task(promptId = "running-1"))

        assertEquals(0, resubmitCalls)
        assertFalse(controller.submitting.value)
        val notice = notices.single() as QueueNotice.InterruptFailed
        assertEquals(NekoMessageKey.QUEUE_INTERRUPT_FAILED, notice.message.key)
    }

    @Test
    fun exceptionDuringRegenerateClearsSubmittingAndNotifies() = runTest {
        val notices = mutableListOf<QueueNotice>()
        var refreshed = 0
        val controller = QueueQuickActionController(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            resubmit = { error("disk failure") },
            interrupt = { Result.success(Unit) },
            refresh = { refreshed += 1 },
            onNotice = { notices += it },
        )

        controller.regenerate(task())

        assertFalse(controller.submitting.value)
        assertEquals(1, refreshed)
        val notice = notices.single() as QueueNotice.Message
        assertEquals(NekoMessageKey.GENERIC_ERROR, notice.value.key)
    }

    @Test
    fun regeneratePropagatesValidationErrorsAndWarnings() = runTest {
        val notices = mutableListOf<QueueNotice>()
        val controller = QueueQuickActionController(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            resubmit = {
                WorkflowSubmitResult.Error(
                    NekoMessage(NekoMessageKey.WORKFLOW_TEMPLATE_NOT_FOUND),
                )
            },
            interrupt = { Result.success(Unit) },
            refresh = {},
            onNotice = { notices += it },
        )

        controller.regenerate(task())

        assertNull(controller.submitting.value.takeIf { it })
        val notice = notices.single() as QueueNotice.Message
        assertEquals(NekoMessageKey.WORKFLOW_TEMPLATE_NOT_FOUND, notice.value.key)
    }

    private fun task(
        promptId: String = "p1",
        templateId: String = "tpl-1",
        submittedAt: Long = 100L,
        values: Map<String, String> = mapOf("1:seed" to "42", "6:text" to "catgirl"),
        supersededBy: String? = null,
    ) = TaskRecord(
        promptId = promptId,
        serverId = "server-a",
        templateId = templateId,
        templateName = "SDXL",
        clientId = "client-a",
        submittedAt = submittedAt,
        status = TaskStatus.QUEUED,
        values = values,
        requestedAt = submittedAt,
        supersededBy = supersededBy,
    )
}
