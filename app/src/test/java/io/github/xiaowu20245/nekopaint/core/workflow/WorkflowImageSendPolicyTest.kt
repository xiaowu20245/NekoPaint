package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCapability
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowInputSlot
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowSlotKind
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkflowImageSendPolicyTest {

    @Test
    fun pickDefaultImageCandidatePrefersNonMaskImageSlotInOrder() {
        val maskCandidate = imageCandidate(id = "10:image", nodeId = "10")
        val secondaryImage = imageCandidate(id = "20:image", nodeId = "20")
        val primaryImage = imageCandidate(id = "30:image", nodeId = "30")
        val template = template(
            id = "inpaint",
            mode = WorkflowMode.MASK_INPAINT,
            candidates = listOf(maskCandidate, secondaryImage, primaryImage),
            imageSlots = listOf(
                WorkflowInputSlot("30", "image", "原图", WorkflowSlotKind.IMAGE),
                WorkflowInputSlot("20", "image", "参考图", WorkflowSlotKind.IMAGE),
            ),
            maskSlots = listOf(
                WorkflowInputSlot("10", "image", "蒙版", WorkflowSlotKind.MASK),
            ),
        )

        val picked = WorkflowImageSendPolicy.pickDefaultImageCandidate(template)
        assertEquals("30:image", picked?.id)
    }

    @Test
    fun pickDefaultImageCandidateFallsBackToMaskSlotAndIgnoresReadOnly() {
        val readOnlyImage = imageCandidate(id = "1:image", nodeId = "1", readOnly = true)
        val maskOnlyImage = imageCandidate(id = "2:image", nodeId = "2")
        val template = template(
            id = "mask-only",
            mode = WorkflowMode.MASK_INPAINT,
            candidates = listOf(readOnlyImage, maskOnlyImage),
            maskSlots = listOf(
                WorkflowInputSlot("2", "image", "蒙版", WorkflowSlotKind.MASK),
            ),
        )

        assertEquals("2:image", WorkflowImageSendPolicy.pickDefaultImageCandidate(template)?.id)

        val noImageTemplate = template(
            id = "txt2img",
            mode = WorkflowMode.TEXT_TO_IMAGE,
            candidates = listOf(readOnlyImage),
        )
        assertNull(WorkflowImageSendPolicy.pickDefaultImageCandidate(noImageTemplate))
    }

    @Test
    fun findCompatibleTargetsFiltersAndSortsByModePriorityAndRecency() {
        val txt2img = template(
            id = "txt",
            mode = WorkflowMode.TEXT_TO_IMAGE,
            importedAt = 500L,
            candidates = emptyList(),
        )
        val broken = template(
            id = "broken",
            mode = WorkflowMode.IMAGE_TO_IMAGE,
            importedAt = 900L,
            repairRequired = true,
            candidates = listOf(imageCandidate("1:image", "1")),
        )
        val controlNetOlder = template(
            id = "cn",
            mode = WorkflowMode.TEXT_TO_IMAGE,
            capabilities = setOf(WorkflowCapability.CONTROL_NET),
            importedAt = 600L,
            candidates = listOf(imageCandidate("2:image", "2")),
        )
        val img2imgOlder = template(
            id = "i2i-old",
            mode = WorkflowMode.IMAGE_TO_IMAGE,
            importedAt = 200L,
            candidates = listOf(imageCandidate("3:image", "3")),
        )
        val upscaleNewer = template(
            id = "upscale",
            mode = WorkflowMode.OTHER,
            capabilities = setOf(WorkflowCapability.UPSCALE),
            importedAt = 400L,
            candidates = listOf(imageCandidate("4:image", "4")),
        )
        val extraImage = template(
            id = "other",
            mode = WorkflowMode.TEXT_TO_IMAGE,
            importedAt = 800L,
            candidates = listOf(imageCandidate("5:image", "5")),
        )

        val targets = WorkflowImageSendPolicy.findCompatibleTargets(
            listOf(txt2img, broken, extraImage, controlNetOlder, img2imgOlder, upscaleNewer),
        )

        assertEquals(
            listOf("upscale", "i2i-old", "cn", "other"),
            targets.map { it.template.id },
        )
    }

    private fun imageCandidate(
        id: String,
        nodeId: String,
        readOnly: Boolean = false,
    ) = ParameterCandidate(
        id = id,
        nodeId = nodeId,
        inputName = "image",
        label = "图片 $nodeId",
        type = ParameterType.IMAGE,
        group = ParameterGroup.IMAGE,
        readOnly = readOnly,
    )

    private fun template(
        id: String,
        mode: WorkflowMode,
        candidates: List<ParameterCandidate>,
        capabilities: Set<WorkflowCapability> = emptySet(),
        imageSlots: List<WorkflowInputSlot> = emptyList(),
        maskSlots: List<WorkflowInputSlot> = emptyList(),
        importedAt: Long = 100L,
        repairRequired: Boolean = false,
    ) = WorkflowTemplate(
        id = id,
        name = id,
        sourceFileName = "$id.json",
        sourceHash = id,
        importedAt = importedAt,
        nodeCount = 1,
        reachableNodeCount = 1,
        candidates = candidates,
        compatibility = WorkflowCompatibility(
            mode = mode,
            capabilities = capabilities,
            imageSlots = imageSlots,
            maskSlots = maskSlots,
        ),
        repairRequired = repairRequired,
    )
}
