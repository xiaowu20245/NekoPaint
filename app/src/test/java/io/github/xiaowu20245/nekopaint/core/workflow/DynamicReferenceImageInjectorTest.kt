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

    @Test
    fun preservesUpstreamDimensionLinksAndFloatScalarsInsteadOfFallback1024() {
        val raw = """
            {
              "4": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sdxl.safetensors"}},
              "10": {"class_type": "PrimitiveInt", "inputs": {"value": 1024}},
              "11": {"class_type": "PrimitiveInt", "inputs": {"value": 1024}},
              "5": {"class_type": "EmptyLatentImage", "inputs": {"width": ["10", 0], "height": ["11", 0], "batch_size": 1}},
              "6": {"class_type": "CLIPTextEncode", "inputs": {"text": "1girl", "clip": ["4", 1]}},
              "7": {"class_type": "CLIPTextEncode", "inputs": {"text": "bad", "clip": ["4", 1]}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["4", 0], "positive": ["6", 0], "negative": ["7", 0], "latent_image": ["5", 0], "seed": 1, "steps": 20, "cfg": 7.0, "sampler_name": "euler", "scheduler": "normal", "denoise": 1.0}},
              "8": {"class_type": "VAEDecode", "inputs": {"samples": ["3", 0], "vae": ["4", 2]}},
              "9": {"class_type": "SaveImage", "inputs": {"images": ["8", 0]}}
            }
        """.trimIndent()
        val graph = parse(raw)
        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates.map { candidate ->
            when (candidate.id) {
                "10:value" -> candidate.copy(value = "832", selected = true)
                "11:value" -> candidate.copy(value = "1216", selected = true)
                else -> candidate
            }
        }
        val basePrompt = WorkflowJsonApplier.apply(raw, candidates)
        val injected = DynamicReferenceImageInjector.injectIfEnabled(
            rawJson = raw,
            prompt = basePrompt,
            target = compat.dynamicReferenceTarget,
            config = DynamicReferenceImageConfig(enabled = true, image = "sketch.png", denoise = 0.8),
        )

        assertEquals(832, injected["10"]!!.jsonObject["inputs"]!!.jsonObject["value"]?.jsonPrimitive?.intOrNull)
        assertEquals(1216, injected["11"]!!.jsonObject["inputs"]!!.jsonObject["value"]?.jsonPrimitive?.intOrNull)

        val encodeId = (injected["3"]!!.jsonObject["inputs"]!!.jsonObject["latent_image"] as JsonArray)[0].jsonPrimitive.content
        val scaleId = (injected[encodeId]!!.jsonObject["inputs"]!!.jsonObject["pixels"] as JsonArray)[0].jsonPrimitive.content
        val scaleInputs = injected[scaleId]!!.jsonObject["inputs"]!!.jsonObject
        val widthLink = scaleInputs["width"] as JsonArray
        val heightLink = scaleInputs["height"] as JsonArray
        assertEquals("10", widthLink[0].jsonPrimitive.content)
        assertEquals(0, widthLink[1].jsonPrimitive.intOrNull)
        assertEquals("11", heightLink[0].jsonPrimitive.content)
        assertEquals(0, heightLink[1].jsonPrimitive.intOrNull)

        // 标量为浮点字符串/数字时也按 8 对齐，不回退 1024
        val floatRaw = """
            {
              "4": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sdxl.safetensors"}},
              "5": {"class_type": "EmptyLatentImage", "inputs": {"width": 896.0, "height": 1152.0, "batch_size": 1}},
              "6": {"class_type": "CLIPTextEncode", "inputs": {"text": "1girl", "clip": ["4", 1]}},
              "7": {"class_type": "CLIPTextEncode", "inputs": {"text": "bad", "clip": ["4", 1]}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["4", 0], "positive": ["6", 0], "negative": ["7", 0], "latent_image": ["5", 0], "seed": 1, "steps": 20, "cfg": 7.0, "sampler_name": "euler", "scheduler": "normal", "denoise": 1.0}},
              "8": {"class_type": "VAEDecode", "inputs": {"samples": ["3", 0], "vae": ["4", 2]}},
              "9": {"class_type": "SaveImage", "inputs": {"images": ["8", 0]}}
            }
        """.trimIndent()
        val floatGraph = parse(floatRaw)
        val floatCompat = WorkflowCompatibilityAnalyzer.analyze(floatGraph, catalog = null)
        val floatPrompt = WorkflowJsonApplier.apply(floatRaw, emptyList())
        val floatInjected = DynamicReferenceImageInjector.inject(
            prompt = floatPrompt,
            target = floatCompat.dynamicReferenceTarget,
            config = DynamicReferenceImageConfig(enabled = true, image = "sketch.png", denoise = 0.75),
        )
        val floatEncodeId = (floatInjected["3"]!!.jsonObject["inputs"]!!.jsonObject["latent_image"] as JsonArray)[0].jsonPrimitive.content
        val floatScaleId = (floatInjected[floatEncodeId]!!.jsonObject["inputs"]!!.jsonObject["pixels"] as JsonArray)[0].jsonPrimitive.content
        val floatScaleInputs = floatInjected[floatScaleId]!!.jsonObject["inputs"]!!.jsonObject
        assertEquals(896, floatScaleInputs["width"]?.jsonPrimitive?.intOrNull)
        assertEquals(1152, floatScaleInputs["height"]?.jsonPrimitive?.intOrNull)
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
