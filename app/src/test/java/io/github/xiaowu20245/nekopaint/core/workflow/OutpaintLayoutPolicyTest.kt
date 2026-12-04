package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OutpaintLayoutPolicyTest {

    @Test
    fun detectFindsImagePadAndSourceLoadImage() {
        val candidates = outpaintCandidates()
        val binding = OutpaintLayoutPolicy.detect(candidates)
        assertNotNull(binding)
        assertEquals("11", binding!!.nodeId)
        assertEquals("10:image", binding.sourceImageCandidateId)
        assertEquals(
            setOf("11:left", "11:top", "11:right", "11:bottom", "11:feathering"),
            binding.consumedCandidateIds,
        )
    }

    @Test
    fun detectReturnsNullWhenAnyDirectionMissingOrUnselected() {
        val missingBottom = outpaintCandidates().filterNot { it.id == "11:bottom" }
        assertNull(OutpaintLayoutPolicy.detect(missingBottom))
    }

    @Test
    fun applyRatioPresetsProduceSymmetricMultiplesOf8() {
        val binding = OutpaintLayoutPolicy.detect(outpaintCandidates())!!

        // 竖图 832x1216 扩成 16:9：左右对称扩到约 2160 宽（1216 * 16 / 9 ≈ 2161.8），单边约 664
        val to169 = OutpaintLayoutPolicy.applyPreset(
            binding = binding,
            preset = OutpaintTargetPreset.RATIO_16_9,
            sourceWidth = 832,
            sourceHeight = 1216,
        )
        val l169 = to169[binding.leftId]!!.toInt()
        val r169 = to169[binding.rightId]!!.toInt()
        assertEquals(l169, r169)
        assertEquals(0, l169 % 8)
        assertEquals("0", to169[binding.topId])
        assertEquals("0", to169[binding.bottomId])

        // 竖图 832x1216 扩成 1:1：左右对称扩 (1216 - 832) / 2 = 192
        val to11 = OutpaintLayoutPolicy.applyPreset(
            binding = binding,
            preset = OutpaintTargetPreset.RATIO_1_1,
            sourceWidth = 832,
            sourceHeight = 1216,
        )
        assertEquals("192", to11[binding.leftId])
        assertEquals("192", to11[binding.rightId])
        assertEquals("0", to11[binding.topId])
        assertEquals("0", to11[binding.bottomId])

        val pad128 = OutpaintLayoutPolicy.applyPreset(binding, OutpaintTargetPreset.PAD_128, 1024, 1024)
        assertEquals("128", pad128[binding.leftId])
        assertEquals("128", pad128[binding.bottomId])

        val reset = OutpaintLayoutPolicy.applyPreset(binding, OutpaintTargetPreset.RESET, 1024, 1024)
        assertEquals("0", reset[binding.leftId])
    }

    @Test
    fun stepMarginClampsBetweenZeroAndMax() {
        assertEquals(0, OutpaintLayoutPolicy.stepMargin(0, -64))
        assertEquals(192, OutpaintLayoutPolicy.stepMargin(128, 64))
        assertEquals(OutpaintLayoutPolicy.MAX_SIDE_MARGIN, OutpaintLayoutPolicy.stepMargin(1024, 64))
    }

    private fun outpaintCandidates() = listOf(
        ParameterCandidate(id = "10:image", nodeId = "10", inputName = "image", label = "输入图片", type = ParameterType.IMAGE, group = ParameterGroup.IMAGE, value = "a.png", selected = true, classType = "LoadImage"),
        ParameterCandidate(id = "11:left", nodeId = "11", inputName = "left", label = "左", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "256", selected = true, classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:top", nodeId = "11", inputName = "top", label = "上", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "0", selected = true, classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:right", nodeId = "11", inputName = "right", label = "右", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "256", selected = true, classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:bottom", nodeId = "11", inputName = "bottom", label = "下", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "0", selected = true, classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:feathering", nodeId = "11", inputName = "feathering", label = "羽化", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "40", selected = true, classType = "ImagePadForOutpaint"),
    )
}
