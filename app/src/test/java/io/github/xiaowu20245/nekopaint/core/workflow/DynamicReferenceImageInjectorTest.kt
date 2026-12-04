package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.workflow.lora.DynamicLoraInjector
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicReferenceImageInjectorTest {

    @Test
    fun detectsTargetForTxt2ImgPresetsAndRejectsExistingImageOrVideoWorkflows() {
        listOf("builtin_txt2img", "builtin_txt2img_hires", "builtin_area_composition").forEach { id ->
            val spec = BuiltinWorkflowCatalog.findById(id)!!
            val ckptGraph = parse(spec.buildApiJson("sdxl.safetensors"))
            val ckptCompat = WorkflowCompatibilityAnalyzer.analyze(ckptGraph, catalog = null)
            assertNotNull("$id (checkpoint) 应支持动态参考图", ckptCompat.dynamicReferenceTarget)
            assertEquals("3", ckptCompat.dynamicReferenceTarget?.samplerNodeId)
            assertEquals("5", ckptCompat.dynamicReferenceTarget?.latentNodeId)
            assertEquals("4", ckptCompat.dynamicReferenceTarget?.vaeSourceNodeId)
            assertEquals(2, ckptCompat.dynamicReferenceTarget?.vaeSourceOutputIndex)

            val splitJson = BuiltinWorkflowArchitectureSupport.convertCheckpointJsonToSplitDiffusion(
                rawJson = spec.buildApiJson(""),
                models = SplitDiffusionModelSelection(
                    unetName = "anima_baseV10.safetensors",
                    clipName = "qwen_3_06b_base.safetensors",
                    clipType = "stable_diffusion",
                    vaeName = "qwen_image_vae.safetensors",
                ),
            )
            val splitGraph = parse(splitJson)
            val splitCompat = WorkflowCompatibilityAnalyzer.analyze(splitGraph, catalog = null)
            assertNotNull("$id (split) 应支持动态参考图", splitCompat.dynamicReferenceTarget)
            assertEquals("41", splitCompat.dynamicReferenceTarget?.vaeSourceNodeId)
            assertEquals(0, splitCompat.dynamicReferenceTarget?.vaeSourceOutputIndex)
        }

        listOf(
            "builtin_img2img_sketch",
            "builtin_inpaint",
            "builtin_outpaint",
            "builtin_upscale",
        ).forEach { id ->
            val spec = BuiltinWorkflowCatalog.findById(id)!!
            val graph = parse(spec.buildApiJson("sdxl.safetensors"))
            val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
            assertNull("$id 已有输入图槽，不应重复开放动态参考图", compat.dynamicReferenceTarget)
        }
    }

    @Test
    fun injectsScaleAndVaeEncodeOnSplitDiffusionEvenWithDynamicLorasAndResizedCanvas() {
        val spec = BuiltinWorkflowCatalog.findById("builtin_txt2img")!!
        val splitJson = BuiltinWorkflowArchitectureSupport.convertCheckpointJsonToSplitDiffusion(
            rawJson = spec.buildApiJson(""),
            models = SplitDiffusionModelSelection(
                unetName = "anima_baseV10.safetensors",
                clipName = "qwen_3_06b_base.safetensors",
                clipType = "stable_diffusion",
                vaeName = "qwen_image_vae.safetensors",
            ),
        )
        val graph = parse(splitJson)
        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates.map { candidate ->
            when (candidate.id) {
                "5:width" -> candidate.copy(value = "896", selected = true)
                "5:height" -> candidate.copy(value = "1152", selected = true)
                else -> candidate
            }
        }

        val withLora = DynamicLoraInjector.applyAndInject(
            rawJson = splitJson,
            candidates = candidates,
            target = compat.dynamicLoraTarget,
            loras = listOf(DynamicLoraItem(file = "style.safetensors", modelStrength = 0.8)),
        )

        // 暂停态或未设置时不改图
        assertSame(
            withLora,
            DynamicReferenceImageInjector.inject(
                prompt = withLora,
                target = compat.dynamicReferenceTarget,
                config = DynamicReferenceImageConfig(enabled = false, image = "sketch.png", denoise = 0.85),
            ),
        )

        val injected = DynamicReferenceImageInjector.injectIfEnabled(
            rawJson = splitJson,
            prompt = withLora,
            target = compat.dynamicReferenceTarget,
            config = DynamicReferenceImageConfig(enabled = true, image = "sketch.png", denoise = 0.85),
        )

        val samplerInputs = injected["3"]!!.jsonObject["inputs"]!!.jsonObject
        assertEquals(0.85, samplerInputs["denoise"]?.jsonPrimitive?.doubleOrNull ?: -1.0, 0.001)

        val encodeLink = samplerInputs["latent_image"] as JsonArray
        val encodeId = encodeLink[0].jsonPrimitive.content
        val encodeNode = injected[encodeId]!!.jsonObject
        assertEquals("VAEEncode", encodeNode["class_type"]?.jsonPrimitive?.content)
        val vaeLink = encodeNode["inputs"]!!.jsonObject["vae"] as JsonArray
        assertEquals("41", vaeLink[0].jsonPrimitive.content)
        assertEquals(0, vaeLink[1].jsonPrimitive.intOrNull)

        val scaleLink = encodeNode["inputs"]!!.jsonObject["pixels"] as JsonArray
        val scaleId = scaleLink[0].jsonPrimitive.content
        val scaleNode = injected[scaleId]!!.jsonObject
        assertEquals("ImageScale", scaleNode["class_type"]?.jsonPrimitive?.content)
        val scaleInputs = scaleNode["inputs"]!!.jsonObject
        assertEquals(896, scaleInputs["width"]?.jsonPrimitive?.intOrNull)
        assertEquals(1152, scaleInputs["height"]?.jsonPrimitive?.intOrNull)
        assertEquals("center", scaleInputs["crop"]?.jsonPrimitive?.content)

        val loadLink = scaleInputs["image"] as JsonArray
        val loadId = loadLink[0].jsonPrimitive.content
        val loadNode = injected[loadId]!!.jsonObject
        assertEquals("LoadImage", loadNode["class_type"]?.jsonPrimitive?.content)
        assertEquals("sketch.png", loadNode["inputs"]!!.jsonObject["image"]?.jsonPrimitive?.content)

        // 同时保留先前注入的 LoRA 节点
        assertTrue(injected.values.any { it.jsonObject["class_type"]?.jsonPrimitive?.content == "LoraLoaderModelOnly" })
    }

    @Test(expected = WorkflowApplyException::class)
    fun throwsWhenEnabledWithoutImage() {
        val spec = BuiltinWorkflowCatalog.findById("builtin_txt2img")!!
        val raw = spec.buildApiJson("sdxl.safetensors")
        val graph = parse(raw)
        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
        val prompt = WorkflowJsonApplier.apply(raw, emptyList())
        DynamicReferenceImageInjector.inject(
            prompt = prompt,
            target = compat.dynamicReferenceTarget,
            config = DynamicReferenceImageConfig(enabled = true, image = "", denoise = 0.75),
        )
    }

    private fun parse(raw: String) =
        (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
}
