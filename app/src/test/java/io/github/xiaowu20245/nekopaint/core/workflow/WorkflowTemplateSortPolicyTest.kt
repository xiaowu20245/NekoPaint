package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkflowTemplateSortPolicyTest {

    private fun template(
        id: String,
        name: String = id,
        importedAt: Long,
        lastUsedAt: Long = 0L,
        pinned: Boolean = false,
    ) = WorkflowTemplate(
        id = id,
        name = name,
        sourceFileName = "$id.json",
        sourceHash = "hash-$id",
        importedAt = importedAt,
        nodeCount = 4,
        reachableNodeCount = 4,
        pinned = pinned,
        lastUsedAt = lastUsedAt,
    )

    @Test
    fun pinnedTemplatesStayAtTopAndSortByRecentUsage() {
        val list = listOf(
            template(id = "unpinned-newest", importedAt = 5000L, lastUsedAt = 9000L, pinned = false),
            template(id = "pinned-older", importedAt = 1000L, lastUsedAt = 2000L, pinned = true),
            template(id = "pinned-recent", importedAt = 1000L, lastUsedAt = 4000L, pinned = true),
        )

        val sorted = WorkflowTemplateSortPolicy.sort(list)

        assertEquals(listOf("pinned-recent", "pinned-older", "unpinned-newest"), sorted.map { it.id })
    }

    @Test
    fun unusedTemplatesFallbackToImportedAtWhileUsedTemplatesRiseToTop() {
        val list = listOf(
            template(id = "old-used-just-now", importedAt = 1000L, lastUsedAt = 8000L),
            template(id = "fresh-import", importedAt = 6000L, lastUsedAt = 0L),
            template(id = "mid-used-earlier", importedAt = 2000L, lastUsedAt = 5000L),
            template(id = "ancient-unused", importedAt = 1500L, lastUsedAt = 0L),
        )

        val sorted = WorkflowTemplateSortPolicy.sort(list)

        assertEquals(
            listOf("old-used-just-now", "fresh-import", "mid-used-earlier", "ancient-unused"),
            sorted.map { it.id },
        )
    }

    @Test
    fun equalActivityFallsBackDeterministicallyToImportedAtThenName() {
        val list = listOf(
            template(id = "b", name = "Beta", importedAt = 3000L, lastUsedAt = 3000L),
            template(id = "a", name = "Alpha", importedAt = 3000L, lastUsedAt = 3000L),
            template(id = "newer-import", name = "Zeta", importedAt = 2500L, lastUsedAt = 3000L),
        )

        val sorted = WorkflowTemplateSortPolicy.sort(list)

        assertEquals(listOf("a", "b", "newer-import"), sorted.map { it.id })
    }
}
