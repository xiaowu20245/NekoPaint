package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryImageUrlRewriterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun rewriteRebuildsImageUrlsWithNewBaseUrl() {
        val entries = listOf(
            entry(
                url = "http://192.168.1.23:8188/view?filename=out_001.png&subfolder=sdxl&type=output",
            ),
        )

        val rewritten = HistoryImageUrlRewriter.rewrite(entries, "http://192.168.1.45:8188")

        assertEquals(
            "http://192.168.1.45:8188/view?filename=out_001.png&subfolder=sdxl&type=output",
            rewritten.single().images.single().url,
        )
    }

    @Test
    fun rewritePreservesImagesWithBlankFilename() {
        val blankImage = HistoryImage(
            filename = "",
            subfolder = "",
            type = "output",
            url = "http://192.168.1.23:8188/custom",
        )
        val entries = listOf(entry(images = listOf(blankImage)))

        val rewritten = HistoryImageUrlRewriter.rewrite(entries, "http://192.168.1.45:8188")

        assertEquals("http://192.168.1.23:8188/custom", rewritten.single().images.single().url)
    }

    @Test
    fun historyStoreRewritePersistsUpdatedUrls() = runTest {
        val store = HistoryStore(tempFolder.newFolder("history-rewrite"), json)
        store.save(
            "srv-1",
            listOf(
                entry(
                    url = "http://192.168.1.23:8188/view?filename=out_001.png&subfolder=sdxl&type=output",
                ),
            ),
        )

        store.rewriteImageUrls("srv-1", "http://10.0.0.8:8189")
        val reloaded = store.load("srv-1")

        assertEquals(
            "http://10.0.0.8:8189/view?filename=out_001.png&subfolder=sdxl&type=output",
            reloaded.single().images.single().url,
        )
    }

    private fun entry(
        url: String = "",
        images: List<HistoryImage> = listOf(
            HistoryImage(
                filename = "out_001.png",
                subfolder = "sdxl",
                type = "output",
                url = url,
            ),
        ),
    ) = HistoryEntry(
        promptId = "p1",
        serverId = "srv-1",
        status = "success",
        completed = true,
        timestamp = 100L,
        startedAt = 90L,
        finishedAt = 100L,
        images = images,
        errorNodeId = null,
        errorMessage = null,
    )
}
