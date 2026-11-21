package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WorkflowImportBatchReducerTest {

    @Test
    fun emptyStateHasZeroSummary() {
        val state = WorkflowImportBatchState<String>()

        assertEquals(WorkflowImportSummary(), state.summary)
        assertEquals(emptyList<DuplicateImportSource<String>>(), state.duplicates)
        assertNull(state.firstError)
    }

    @Test
    fun recordCountsEveryResultAndKeepsDuplicateSource() {
        val state = WorkflowImportBatchState<String>()
            .record("ok", success("t1"))
            .record("dup", duplicate("existing"))
            .record("ui", WorkflowImportResult.UiFormat)
            .record("bad", error("读不到"))

        assertEquals(
            WorkflowImportSummary(imported = 1, duplicates = 1, uiFormat = 1, failed = 1),
            state.summary,
        )
        assertEquals(1, state.duplicates.size)
        assertEquals("dup", state.duplicates.single().source)
        assertEquals("existing", state.duplicates.single().duplicate.existingName)
        assertEquals("读不到", state.firstError?.args?.single())
    }

    @Test
    fun recordKeepsTheFirstErrorOnly() {
        val state = WorkflowImportBatchState<String>()
            .record("a", error("first"))
            .record("b", error("second"))

        assertEquals(2, state.summary.failed)
        assertEquals("first", state.firstError?.args?.single())
    }

    @Test
    fun resolveDuplicatesMovesDuplicatesToImported() {
        val state = WorkflowImportBatchState<String>()
            .record("ok", success("t1"))
            .record("dup-a", duplicate("a"))
            .record("dup-b", duplicate("b"))

        val resolved = state.resolveDuplicates(
            listOf(success("a"), success("b")),
        )

        assertEquals(WorkflowImportSummary(imported = 3), resolved.summary)
        assertEquals(emptyList<DuplicateImportSource<String>>(), resolved.duplicates)
        assertNull(resolved.firstError)
    }

    @Test
    fun resolveDuplicatesCountsErrorAndUiFormat() {
        val state = WorkflowImportBatchState<String>()
            .record("dup-a", duplicate("a"))
            .record("dup-b", duplicate("b"))

        val resolved = state.resolveDuplicates(
            listOf(error("second import failed"), WorkflowImportResult.UiFormat),
        )

        assertEquals(
            WorkflowImportSummary(imported = 0, uiFormat = 1, failed = 1),
            resolved.summary,
        )
        assertEquals("second import failed", resolved.firstError?.args?.single())
        assertEquals(emptyList<DuplicateImportSource<String>>(), resolved.duplicates)
    }

    @Test
    fun resolveDuplicatesCountsMissingResultsAsFailed() {
        val state = WorkflowImportBatchState<String>()
            .record("dup-a", duplicate("a"))
            .record("dup-b", duplicate("b"))

        val resolved = state.resolveDuplicates(listOf(success("a")))

        assertEquals(
            WorkflowImportSummary(imported = 1, failed = 1),
            resolved.summary,
        )
        assertEquals(emptyList<DuplicateImportSource<String>>(), resolved.duplicates)
    }

    @Test
    fun resolveDuplicatesTreatsUnexpectedDuplicateAsFailed() {
        val state = WorkflowImportBatchState<String>()
            .record("dup-a", duplicate("a"))

        val resolved = state.resolveDuplicates(listOf(duplicate("still duplicate")))

        assertEquals(WorkflowImportSummary(failed = 1), resolved.summary)
        assertEquals(emptyList<DuplicateImportSource<String>>(), resolved.duplicates)
    }

    @Test
    fun resolveDuplicatesKeepsPriorError() {
        val prior = NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_FAILED, listOf("first"))
        val state = WorkflowImportBatchState<String>(firstError = prior)
            .record("dup-a", duplicate("a"))

        val resolved = state.resolveDuplicates(listOf(error("second")))

        assertEquals(WorkflowImportSummary(failed = 1), resolved.summary)
        assertSame(prior, resolved.firstError)
    }

    @Test
    fun skipDuplicatesKeepsDuplicateSummaryAndClearsPending() {
        val state = WorkflowImportBatchState<String>()
            .record("ok", success("t1"))
            .record("dup", duplicate("a"))

        val skipped = state.skipDuplicates()

        assertEquals(WorkflowImportSummary(imported = 1, duplicates = 1), skipped.summary)
        assertEquals(emptyList<DuplicateImportSource<String>>(), skipped.duplicates)
    }

    @Test
    fun autoOpenOnlyForSingleSuccessfulSelection() {
        val success = success("t1")

        assertEquals("t1", autoOpenImportedTemplateId(1, success))
        assertNull(autoOpenImportedTemplateId(2, success))
        assertNull(autoOpenImportedTemplateId(1, duplicate("a")))
        assertNull(autoOpenImportedTemplateId(1, WorkflowImportResult.UiFormat))
        assertNull(autoOpenImportedTemplateId(1, error("bad")))
    }

    private fun success(id: String): WorkflowImportResult.Success =
        WorkflowImportResult.Success(
            WorkflowTemplate(
                id = id,
                name = id,
                sourceFileName = "api.json",
                sourceHash = "hash-$id",
                importedAt = 0,
                nodeCount = 0,
                reachableNodeCount = 0,
            ),
        )

    private fun duplicate(name: String): WorkflowImportResult.Duplicate =
        WorkflowImportResult.Duplicate(
            existingId = "existing-$name",
            existingName = name,
            incomingHash = "hash-$name",
        )

    private fun error(reason: String): WorkflowImportResult.Error =
        WorkflowImportResult.Error(
            NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_FAILED, listOf(reason)),
        )
}
