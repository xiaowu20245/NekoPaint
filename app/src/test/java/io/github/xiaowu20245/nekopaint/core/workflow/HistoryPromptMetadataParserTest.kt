package io.github.xiaowu20245.nekopaint.core.workflow

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryPromptMetadataParserTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesArrayStyleHistoryPrompt() {
        val prompt = json.parseToJsonElement(
            """
            [0, "p1", {
              "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "models/anything.safetensors"}},
              "4": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 768}},
              "5": {"class_type": "KSampler", "inputs": {
                "seed": 42, "steps": 20, "cfg": 7.5,
                "sampler_name": "euler", "scheduler": "normal"
              }},
              "2": {"class_type": "CLIPTextEncode", "inputs": {"text": "a silver fish"}},
              "3": {"class_type": "CLIPTextEncode", "inputs": {"text": "blurry, low quality"}}
            }, {}, ["7"]]
            """.trimIndent(),
        )

        val metadata = HistoryPromptMetadataParser.fromPromptJson(prompt)

        assertEquals("a silver fish", metadata.prompt)
        assertEquals("blurry, low quality", metadata.negativePrompt)
        assertEquals("42", metadata.seed)
        assertEquals("20", metadata.steps)
        assertEquals("7.5", metadata.cfg)
        assertEquals("euler", metadata.sampler)
        assertEquals("normal", metadata.scheduler)
        assertEquals("anything.safetensors", metadata.model)
        assertEquals("512", metadata.width)
        assertEquals("768", metadata.height)
    }

    @Test
    fun parsesCustomPositiveNegativePromptNodes() {
        val prompt = json.parseToJsonElement(
            """
            {
              "5": {"class_type": "CLIPTextEncode", "inputs": {"text": "worst quality, low quality"}},
              "96": {"class_type": "WeiLinPromptUIWithoutLora", "inputs": {"positive": "original, 1girl, fox girl"}},
              "369": {"class_type": "WeiLinPromptUIWithoutLora", "inputs": {"positive": "hand"}},
              "42": {"class_type": "KSampler", "inputs": {"sampler_name": "euler_ancestral", "scheduler": "normal"}}
            }
            """.trimIndent(),
        )

        val metadata = HistoryPromptMetadataParser.fromPromptJson(prompt)

        assertEquals("original, 1girl, fox girl", metadata.prompt)
        assertEquals("worst quality, low quality", metadata.negativePrompt)
        assertEquals("euler_ancestral", metadata.sampler)
        assertEquals("normal", metadata.scheduler)
    }

    @Test
    fun parsesObjectStylePrompt() {
        val prompt = json.parseToJsonElement(
            """
            {
              "2": {"inputs": {"text": "cat"}},
              "5": {"inputs": {"sampler_name": "dpmpp_2m"}}
            }
            """.trimIndent(),
        )

        val metadata = HistoryPromptMetadataParser.fromPromptJson(prompt)

        assertEquals("cat", metadata.prompt)
        assertEquals("dpmpp_2m", metadata.sampler)
    }
}
