package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.BindingSource
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageTarget
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowParameterValidatorTest {

    @Test
    fun `rejects non finite and overflow float values on submit and save`() {
        val badFloats = listOf("NaN", "Infinity", "-Infinity", "1e500", "abc")
        badFloats.forEach { bad ->
            val template = templateWith(
                candidate(
                    id = "3:cfg",
                    type = ParameterType.FLOAT,
                    value = bad,
                    constraints = ParameterConstraints(min = 1.0, max = 30.0),
                ),
            )
            val submitErrors = WorkflowParameterValidator.validateForSubmit(template)
            val saveErrors = WorkflowParameterValidator.validateForSave(template)
            assertEquals(FieldError.Local(R.string.workflow_invalid_float), submitErrors["3:cfg"])
            assertEquals(FieldError.Local(R.string.workflow_invalid_float), saveErrors["3:cfg"])
        }
    }

    @Test
    fun `enforces finite bounds and ignores non finite constraint limits`() {
        val outOfRange = templateWith(
            candidate(
                id = "3:steps",
                type = ParameterType.INT,
                value = "0",
                constraints = ParameterConstraints(min = 1.0, max = 100.0),
            ),
            candidate(
                id = "3:cfg",
                type = ParameterType.FLOAT,
                value = "7.5",
                constraints = ParameterConstraints(min = Double.NaN, max = Double.POSITIVE_INFINITY),
            ),
        )

        val errors = WorkflowParameterValidator.validateForSubmit(outOfRange)
        assertEquals(FieldError.Local(R.string.workflow_out_of_range), errors["3:steps"])
        assertFalse("3:cfg" in errors)
    }

    @Test
    fun `validates numeric unknown fields while allowing free text unknown fields`() {
        val template = templateWith(
            candidate(
                id = "9:ratio",
                type = ParameterType.UNKNOWN,
                defaultValue = "0.5",
                value = "NaN",
            ),
            candidate(
                id = "9:count",
                type = ParameterType.UNKNOWN,
                defaultValue = "4",
                value = "abc",
            ),
            candidate(
                id = "9:note",
                type = ParameterType.UNKNOWN,
                defaultValue = "hello",
                value = "world",
            ),
        )

        val errors = WorkflowParameterValidator.validateForSubmit(template)
        assertEquals(FieldError.Local(R.string.workflow_invalid_float), errors["9:ratio"])
        assertEquals(FieldError.Local(R.string.workflow_invalid_int), errors["9:count"])
        assertFalse("9:note" in errors)
    }

    @Test
    fun `save validation allows empty image slot while rejecting invalid unselected numeric draft`() {
        val template = templateWith(
            candidate(
                id = "10:image",
                type = ParameterType.IMAGE,
                value = "",
                selected = true,
            ),
            candidate(
                id = "11:batch",
                type = ParameterType.INT,
                value = "not-a-number",
                selected = false,
            ),
        )

        val saveErrors = WorkflowParameterValidator.validateForSave(template)
        assertFalse("10:image" in saveErrors)
        assertEquals(FieldError.Local(R.string.workflow_invalid_int), saveErrors["11:batch"])

        val submitErrors = WorkflowParameterValidator.validateForSubmit(template)
        assertTrue("10:image" in submitErrors)
        assertFalse("11:batch" in submitErrors)
    }

    @Test
    fun `validates enabled dynamic reference image on submit while allowing paused or draft save`() {
        val compat = WorkflowCompatibility(
            mode = WorkflowMode.TEXT_TO_IMAGE,
            dynamicReferenceTarget = DynamicReferenceImageTarget(
                samplerNodeId = "3",
                samplerClassType = "KSampler",
                latentNodeId = "5",
                latentClassType = "EmptyLatentImage",
                vaeSourceNodeId = "4",
                vaeSourceOutputIndex = 2,
            ),
        )
        val enabledNoImage = templateWith(
            candidate(id = "3:steps", type = ParameterType.INT, value = "20"),
        ).copy(
            compatibility = compat,
            dynamicReferenceImage = DynamicReferenceImageConfig(enabled = true, image = "", denoise = 0.75),
        )
        val saveErr = WorkflowParameterValidator.validateForSave(enabledNoImage)
        assertFalse(DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID in saveErr)
        val submitErr = WorkflowParameterValidator.validateForSubmit(enabledNoImage)
        assertEquals(
            FieldError.Local(R.string.workflow_dynamic_ref_image_required),
            submitErr[DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID],
        )

        val pausedNoImage = enabledNoImage.copy(
            dynamicReferenceImage = DynamicReferenceImageConfig(enabled = false, image = "", denoise = 0.75),
        )
        assertFalse(
            DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID in
                WorkflowParameterValidator.validateForSubmit(pausedNoImage),
        )
    }

    private fun templateWith(vararg candidates: ParameterCandidate) = WorkflowTemplate(
        id = "t1",
        name = "Test",
        sourceFileName = "test.json",
        sourceHash = "hash",
        importedAt = 1L,
        nodeCount = 1,
        reachableNodeCount = 1,
        candidates = candidates.toList(),
    )

    private fun candidate(
        id: String,
        type: ParameterType,
        value: String,
        defaultValue: String = value,
        selected: Boolean = true,
        constraints: ParameterConstraints = ParameterConstraints(),
    ) = ParameterCandidate(
        id = id,
        nodeId = id.substringBefore(':'),
        inputName = id.substringAfter(':'),
        label = id,
        type = type,
        group = ParameterGroup.SAMPLING,
        defaultValue = defaultValue,
        value = value,
        constraints = constraints,
        source = BindingSource.DIRECT,
        selected = selected,
    )
}
