package io.github.xiaowu20245.nekopaint.core.workflow.lora

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.workflow.ParameterDetector
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCompatibilityAnalyzer
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParseResult
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParser
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicLoraInjectorTest {

    @Test
    fun detectsCheckpointWithClipAndWithoutClipAndUnetLoader() {
        val sd15 = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd15.safetensors"}},
              "2": {"class_type": "CLIPTextEncode", "inputs": {"text": "cat", "clip": ["1", 1]}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["1", 0], "positive": ["2", 0], "latent_image": ["4", 0]}},
              "4": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 512, "batch_size": 1}},
              "5": {"class_type": "VAEDecode", "inputs": {"samples": ["3", 0], "vae": ["1", 2]}},
              "6": {"class_type": "SaveImage", "inputs": {"images": ["5", 0]}}
            }
            """.trimIndent(),
        )
        val t1 = DynamicLoraInjector.detectTarget(sd15, WorkflowMode.TEXT_TO_IMAGE)
        assertNotNull(t1)
        assertEquals("1", t1?.sourceNodeId)
        assertEquals("CheckpointLoaderSimple", t1?.sourceClassType)
        assertTrue(t1?.supportsClip == true)

        val ckptModelOnly = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd.safetensors"}},
              "2": {"class_type": "KSampler", "inputs": {"model": ["1", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )
        val t2 = DynamicLoraInjector.detectTarget(ckptModelOnly, WorkflowMode.TEXT_TO_IMAGE)
        assertNotNull(t2)
        assertFalse(t2?.supportsClip == true)

        val fluxUnet = parse(
            """
            {
              "1": {"class_type": "UNETLoader", "inputs": {"unet_name": "flux1-dev.safetensors"}},
              "2": {"class_type": "BasicGuider", "inputs": {"model": ["1", 0]}},
              "3": {"class_type": "SamplerCustomAdvanced", "inputs": {"guider": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )
        val t3 = DynamicLoraInjector.detectTarget(fluxUnet, WorkflowMode.TEXT_TO_IMAGE)
        assertNotNull(t3)
        assertEquals("UNETLoader", t3?.sourceClassType)
        assertFalse(t3?.supportsClip == true)
    }

    @Test
    fun excludesExistingStacksMultiLoadersAndNonImageModes() {
        val existingStandard = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd.safetensors"}},
              "2": {"class_type": "LoraLoader", "inputs": {"lora_name": "a.safetensors", "strength_model": 1.0, "strength_clip": 1.0, "model": ["1", 0], "clip": ["1", 1]}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )
        assertNotNull(DynamicLoraInjector.detectTarget(existingStandard, WorkflowMode.TEXT_TO_IMAGE))

        val weiLin = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd.safetensors"}},
              "2": {"class_type": "WeiLinPromptUI", "inputs": {"positive": "hi", "lora_str": "[]", "clip": ["1", 1]}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["1", 0], "positive": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(weiLin, WorkflowMode.TEXT_TO_IMAGE))

        val rgthree = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd.safetensors"}},
              "2": {"class_type": "Lora Loader Stack (rgthree)", "inputs": {"model": ["1", 0], "lora_01": "None", "strength_01": 1.0}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(rgthree, WorkflowMode.TEXT_TO_IMAGE))

        val crStack = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sd.safetensors"}},
              "2": {"class_type": "CR LoRA Stack", "inputs": {"switch_1": "Off", "lora_name_1": "None"}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["1", 0], "latent_image": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(crStack, WorkflowMode.TEXT_TO_IMAGE))

        val multiLoader = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "base.safetensors"}},
              "2": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "refiner.safetensors"}},
              "3": {"class_type": "KSampler", "inputs": {"model": ["1", 0]}},
              "4": {"class_type": "KSampler", "inputs": {"model": ["2", 0], "latent_image": ["3", 0]}},
              "5": {"class_type": "SaveImage", "inputs": {"images": ["4", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(multiLoader, WorkflowMode.TEXT_TO_IMAGE))

        val wanDualUnet = parse(
            """
            {
              "1": {"class_type": "UNETLoader", "inputs": {"unet_name": "high.safetensors"}},
              "2": {"class_type": "UNETLoader", "inputs": {"unet_name": "low.safetensors"}},
              "3": {"class_type": "KSamplerAdvanced", "inputs": {"model": ["1", 0]}},
              "4": {"class_type": "KSamplerAdvanced", "inputs": {"model": ["2", 0], "latent_image": ["3", 0]}},
              "5": {"class_type": "SaveVideo", "inputs": {"video": ["4", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(wanDualUnet, WorkflowMode.VIDEO))

        val audioBase = parse(
            """
            {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "audio.safetensors"}},
              "2": {"class_type": "KSampler", "inputs": {"model": ["1", 0]}},
              "3": {"class_type": "SaveAudio", "inputs": {"audio": ["2", 0]}}
            }
            """.trimIndent(),
        )
        assertNull(DynamicLoraInjector.detectTarget(audioBase, WorkflowMode.AUDIO))
        assertNull(DynamicLoraInjector.detectTarget(audioBase, WorkflowMode.THREE_D))
        assertNull(DynamicLoraInjector.detectTarget(audioBase, WorkflowMode.OTHER))
    }

    @Test
    fun injectsMultiLoraLoaderChainAndPreservesVaeSlot() {
        val raw = """
            {
              "4": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "sdxl.safetensors"}},
              "5": {"class_type": "CLIPTextEncode", "inputs": {"text": "girl", "clip": ["4", 1]}},
              "6": {"class_type": "CLIPTextEncode", "inputs": {"text": "bad", "clip": ["4", 1]}},
              "7": {"class_type": "KSampler", "inputs": {"seed": 1, "steps": 20, "cfg": 7.0, "sampler_name": "euler", "scheduler": "normal", "denoise": 1.0, "model": ["4", 0], "positive": ["5", 0], "negative": ["6", 0]}},
              "8": {"class_type": "VAEDecode", "inputs": {"samples": ["7", 0], "vae": ["4", 2]}},
              "9": {"class_type": "SaveImage", "inputs": {"filename_prefix": "out", "images": ["8", 0]}}
            }
        """.trimIndent()
        val graph = parse(raw)
        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
        val detection = ParameterDetector.detect(graph, catalog = null)

        val noLora = DynamicLoraInjector.applyAndInject(
            rawJson = raw,
            candidates = detection.candidates,
            target = compat.dynamicLoraTarget,
            loras = emptyList(),
        )
        assertEquals(setOf("4", "5", "6", "7", "8", "9"), noLora.keys)

        val injected = DynamicLoraInjector.applyAndInject(
            rawJson = raw,
            candidates = detection.candidates,
            target = compat.dynamicLoraTarget,
            loras = listOf(
                DynamicLoraItem(file = "styleA.safetensors", modelStrength = 0.8, clipStrength = 0.6),
                DynamicLoraItem(file = "detailB.safetensors", modelStrength = 0.5, clipStrength = 0.4),
            ),
        )
        assertEquals(setOf("4", "5", "6", "7", "8", "9", "10", "11"), injected.keys)

        val node10 = injected["10"]!!.jsonObject
        assertEquals("LoraLoader", node10["class_type"]!!.jsonPrimitive.content)
        val n10Inputs = node10["inputs"]!!.jsonObject
        assertEquals("styleA.safetensors", n10Inputs["lora_name"]!!.jsonPrimitive.content)
        assertEquals(0.8, n10Inputs["strength_model"]!!.jsonPrimitive.doubleOrNull!!, 0.0001)
        assertEquals(0.6, n10Inputs["strength_clip"]!!.jsonPrimitive.doubleOrNull!!, 0.0001)
        assertLink(n10Inputs["model"], "4", 0)
        assertLink(n10Inputs["clip"], "4", 1)

        val node11 = injected["11"]!!.jsonObject
        val n11Inputs = node11["inputs"]!!.jsonObject
        assertLink(n11Inputs["model"], "10", 0)
        assertLink(n11Inputs["clip"], "10", 1)

        assertLink(injected["5"]!!.jsonObject["inputs"]!!.jsonObject["clip"], "11", 1)
        assertLink(injected["6"]!!.jsonObject["inputs"]!!.jsonObject["clip"], "11", 1)
        assertLink(injected["7"]!!.jsonObject["inputs"]!!.jsonObject["model"], "11", 0)
        // Slot 2 (VAE) remains directly wired to CheckpointLoaderSimple.
        assertLink(injected["8"]!!.jsonObject["inputs"]!!.jsonObject["vae"], "4", 2)
    }

    @Test
    fun injectsLoraLoaderModelOnlyForUnetLoader() {
        val raw = """
            {
              "12": {"class_type": "UNETLoader", "inputs": {"unet_name": "flux1-dev.safetensors"}},
              "22": {"class_type": "BasicGuider", "inputs": {"model": ["12", 0]}},
              "3": {"class_type": "SamplerCustomAdvanced", "inputs": {"guider": ["22", 0]}},
              "9": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
        """.trimIndent()
        val graph = parse(raw)
        val compat = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)
        val detection = ParameterDetector.detect(graph, catalog = null)

        val injected = DynamicLoraInjector.applyAndInject(
            rawJson = raw,
            candidates = detection.candidates,
            target = compat.dynamicLoraTarget,
            loras = listOf(DynamicLoraItem(file = "flux_lora.safetensors", modelStrength = 0.75, clipStrength = 0.3)),
        )
        assertEquals(setOf("12", "22", "3", "9", "23"), injected.keys)
        val loraNode = injected["23"]!!.jsonObject
        assertEquals("LoraLoaderModelOnly", loraNode["class_type"]!!.jsonPrimitive.content)
        val inputs = loraNode["inputs"]!!.jsonObject
        assertFalse(inputs.containsKey("clip"))
        assertFalse(inputs.containsKey("strength_clip"))
        assertLink(inputs["model"], "12", 0)
        assertLink(injected["22"]!!.jsonObject["inputs"]!!.jsonObject["model"], "23", 0)
    }

    private fun parse(raw: String) = (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph

    private fun assertLink(element: kotlinx.serialization.json.JsonElement?, nodeId: String, slot: Int) {
        val arr = element as JsonArray
        assertEquals(nodeId, arr[0].jsonPrimitive.content)
        assertEquals(slot, arr[1].jsonPrimitive.content.toInt())
    }
}
