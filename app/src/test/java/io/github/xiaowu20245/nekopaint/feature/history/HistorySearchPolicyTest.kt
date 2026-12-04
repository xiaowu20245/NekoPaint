package io.github.xiaowu20245.nekopaint.feature.history

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorySearchPolicyTest {

    @Test
    fun filterEntriesFiltersFavoritesAndMultiTokenQueries() {
        val e1 = entry("p1", "anime_girl_001.png", type = "output")
        val e2 = entry("p2", "landscape_preview.png", type = "temp")
        val tasks = mapOf(
            "p1" to task("p1", "Flux txt2img", mapOf("2:text" to "catgirl, yellow hair", "1:ckpt" to "waiIllustrious")),
            "p2" to task("p2", "SDXL Landscape", mapOf("2:text" to "mountain sunrise")),
        )

        assertEquals(
            listOf("p1"),
            HistorySearchPolicy.filterEntries(
                entries = listOf(e1, e2),
                tasksById = tasks,
                filter = HistoryFilter.FAVORITES,
                favoriteIds = setOf("p1"),
                query = "",
            ).map { it.promptId },
        )

        assertEquals(
            listOf("p1"),
            HistorySearchPolicy.filterEntries(
                entries = listOf(e1, e2),
                tasksById = tasks,
                filter = HistoryFilter.ALL,
                favoriteIds = emptySet(),
                query = "catgirl illustrious",
            ).map { it.promptId },
        )

        assertEquals(
            listOf("p2"),
            HistorySearchPolicy.filterEntries(
                entries = listOf(e1, e2),
                tasksById = tasks,
                filter = HistoryFilter.TEMP,
                favoriteIds = emptySet(),
                query = "mountain",
            ).map { it.promptId },
        )
    }

    private fun entry(promptId: String, filename: String, type: String) = HistoryEntry(
        promptId = promptId,
        status = "success",
        completed = true,
        timestamp = 1L,
        startedAt = null,
        finishedAt = null,
        images = listOf(
            HistoryImage(
                filename = filename,
                subfolder = "",
                type = type,
            ),
        ),
        errorNodeId = null,
        errorMessage = null,
    )

    private fun task(promptId: String, name: String, values: Map<String, String>) = TaskRecord(
        promptId = promptId,
        templateId = "tpl",
        templateName = name,
        clientId = "c1",
        submittedAt = 1L,
        values = values,
    )
}
