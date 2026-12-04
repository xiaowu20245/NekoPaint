package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaCompositionPolicyTest {

    @Test
    fun detectFindsBothAreaNodesAndExcludesAreaDimensionsFromCanvasPair() {
        val candidates = areaCandidates()
        val binding = AreaCompositionPolicy.detect(candidates)
        assertNotNull(binding)
        assertEquals("12", binding!!.areaA.nodeId)
        assertEquals("13", binding.areaB.nodeId)
        assertEquals("5:width", binding.canvasWidthId)
        assertEquals("5:height", binding.canvasHeightId)
        assertEquals(10, binding.consumedCandidateIds.size)
    }

    @Test
    fun detectReturnsNullIfCountIsNotTwo() {
        val onlyOne = areaCandidates().filterNot { it.nodeId == "13" }
        assertNull(AreaCompositionPolicy.detect(onlyOne))
    }

    @Test
    fun computeUpdatesSupportsHorizontalVerticalAndOverlap() {
        val candidates = areaCandidates()
        val binding = AreaCompositionPolicy.detect(candidates)!!

        val verticalNoOverlap = AreaCompositionPolicy.computeUpdates(
            binding = binding,
            canvasWidth = 832,
            canvasHeight = 1216,
            orientation = AreaSplitOrientation.VERTICAL,
            splitFraction = 0.5f,
            overlap = false,
            strength = 1.2,
        )
        assertEquals("0", verticalNoOverlap[binding.areaA.yId])
        assertEquals("608", verticalNoOverlap[binding.areaA.heightId])
        assertEquals("608", verticalNoOverlap[binding.areaB.yId])
        assertEquals("608", verticalNoOverlap[binding.areaB.heightId])
        assertEquals("832", verticalNoOverlap[binding.areaA.widthId])
        assertEquals("1.2", verticalNoOverlap[binding.areaA.strengthId])

        val horizontalOverlap = AreaCompositionPolicy.computeUpdates(
            binding = binding,
            canvasWidth = 1024,
            canvasHeight = 1024,
            orientation = AreaSplitOrientation.HORIZONTAL,
            splitFraction = 0.5f,
            overlap = true,
        )
        val aW = horizontalOverlap[binding.areaA.widthId]!!.toInt()
        val bX = horizontalOverlap[binding.areaB.xId]!!.toInt()
        assertTrue("开启交界过渡时区域 A 应向右越过分割点: $aW", aW > 512)
        assertTrue("开启交界过渡时区域 B 应向左越过分割点: $bX", bX < 512)
        assertEquals(0, aW % 8)
        assertEquals(0, bX % 8)
    }

    @Test
    fun syncForCanvasResizeRecalculatesRegionsWhenCanvasDimensionsChange() {
        val candidates = areaCandidates()
        val resized = AreaCompositionPolicy.syncForCanvasResize(
            candidates = candidates,
            incomingUpdates = mapOf(
                "5:width" to "832",
                "5:height" to "1216",
            ),
        )
        assertEquals("832", resized["5:width"])
        assertEquals("1216", resized["5:height"])
        // 原状态是左右平分+过渡：高度应自动跟成 1216，区域 B 宽+x=832
        assertEquals("1216", resized["12:height"])
        assertEquals("1216", resized["13:height"])
        val bX = resized["13:x"]!!.toInt()
        val bW = resized["13:width"]!!.toInt()
        assertEquals(832, bX + bW)
    }

    @Test
    fun readStateInfersInitialHorizontalWithOverlap() {
        val state = AreaCompositionPolicy.readState(
            binding = AreaCompositionPolicy.detect(areaCandidates())!!,
            candidates = areaCandidates(),
        )
        assertEquals(AreaSplitOrientation.HORIZONTAL, state.orientation)
        assertTrue(state.overlap)
        assertEquals(0.5f, state.splitFraction, 0.01f)
        assertEquals(1152, state.canvasWidth)
        assertEquals(896, state.canvasHeight)
        assertFalse(state.rectA.height != 896)
    }

    private fun areaCandidates() = listOf(
        ParameterCandidate(id = "5:width", nodeId = "5", inputName = "width", label = "宽度", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "1152", classType = "EmptyLatentImage"),
        ParameterCandidate(id = "5:height", nodeId = "5", inputName = "height", label = "高度", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "896", classType = "EmptyLatentImage"),
        ParameterCandidate(id = "12:x", nodeId = "12", inputName = "x", label = "X", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:y", nodeId = "12", inputName = "y", label = "Y", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:width", nodeId = "12", inputName = "width", label = "W", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "640", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:height", nodeId = "12", inputName = "height", label = "H", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "896", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:strength", nodeId = "12", inputName = "strength", label = "S", type = ParameterType.FLOAT, group = ParameterGroup.ADVANCED, value = "1.0", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:x", nodeId = "13", inputName = "x", label = "X", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "512", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:y", nodeId = "13", inputName = "y", label = "Y", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:width", nodeId = "13", inputName = "width", label = "W", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "640", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:height", nodeId = "13", inputName = "height", label = "H", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "896", selected = true, classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:strength", nodeId = "13", inputName = "strength", label = "S", type = ParameterType.FLOAT, group = ParameterGroup.ADVANCED, value = "1.0", selected = true, classType = "ConditioningSetArea"),
    )
}
