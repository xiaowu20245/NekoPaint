package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.BindingSource
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionPresetPolicyTest {

    @Test
    fun findWidthHeightPairMatchesSameNodeEditableInts() {
        val wOther = intCandidate("1:width", "1", "width", "512")
        val wSame = intCandidate("4:width", "4", "width", "832")
        val hSame = intCandidate("4:height", "4", "height", "1216")
        val hReadOnly = intCandidate("5:height", "5", "height", "512", readOnly = true)

        val pair = ResolutionPresetPolicy.findWidthHeightPair(
            listOf(wOther, wSame, hSame, hReadOnly),
        )
        assertEquals("4:width", pair?.width?.id)
        assertEquals("4:height", pair?.height?.id)

        assertNull(ResolutionPresetPolicy.findWidthHeightPair(listOf(wOther, hReadOnly)))
    }

    @Test
    fun findWidthHeightPairPrioritizesLatentAndSupportsUpstreamLinks() {
        val areaW = intCandidate("12:width", "12", "width", "640", classType = "ConditioningSetArea")
        val areaH = intCandidate("12:height", "12", "height", "896", classType = "ConditioningSetArea")
        val latentW = intCandidate("5:width", "5", "width", "1152", classType = "EmptyLatentImage")
        val latentH = intCandidate("5:height", "5", "height", "896", classType = "EmptyLatentImage")
        val prioritized = ResolutionPresetPolicy.findWidthHeightPair(listOf(areaW, areaH, latentW, latentH))
        assertEquals("5:width", prioritized?.width?.id)
        assertEquals("5:height", prioritized?.height?.id)

        val upW = ParameterCandidate(
            id = "10:value",
            nodeId = "10",
            inputName = "value",
            label = "宽度",
            type = ParameterType.INT,
            group = ParameterGroup.IMAGE,
            value = "832",
            source = BindingSource.UPSTREAM,
            upstreamNodeId = "5",
            upstreamInput = "width",
            classType = "PrimitiveInt",
        )
        val upH = ParameterCandidate(
            id = "11:value",
            nodeId = "11",
            inputName = "value",
            label = "高度",
            type = ParameterType.INT,
            group = ParameterGroup.IMAGE,
            value = "1216",
            source = BindingSource.UPSTREAM,
            upstreamNodeId = "5",
            upstreamInput = "height",
            classType = "PrimitiveInt",
        )
        val upstreamPair = ResolutionPresetPolicy.findWidthHeightPair(listOf(upW, upH))
        assertEquals("10:value", upstreamPair?.width?.id)
        assertEquals("11:value", upstreamPair?.height?.id)
    }

    @Test
    fun swapValuesExchangesAndIgnoresEqualOrEmpty() {
        val pair = WidthHeightPair(
            width = intCandidate("4:width", "4", "width", "832"),
            height = intCandidate("4:height", "4", "height", "1216"),
        )
        assertEquals(
            mapOf("4:width" to "1216", "4:height" to "832"),
            ResolutionPresetPolicy.swapValues(pair),
        )

        val square = WidthHeightPair(
            width = intCandidate("4:width", "4", "width", "1024"),
            height = intCandidate("4:height", "4", "height", "1024"),
        )
        assertTrue(ResolutionPresetPolicy.swapValues(square).isEmpty())
    }

    @Test
    fun applyPresetAndMatchRespectBounds() {
        val pair = WidthHeightPair(
            width = intCandidate(
                "4:width",
                "4",
                "width",
                "1024",
                constraints = ParameterConstraints(min = 256.0, max = 1280.0),
            ),
            height = intCandidate(
                "4:height",
                "4",
                "height",
                "1024",
                constraints = ParameterConstraints(min = 256.0, max = 1280.0),
            ),
        )
        val landscape169 = ResolutionPreset("16:9", 1344, 768)
        assertEquals(
            mapOf("4:width" to "1280", "4:height" to "768"),
            ResolutionPresetPolicy.applyPreset(pair, landscape169),
        )

        val current = WidthHeightPair(
            width = pair.width.copy(value = "1280"),
            height = pair.height.copy(value = "768"),
        )
        assertTrue(ResolutionPresetPolicy.matchesPreset(current, landscape169))
        assertFalse(
            ResolutionPresetPolicy.matchesPreset(current, ResolutionPreset("1:1", 1024, 1024)),
        )
    }

    private fun intCandidate(
        id: String,
        nodeId: String,
        inputName: String,
        value: String,
        readOnly: Boolean = false,
        classType: String = "",
        constraints: ParameterConstraints = ParameterConstraints(),
    ) = ParameterCandidate(
        id = id,
        nodeId = nodeId,
        inputName = inputName,
        label = inputName,
        type = ParameterType.INT,
        group = ParameterGroup.IMAGE,
        value = value,
        readOnly = readOnly,
        classType = classType,
        constraints = constraints,
    )
}
