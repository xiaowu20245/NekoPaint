package io.github.xiaowu20245.nekopaint.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuiltinWorkflowModelMatcherTest {

    @Test
    fun avoidsAuxiliarySamAndPoseWeightsInCheckpointsFolder() {
        val options = listOf(
            """Anima_1.0\sam3.1_multiplex_fp16.safetensors""",
            "ZUKI anime ILL-V5.safetensors",
            "anything-v5-PrtRE.safetensors",
            "sam3.1_multiplex_fp16.safetensors",
            "sdpose_wholebody_fp16.safetensors",
            "waiIllustriousSDXL_v170.safetensors",
        )
        assertEquals(
            "ZUKI anime ILL-V5.safetensors",
            BuiltinWorkflowModelMatcher.pickPreferredCheckpoint(options),
        )
    }

    @Test
    fun fallsBackToFirstNonAuxiliaryWhenNoHintsMatch() {
        val options = listOf(
            "yolo_v8_face.safetensors",
            "my_custom_model_v2.safetensors",
        )
        assertEquals(
            "my_custom_model_v2.safetensors",
            BuiltinWorkflowModelMatcher.pickPreferredCheckpoint(options),
        )
    }

    @Test
    fun returnsNullOnEmptyOrNoneOnly() {
        assertNull(BuiltinWorkflowModelMatcher.pickPreferredCheckpoint(emptyList()))
        assertNull(BuiltinWorkflowModelMatcher.pickPreferredCheckpoint(listOf(" ", "None")))
    }

    @Test
    fun resolvesAnimaSplitDiffusionModelsWithoutSubfolderDuplicatesOrPixelSpace() {
        val result = BuiltinWorkflowModelMatcher.resolveSplitDiffusionModels(
            unetOptions = listOf(
                "custom_other.safetensors",
                "anima_baseV10.safetensors",
            ),
            clipOptions = listOf(
                """Anima_1.0\qwen_3_06b_base.safetensors""",
                "qwen_3_06b_base.safetensors",
            ),
            clipTypeOptions = listOf("stable_diffusion", "qwen_image", "flux2"),
            vaeOptions = listOf(
                "pixel_space",
                """Anima_1.0\qwen_image_vae.safetensors""",
                "qwen_image_vae.safetensors",
            ),
        )
        assertEquals("anima_baseV10.safetensors", result.unetName)
        assertEquals("qwen_3_06b_base.safetensors", result.clipName)
        assertEquals("stable_diffusion", result.clipType)
        assertEquals("qwen_image_vae.safetensors", result.vaeName)
    }

    @Test
    fun selectsQwenAndMossClipTypesAccordingToSupportedOptions() {
        val qwenType = BuiltinWorkflowModelMatcher.pickPreferredClipType(
            options = listOf("stable_diffusion", "qwen_image", "flux2"),
            preferredUnet = "qwen_image_20b.safetensors",
        )
        assertEquals("qwen_image", qwenType)

        val mossNativeType = BuiltinWorkflowModelMatcher.pickPreferredClipType(
            options = listOf("stable_diffusion", "qwen_image", "moss_image"),
            preferredUnet = "moss_tti_v1.safetensors",
        )
        assertEquals("moss_image", mossNativeType)

        val mossFallbackType = BuiltinWorkflowModelMatcher.pickPreferredClipType(
            options = listOf("stable_diffusion", "qwen_image"),
            preferredUnet = "moss_tti_v1.safetensors",
        )
        assertEquals("qwen_image", mossFallbackType)
    }
}
