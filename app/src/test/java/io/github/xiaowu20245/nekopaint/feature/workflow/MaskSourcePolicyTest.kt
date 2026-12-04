package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowInputSlot
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowSlotKind
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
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

    @Test
    fun resolveInitialMaskImagePrefersNonMaskSourceImage() {
        val template = WorkflowTemplate(
            id = "tpl",
            name = "inpaint",
            sourceFileName = "inpaint.json",
            sourceHash = "h",
            importedAt = 1L,
            nodeCount = 2,
            reachableNodeCount = 2,
            candidates = listOf(
                ParameterCandidate(
                    id = "10:image",
                    nodeId = "10",
                    inputName = "image",
                    label = "蒙版",
                    type = ParameterType.IMAGE,
                    group = ParameterGroup.IMAGE,
                    value = "old_mask.png",
                ),
                ParameterCandidate(
                    id = "20:image",
                    nodeId = "20",
                    inputName = "image",
                    label = "原图",
                    type = ParameterType.IMAGE,
                    group = ParameterGroup.IMAGE,
                    value = "sub/photo.png",
                ),
            ),
            compatibility = WorkflowCompatibility(
                mode = WorkflowMode.MASK_INPAINT,
                imageSlots = listOf(
                    WorkflowInputSlot("20", "image", "原图", WorkflowSlotKind.IMAGE),
                ),
                maskSlots = listOf(
                    WorkflowInputSlot("10", "image", "蒙版", WorkflowSlotKind.MASK),
                ),
            ),
        )

        val resolved = resolveInitialMaskImage(
            template = template,
            maskCandidateId = "10:image",
            serverBaseUrl = "http://127.0.0.1:8188/",
        )
        assertEquals("photo.png", resolved?.filename)
        assertEquals("sub", resolved?.subfolder)
        assertEquals(
            "http://127.0.0.1:8188/view?filename=photo.png&subfolder=sub&type=input",
            resolved?.url,
        )

        assertNull(resolveInitialMaskImage(template, "10:image", null))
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
