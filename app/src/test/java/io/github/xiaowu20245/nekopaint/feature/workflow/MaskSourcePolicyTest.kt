package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaskSourcePolicyTest {

    @Test
    fun uploadedImageBecomesInputSource() {
        val source = UploadedImageRef(
            reference = "sub/uploaded.png",
            fileName = "uploaded.png",
            subfolder = "sub",
            url = "http://host/view?filename=uploaded.png",
        ).toMaskSource()

        assertEquals("uploaded.png", source?.filename)
        assertEquals("sub", source?.subfolder)
        assertEquals("input", source?.type)
        assertEquals("http://host/view?filename=uploaded.png", source?.url)
    }

    @Test
    fun uploadedImageWithoutUrlIsNotUsable() {
        assertNull(
            UploadedImageRef(reference = "uploaded.png", fileName = "uploaded.png").toMaskSource(),
        )
        assertNull(
            UploadedImageRef(
                reference = "uploaded.png",
                fileName = "uploaded.png",
                url = " ",
            ).toMaskSource(),
        )
    }

    @Test
    fun uploadedSourceIsListedBeforeHistoryOutputs() {
        val uploaded = input("just-uploaded.png", "http://host/view?filename=just-uploaded.png")
        val history = listOf(
            entry("p1", output("old-output.png", "http://host/view?filename=old-output.png")),
        )

        val merged = mergeMaskSourceImages(listOf(uploaded), history)

        assertEquals(
            listOf("just-uploaded.png", "old-output.png"),
            merged.map { it.filename },
        )
    }

    @Test
    fun onlyOutputImagesFromHistoryAreUsed() {
        val history = listOf(
            entry(
                "p1",
                output("final.png", "http://host/view?filename=final.png"),
                HistoryImage(
                    filename = "preview.png",
                    subfolder = "",
                    type = "temp",
                    url = "http://host/view?filename=preview.png",
                ),
            ),
        )

        val merged = mergeMaskSourceImages(emptyList(), history)

        assertEquals(listOf("final.png"), merged.map { it.filename })
    }

    @Test
    fun duplicatesAreRemovedByUrl() {
        val shared = "http://host/view?filename=same.png"
        val uploaded = input("same.png", shared)
        val history = listOf(entry("p1", output("same.png", shared)))

        val merged = mergeMaskSourceImages(listOf(uploaded), history)

        assertEquals(1, merged.size)
        assertEquals("input", merged.single().type)
    }

    @Test
    fun fallbackKeyDeduplicatesImagesWithoutUrl() {
        val first = HistoryImage(filename = "same.png", subfolder = "sub", type = "output")
        val second = HistoryImage(filename = "same.png", subfolder = "sub", type = "output")

        val merged = mergeMaskSourceImages(emptyList(), listOf(entry("p1", first, second)))

        assertEquals(1, merged.size)
    }

    @Test
    fun limitIsAppliedAfterUploadedSources() {
        val uploaded = input("uploaded.png", "http://host/view?filename=uploaded.png")
        val history = (1..3).map { index ->
            entry("p$index", output("out-$index.png", "http://host/view?filename=out-$index.png"))
        }

        val merged = mergeMaskSourceImages(listOf(uploaded), history, limit = 2)

        assertEquals(listOf("uploaded.png", "out-1.png"), merged.map { it.filename })
    }

    private fun input(filename: String, url: String): HistoryImage =
        HistoryImage(filename = filename, subfolder = "", type = "input", url = url)

    private fun output(filename: String, url: String): HistoryImage =
        HistoryImage(filename = filename, subfolder = "", type = "output", url = url)

    private fun entry(promptId: String, vararg images: HistoryImage): HistoryEntry =
        HistoryEntry(
            promptId = promptId,
            status = "success",
            completed = true,
            timestamp = null,
            startedAt = null,
            finishedAt = null,
            images = images.toList(),
            errorNodeId = null,
            errorMessage = null,
        )
}
