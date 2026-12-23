package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.network.NodeInfoDto
import io.github.xiaowu20245.nekopaint.core.network.NodeInputsDto
import io.github.xiaowu20245.nekopaint.core.workflow.lora.DynamicLoraInjector
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinWorkflowCatalogTest {

    @Test
    fun allBuiltinWorkflowsParseAnalyzeAndPassMockCatalog() {
        val checkpoint = """Anima_1.0\ZUKI anime ILL-V5.safetensors"""
        val catalog = mockNativeCatalog(listOf(checkpoint))

        assertEquals(7, BuiltinWorkflowCatalog.all.size)
        BuiltinWorkflowCatalog.all.forEach { spec ->
            val raw = spec.buildApiJson(checkpoint)
            val parsed = WorkflowParser.parse(raw)
            assertTrue("解析失败: ${spec.id}", parsed is WorkflowParseResult.Success)
            val graph = (parsed as WorkflowParseResult.Success).graph

            val detection = ParameterDetector.detect(graph, catalog)
            assertTrue("不应该缺失原生节点(${spec.id}): ${detection.missingNodeTypes}", detection.missingNodeTypes.isEmpty())

            val candidates = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(detection.candidates, spec)
            val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                graph = graph,
                catalog = catalog,
                missingNodeTypes = detection.missingNodeTypes,
            )
            assertEquals("模式不匹配: ${spec.id}", spec.mode, compatibility.mode)
            assertTrue("ckpt 应正确还原转义路径(${spec.id})", candidates.any { it.inputName == "ckpt_name" && it.value == checkpoint })
            assertNotNull("应检测动态 LoRA 目标(${spec.id})", compatibility.dynamicLoraTarget)

            val errors = compatibility.issues.filter { it.severity.name == "ERROR" }
            assertTrue("不应包含兼容性错误(${spec.id}): $errors", errors.isEmpty())
        }
    }

    @Test
    fun inpaintPresetUsesRedMaskChannelAndExposesImageAndMaskSlots() {
        val spec = BuiltinWorkflowCatalog.findById("builtin_inpaint")!!
        val raw = spec.buildApiJson("model.safetensors")
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val maskNode = graph.nodes["11"]!!
        assertEquals("LoadImageMask", maskNode.classType)
        assertEquals("red", (maskNode.inputs["channel"] as JsonPrimitive).content)
        assertEquals("DifferentialDiffusion", graph.nodes["13"]?.classType)
        assertEquals("VAEEncode", graph.nodes["12"]?.classType)
        assertEquals("SetLatentNoiseMask", graph.nodes["14"]?.classType)

        val compositeNode = graph.nodes["15"]!!
        assertEquals("ImageCompositeMasked", compositeNode.classType)
        assertEquals("10", (compositeNode.inputs["destination"] as JsonArray)[0].jsonPrimitive.content)
        assertEquals("8", (compositeNode.inputs["source"] as JsonArray)[0].jsonPrimitive.content)
        assertEquals("11", (compositeNode.inputs["mask"] as JsonArray)[0].jsonPrimitive.content)
        assertEquals(true, (compositeNode.inputs["resize_source"] as JsonPrimitive).booleanOrNull)

        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, mockNativeCatalog(listOf("model.safetensors")))
        assertEquals(WorkflowMode.MASK_INPAINT, compat.mode)
        assertEquals(1, compat.imageSlots.size)
        assertEquals(1, compat.maskSlots.size)

        // 动态 LoRA 应正确串联在 DifferentialDiffusion 上游
        val withLora = DynamicLoraInjector.applyAndInject(
            rawJson = raw,
            candidates = emptyList(),
            target = compat.dynamicLoraTarget,
            loras = listOf(DynamicLoraItem(file = "style.safetensors", modelStrength = 0.8)),
        )
        val diffModelLink = withLora["13"]!!.jsonObject["inputs"]!!.jsonObject["model"] as JsonArray
        val loraNodeId = diffModelLink[0].jsonPrimitive.content
        assertEquals("LoraLoader", withLora[loraNodeId]!!.jsonObject["class_type"]?.jsonPrimitive?.content)
    }

    @Test
    fun hiresAndUpscaleExposeScaleByInSimpleMode() {
        val catalog = mockNativeCatalog(listOf("model.safetensors"))
        listOf("builtin_txt2img_hires" to "10:scale_by", "builtin_upscale" to "11:scale_by").forEach { (id, scaleId) ->
            val spec = BuiltinWorkflowCatalog.findById(id)!!
            val graph = (WorkflowParser.parse(spec.buildApiJson("model.safetensors")) as WorkflowParseResult.Success).graph
            val detection = ParameterDetector.detect(graph, catalog)
            val adjusted = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(detection.candidates, spec)
            assertTrue("$id 应在简单模式勾选 $scaleId", adjusted.first { it.id == scaleId }.selected)
        }
        val txt2imgSpec = BuiltinWorkflowCatalog.findById("builtin_txt2img")!!
        val txtGraph = (WorkflowParser.parse(txt2imgSpec.buildApiJson("model.safetensors")) as WorkflowParseResult.Success).graph
        val txtAdjusted = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(
            ParameterDetector.detect(txtGraph, catalog).candidates,
            txt2imgSpec,
        )
        assertFalse(txtAdjusted.first { it.id == "3:denoise" }.selected)
    }

    @Test
    fun outpaintAndAreaPresetsWireExpectedSlotsAndLabels() {
        val catalog = mockNativeCatalog(listOf("model.safetensors"))

        val outpaintSpec = BuiltinWorkflowCatalog.findById("builtin_outpaint")!!
        val outpaintGraph = (WorkflowParser.parse(outpaintSpec.buildApiJson("model.safetensors")) as WorkflowParseResult.Success).graph
        val outpaintDet = ParameterDetector.detect(outpaintGraph, catalog)
        val outpaintAdj = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(outpaintDet.candidates, outpaintSpec)
        val outpaintBinding = OutpaintLayoutPolicy.detect(outpaintAdj)
        assertNotNull("四周扩图应被 OutpaintLayoutPolicy 识别", outpaintBinding)
        assertTrue(outpaintAdj.first { it.id == "11:feathering" }.selected)

        val areaSpec = BuiltinWorkflowCatalog.findById("builtin_area_composition")!!
        val areaGraph = (WorkflowParser.parse(areaSpec.buildApiJson("model.safetensors")) as WorkflowParseResult.Success).graph
        val areaDet = ParameterDetector.detect(areaGraph, catalog)
        val areaAdj = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(areaDet.candidates, areaSpec)
        val areaBinding = AreaCompositionPolicy.detect(areaAdj)
        assertNotNull("双区构图应被 AreaCompositionPolicy 识别", areaBinding)
        assertEquals("全局正面提示词", areaAdj.first { it.id == "6:text" }.label)
        assertEquals("区域 A 提示词（左 / 上）", areaAdj.first { it.id == "10:text" }.label)
        assertEquals("区域 B 提示词（右 / 下）", areaAdj.first { it.id == "11:text" }.label)
        assertFalse(areaAdj.first { it.id == "3:denoise" }.selected)
    }

    @Test
    fun allSevenBuiltinPresetsConvertCleanlyToSplitDiffusion() {
        val catalog = mockNativeCatalog(listOf("model.safetensors"))
        val selection = SplitDiffusionModelSelection(
            unetName = "anima_baseV10.safetensors",
            clipName = "qwen_3_06b_base.safetensors",
            clipType = "stable_diffusion",
            vaeName = "qwen_image_vae.safetensors",
        )

        BuiltinWorkflowCatalog.all.forEach { spec ->
            val convertedJson = BuiltinWorkflowArchitectureSupport.convertCheckpointJsonToSplitDiffusion(
                rawJson = spec.buildApiJson(""),
                models = selection,
            )
            val parsed = WorkflowParser.parse(convertedJson)
            assertTrue("分体转换后解析失败: ${spec.id}", parsed is WorkflowParseResult.Success)
            val graph = (parsed as WorkflowParseResult.Success).graph

            assertEquals("UNETLoader", graph.nodes["4"]?.classType)
            assertEquals("CLIPLoader", graph.nodes["40"]?.classType)
            assertEquals("VAELoader", graph.nodes["41"]?.classType)

            val detection = ParameterDetector.detect(graph, catalog)
            val adjusted = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(
                candidates = detection.candidates,
                spec = spec,
                architecture = BuiltinWorkflowArchitecture.SPLIT_DIFFUSION,
            )
            val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                graph = graph,
                catalog = catalog,
                missingNodeTypes = detection.missingNodeTypes,
            )

            assertTrue(
                "${spec.id} 不应缺少节点: ${detection.missingNodeTypes}",
                detection.missingNodeTypes.isEmpty(),
            )
            val errors = compatibility.issues.filter { it.severity.name == "ERROR" }
            assertTrue("${spec.id} 不应有兼容错误: $errors", errors.isEmpty())
            assertTrue("${spec.id} 应露出 UNet 模型", adjusted.first { it.id == "4:unet_name" }.selected)
            assertTrue("${spec.id} 应露出 CLIP 模型", adjusted.first { it.id == "40:clip_name" }.selected)
            assertTrue("${spec.id} 应露出 CLIP 类型", adjusted.first { it.id == "40:type" }.selected)
            assertTrue("${spec.id} 应露出 VAE", adjusted.first { it.id == "41:vae_name" }.selected)
            assertEquals("4.0", adjusted.first { it.id == "3:cfg" }.value)
            assertEquals("euler", adjusted.first { it.id == "3:sampler_name" }.value)
            assertEquals("simple", adjusted.first { it.id == "3:scheduler" }.value)

            val splitSource = BuiltinWorkflowArchitectureSupport.sourceFileNameFor(
                spec = spec,
                architecture = BuiltinWorkflowArchitecture.SPLIT_DIFFUSION,
            )
            assertTrue(splitSource != spec.sourceFileName)
        }

        // 双阶段高清放大应保留二阶段 0.45 重绘幅度，同时更新为 euler/simple/cfg 4.0
        val hiresSpec = BuiltinWorkflowCatalog.findById("builtin_txt2img_hires")!!
        val hiresSplit = BuiltinWorkflowArchitectureSupport.convertCheckpointJsonToSplitDiffusion(
            rawJson = hiresSpec.buildApiJson(""),
            models = selection,
        )
        val hiresGraph = (WorkflowParser.parse(hiresSplit) as WorkflowParseResult.Success).graph
        val hiresParams = ParameterDetector.detect(hiresGraph, catalog).candidates
        assertEquals("0.45", hiresParams.first { it.id == "12:denoise" }.value)
        assertEquals("4.0", hiresParams.first { it.id == "12:cfg" }.value)
    }

    private fun mockNativeCatalog(checkpoints: List<String>): NodeCatalog {
        fun combo(vararg items: String) = JsonArray(listOf(JsonArray(items.map(::JsonPrimitive))))
        val scalarInt = JsonArray(listOf(JsonPrimitive("INT"), JsonObject(emptyMap())))
        val scalarFloat = JsonArray(listOf(JsonPrimitive("FLOAT"), JsonObject(emptyMap())))
        val scalarBool = JsonArray(listOf(JsonPrimitive("BOOLEAN"), JsonObject(emptyMap())))
        val scalarStr = JsonArray(listOf(JsonPrimitive("STRING"), JsonObject(emptyMap())))
        val refModel = JsonArray(listOf(JsonPrimitive("MODEL")))
        val refClip = JsonArray(listOf(JsonPrimitive("CLIP")))
        val refCond = JsonArray(listOf(JsonPrimitive("CONDITIONING")))
        val refLatent = JsonArray(listOf(JsonPrimitive("LATENT")))
        val refVae = JsonArray(listOf(JsonPrimitive("VAE")))
        val refImage = JsonArray(listOf(JsonPrimitive("IMAGE")))
        val refMask = JsonArray(listOf(JsonPrimitive("MASK")))

        fun node(vararg req: Pair<String, kotlinx.serialization.json.JsonElement>) = NodeInfoDto(
            input = NodeInputsDto(required = mapOf(*req)),
        )

        return NodeCatalog(
            mapOf(
                "CheckpointLoaderSimple" to node("ckpt_name" to combo(*checkpoints.toTypedArray())),
                "UNETLoader" to node(
                    "unet_name" to combo("anima_baseV10.safetensors"),
                    "weight_dtype" to combo("default", "fp8_e4m3fn"),
                ),
                "CLIPLoader" to node(
                    "clip_name" to combo("qwen_3_06b_base.safetensors"),
                    "type" to combo("stable_diffusion", "qwen_image", "flux2"),
                ),
                "VAELoader" to node("vae_name" to combo("qwen_image_vae.safetensors", "pixel_space")),
                "EmptyLatentImage" to node("width" to scalarInt, "height" to scalarInt, "batch_size" to scalarInt),
                "CLIPTextEncode" to node("text" to scalarStr, "clip" to refClip),
                "ConditioningSetArea" to node(
                    "conditioning" to refCond,
                    "width" to scalarInt,
                    "height" to scalarInt,
                    "x" to scalarInt,
                    "y" to scalarInt,
                    "strength" to scalarFloat,
                ),
                "ConditioningCombine" to node("conditioning_1" to refCond, "conditioning_2" to refCond),
                "KSampler" to node(
                    "model" to refModel,
                    "seed" to scalarInt,
                    "steps" to scalarInt,
                    "cfg" to scalarFloat,
                    "sampler_name" to combo("euler", "euler_ancestral"),
                    "scheduler" to combo("normal", "karras", "simple"),
                    "positive" to refCond,
                    "negative" to refCond,
                    "latent_image" to refLatent,
                    "denoise" to scalarFloat,
                ),
                "VAEDecode" to node("samples" to refLatent, "vae" to refVae),
                "VAEEncode" to node("pixels" to refImage, "vae" to refVae),
                "VAEEncodeForInpaint" to node("pixels" to refImage, "vae" to refVae, "mask" to refMask, "grow_mask_by" to scalarInt),
                "DifferentialDiffusion" to node("model" to refModel),
                "SetLatentNoiseMask" to node("samples" to refLatent, "mask" to refMask),
                "ImageCompositeMasked" to node(
                    "destination" to refImage,
                    "source" to refImage,
                    "x" to scalarInt,
                    "y" to scalarInt,
                    "resize_source" to scalarBool,
                ),
                "LoadImage" to node("image" to combo("a.png")),
                "LoadImageMask" to node("image" to combo("a.png"), "channel" to combo("alpha", "red", "green", "blue")),
                "ImagePadForOutpaint" to node(
                    "image" to refImage,
                    "left" to scalarInt,
                    "top" to scalarInt,
                    "right" to scalarInt,
                    "bottom" to scalarInt,
                    "feathering" to scalarInt,
                ),
                "ImageScaleBy" to node("image" to refImage, "upscale_method" to combo("nearest-exact", "lanczos"), "scale_by" to scalarFloat),
                "SaveImage" to node("images" to refImage, "filename_prefix" to scalarStr),
            ),
        )
    }
}
