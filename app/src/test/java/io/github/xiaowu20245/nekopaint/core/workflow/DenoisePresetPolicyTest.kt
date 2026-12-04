package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DenoisePresetPolicyTest {

    @Test
    fun prefersSecondStageSubOneDenoiseWhenMultiplePresent() {
        val first = denoiseCandidate(nodeId = "3", value = "1.0")
        val second = denoiseCandidate(nodeId = "12", value = "0.45")
        val picked = DenoisePresetPolicy.findTargetCandidate(listOf(first, second))
        assertEquals("12:denoise", picked?.id)
    }

    @Test
    fun returnsNullWhenNoDenoisePresent() {
        val steps = ParameterCandidate(
            id = "3:steps",
            nodeId = "3",
            inputName = "steps",
            label = "步数",
            type = ParameterType.INT,
            group = ParameterGroup.SAMPLING,
            value = "20",
        )
        assertNull(DenoisePresetPolicy.findTargetCandidate(listOf(steps)))
    }

    @Test
    fun matchesPresetWithFloatTolerance() {
        val sketch = DenoisePresetPolicy.DEFAULT_PRESETS.first { it.kind == DenoisePresetKind.SKETCH }
        assertTrue(DenoisePresetPolicy.matchesPreset(denoiseCandidate("3", "0.85"), sketch))
        assertTrue(DenoisePresetPolicy.matchesPreset(denoiseCandidate("3", "0.850"), sketch))
        assertFalse(DenoisePresetPolicy.matchesPreset(denoiseCandidate("3", "0.75"), sketch))
    }

    private fun denoiseCandidate(nodeId: String, value: String) = ParameterCandidate(
        id = "$nodeId:denoise",
        nodeId = nodeId,
        inputName = "denoise",
        label = "重绘幅度",
        type = ParameterType.FLOAT,
        group = ParameterGroup.SAMPLING,
        value = value,
        classType = "KSampler",
    )
}
