package io.github.xiaowu20245.nekopaint.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParameterDetectorTest {

    @Test
    fun resolvesPromptAndSizeFromUpstream() {
        val graph = (WorkflowParser.parse(WorkflowParserTest.SAMPLE_API) as WorkflowParseResult.Success).graph
        val detection = ParameterDetector.detect(graph, catalog = null)

        val positive = detection.candidates.firstOrNull { it.label == "正面提示词" }
        assertEquals("3", positive?.nodeId)
        assertEquals("text", positive?.inputName)
        assertEquals("a cat", positive?.defaultValue)

        val negative = detection.candidates.firstOrNull { it.label == "负面提示词" }
        assertEquals("5", negative?.nodeId)

        val width = detection.candidates.firstOrNull { it.label == "宽度" }
        assertEquals("6", width?.nodeId)
        assertEquals("value", width?.inputName)
        assertEquals("512", width?.defaultValue)

        val height = detection.candidates.firstOrNull { it.label == "高度" }
        assertEquals("7", height?.nodeId)
    }

    @Test
    fun exposesSamplerAndModelParameters() {
        val graph = (WorkflowParser.parse(WorkflowParserTest.SAMPLE_API) as WorkflowParseResult.Success).graph
        val detection = ParameterDetector.detect(graph, catalog = null)

        assertTrue(detection.candidates.any { it.label == "步数" && it.nodeId == "4" })
        assertTrue(detection.candidates.any { it.label == "CFG" && it.nodeId == "4" })
        assertTrue(detection.candidates.any { it.label == "模型" && it.nodeId == "1" })
        assertTrue(detection.candidates.any { it.label == "输出前缀" && it.nodeId == "9" })
    }

    @Test
    fun skipsStructuredObjectAndArrayInputs() {
        val raw = """
            {
              "1": {"class_type": "CustomNode", "inputs": {
                "text": "hello", "count": 3, "enabled": true,
                "widget": {"nested": 1}, "items": [1, 2, 3],
                "model": ["2", 0]
              }},
              "2": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "model"}},
              "3": {"class_type": "SaveImage", "inputs": {"filename_prefix": "x", "images": ["1", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph

        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        assertEquals(
            setOf("text", "count", "enabled"),
            candidates.filter { it.nodeId == "1" }.map { it.inputName }.toSet(),
        )
        assertTrue(candidates.none { it.inputName == "widget" || it.inputName == "items" })
    }

    @Test
    fun knownInputsAlsoRequireScalarValues() {
        val raw = """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": {"bad": true}}},
              "2": {"class_type": "SaveImage", "inputs": {"filename_prefix": "x", "images": ["1", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph

        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        assertTrue(candidates.none { it.id == "1:ckpt_name" })
    }

    @Test
    fun upstreamSizeAndPromptRequireScalarSources() {
        val raw = """
            {
              "1": {"class_type": "CustomConfig", "inputs": {"value": {"nested": 1}}},
              "2": {"class_type": "EmptyLatentImage", "inputs": {"width": ["1", 0], "height": 512, "batch_size": 1}},
              "3": {"class_type": "CLIPTextEncode", "inputs": {"text": ["1", 0], "clip": ["4", 0]}},
              "4": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "model"}},
              "5": {"class_type": "SaveImage", "inputs": {"filename_prefix": "x", "images": ["2", 0]}},
              "6": {"class_type": "SaveImage", "inputs": {"filename_prefix": "y", "images": ["3", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph

        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        assertTrue(candidates.none { it.inputName == "width" && it.nodeId == "1" })
        assertTrue(candidates.any { it.readOnly && it.id == "3:text" })
    }

    @Test
    fun nonReadOnlyPromptFallbackIsMarkedReadOnly() {
        val raw = """
            {
              "1": {"class_type": "CLIPTextEncode", "inputs": {"text": ["2", 0], "clip": ["3", 0]}, "_meta": {"title": "正面"}},
              "2": {"class_type": "MysteryText", "inputs": {"value": "hello"}},
              "3": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "model"}},
              "4": {"class_type": "SaveImage", "inputs": {"filename_prefix": "x", "images": ["1", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val detection = ParameterDetector.detect(graph, catalog = null)

        val prompt = detection.candidates.firstOrNull { it.label.contains("正面提示词") }
        assertEquals(true, prompt?.readOnly)
    }

    @Test
    fun offlineDetectionSuppliesSensibleSamplerBounds() {
        val graph = (WorkflowParser.parse(WorkflowParserTest.SAMPLE_API) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        val steps = candidates.first { it.id == "4:steps" }
        assertEquals(1.0, steps.constraints.min ?: -1.0, 0.0)
        assertEquals(10000.0, steps.constraints.max ?: -1.0, 0.0)

        val cfg = candidates.first { it.id == "4:cfg" }
        assertEquals(0.0, cfg.constraints.min ?: -1.0, 0.0)
        assertEquals(100.0, cfg.constraints.max ?: -1.0, 0.0)
    }

    @Test
    fun detectsFluxSplitSamplerAndEmptySD3LatentSize() {
        val raw = """
            {
              "1": {"class_type": "UNETLoader", "inputs": {"unet_name": "flux1-dev.safetensors"}},
              "2": {"class_type": "DualCLIPLoader", "inputs": {"clip_name1": "t5xxl.safetensors", "clip_name2": "clip_l.safetensors"}},
              "3": {"class_type": "CLIPTextEncode", "inputs": {"text": "a fennec fox girl", "clip": ["2", 0]}},
              "4": {"class_type": "FluxGuidance", "inputs": {"guidance": 3.5, "conditioning": ["3", 0]}},
              "5": {"class_type": "BasicGuider", "inputs": {"model": ["1", 0], "conditioning": ["4", 0]}},
              "6": {"class_type": "RandomNoise", "inputs": {"noise_seed": 42}},
              "7": {"class_type": "BasicScheduler", "inputs": {"scheduler": "simple", "steps": 20, "denoise": 1.0, "model": ["1", 0]}},
              "8": {"class_type": "KSamplerSelect", "inputs": {"sampler_name": "euler"}},
              "9": {"class_type": "EmptySD3LatentImage", "inputs": {"width": 1024, "height": 1024, "batch_size": 1}},
              "10": {"class_type": "SamplerCustomAdvanced", "inputs": {
                "noise": ["6", 0], "guider": ["5", 0], "sampler": ["8", 0], "sigmas": ["7", 0], "latent_image": ["9", 0]
              }},
              "11": {"class_type": "SaveImage", "inputs": {"filename_prefix": "flux", "images": ["10", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        val prompt = candidates.first { it.id == "3:text" }
        assertEquals("正面提示词", prompt.label)
        assertEquals(true, prompt.selected)

        val selectedIds = candidates.filter { it.selected }.map { it.id }.toSet()
        assertEquals(
            setOf("1:unet_name", "3:text", "4:guidance", "6:noise_seed", "7:steps", "7:denoise", "9:width", "9:height"),
            selectedIds,
        )

        val samplerSelect = candidates.first { it.id == "8:sampler_name" }
        assertEquals(false, samplerSelect.selected)
        assertEquals("采样器", samplerSelect.label)

        val clip1 = candidates.first { it.id == "2:clip_name1" }
        assertEquals(false, clip1.selected)
        assertEquals("CLIP 模型 1", clip1.label)
    }

    @Test
    fun detectsFlux2WithoutDuplicatingSchedulerDimensions() {
        val raw = """
            {
              "1": {"class_type": "EmptyFlux2LatentImage", "inputs": {"width": 1344, "height": 1024, "batch_size": 1}},
              "2": {"class_type": "Flux2Scheduler", "inputs": {"steps": 4, "width": 1344, "height": 1024}},
              "3": {"class_type": "SamplerCustomAdvanced", "inputs": {"sigmas": ["2", 0], "latent_image": ["1", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        assertTrue(candidates.first { it.id == "1:width" }.selected)
        assertTrue(candidates.first { it.id == "1:height" }.selected)
        assertTrue(candidates.first { it.id == "2:steps" }.selected)
        assertEquals(false, candidates.first { it.id == "2:width" }.selected)
        assertEquals(false, candidates.first { it.id == "2:height" }.selected)
    }

    @Test
    fun detectsQwenImageEditPrompts() {
        val raw = """
            {
              "1": {"class_type": "TextEncodeQwenImageEdit", "inputs": {"prompt": "wearing sunglasses"}},
              "2": {"class_type": "TextEncodeQwenImageEdit", "inputs": {"prompt": "blurry"}},
              "3": {"class_type": "KSampler", "inputs": {"positive": ["1", 0], "negative": ["2", 0], "seed": 1, "steps": 20, "cfg": 4.0, "denoise": 1.0}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        val positive = candidates.first { it.id == "1:prompt" }
        val negative = candidates.first { it.id == "2:prompt" }
        assertEquals("正面提示词", positive.label)
        assertEquals(true, positive.selected)
        assertEquals("负面提示词", negative.label)
        assertEquals(true, negative.selected)
    }

    @Test
    fun detectsVideoAndAudioParametersAndModelFolders() {
        val raw = """
            {
              "1": {"class_type": "EmptyHunyuanLatentVideo", "inputs": {"width": 848, "height": 480, "length": 73, "batch_size": 1}},
              "2": {"class_type": "SamplerCustom", "inputs": {"noise_seed": 7, "cfg": 3.0, "add_noise": true, "model": ["6", 0], "positive": ["5", 0], "negative": ["4", 0], "sigmas": ["3", 0], "latent_image": ["1", 0]}},
              "3": {"class_type": "LTXVScheduler", "inputs": {"steps": 30, "latent": ["1", 0]}},
              "4": {"class_type": "EmptyLatentAudio", "inputs": {"seconds": 47.6}},
              "5": {"class_type": "TextEncodeAceStepAudio", "inputs": {"tags": "jpop", "lyrics": "la la", "lyrics_strength": 1.0}},
              "6": {"class_type": "ImageOnlyCheckpointLoader", "inputs": {"ckpt_name": "zero123.ckpt"}},
              "7": {"class_type": "SaveVideo", "inputs": {"video": ["2", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        assertTrue(candidates.first { it.id == "1:width" }.selected)
        assertTrue(candidates.first { it.id == "1:length" }.selected)
        assertTrue(candidates.first { it.id == "2:noise_seed" }.selected)
        assertTrue(candidates.first { it.id == "2:cfg" }.selected)
        assertTrue(candidates.first { it.id == "3:steps" }.selected)
        assertTrue(candidates.first { it.id == "4:seconds" }.selected)
        assertTrue(candidates.first { it.id == "5:tags" }.selected)
        assertTrue(candidates.first { it.id == "5:lyrics" }.selected)
        assertTrue(candidates.first { it.id == "6:ckpt_name" }.selected)

        assertEquals("checkpoints", ModelInputResolver.folderFor("ImageOnlyCheckpointLoader", "ckpt_name"))
        assertEquals("text_encoders", ModelInputResolver.folderFor("DualCLIPLoader", "clip_name1"))
        assertEquals("text_encoders", ModelInputResolver.folderFor("QuadrupleCLIPLoader", "clip_name4"))
        assertEquals("controlnet", ModelInputResolver.folderFor("DiffControlNetLoader", "control_net_name"))
    }

    @Test
    fun detectsSeparateWidthAndHeightFromSingleUpstreamAspectNode() {
        val raw = """
            {
              "10": {"class_type": "CR SDXL Aspect Ratio", "inputs": {"width": 832, "height": 1216}},
              "5": {"class_type": "EmptyLatentImage", "inputs": {"width": ["10", 0], "height": ["10", 1], "batch_size": 1}},
              "3": {"class_type": "KSampler", "inputs": {"latent_image": ["5", 0], "seed": 1, "steps": 20, "cfg": 7.0, "denoise": 1.0}},
              "9": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
        """.trimIndent()
        val graph = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph
        val candidates = ParameterDetector.detect(graph, catalog = null).candidates

        val width = candidates.first { it.id == "10:width" }
        val height = candidates.first { it.id == "10:height" }
        assertEquals("宽度", width.label)
        assertEquals("832", width.value)
        assertEquals("width", width.upstreamInput)
        assertEquals("高度", height.label)
        assertEquals("1216", height.value)
        assertEquals("height", height.upstreamInput)

        val pair = ResolutionPresetPolicy.findWidthHeightPair(candidates)
        assertEquals("10:width", pair?.width?.id)
        assertEquals("10:height", pair?.height?.id)
    }
}
