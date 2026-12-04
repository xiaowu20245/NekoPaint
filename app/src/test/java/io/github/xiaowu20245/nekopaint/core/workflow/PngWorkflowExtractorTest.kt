package io.github.xiaowu20245.nekopaint.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater

class PngWorkflowExtractorTest {

    @Test
    fun extractsApiPromptFromTextItxtAndZtxtChunks() {
        val promptJson = """{"1":{"class_type":"KSampler","inputs":{}}}"""

        val pngText = buildPng(textChunk("tEXt", "prompt", promptJson))
        assertEquals(
            PngWorkflowExtractResult.ApiPromptFound(promptJson),
            PngWorkflowExtractor.extract(pngText),
        )

        val pngItxtPlain = buildPng(itxtChunk("prompt", promptJson, compressed = false))
        assertEquals(
            PngWorkflowExtractResult.ApiPromptFound(promptJson),
            PngWorkflowExtractor.extract(pngItxtPlain),
        )

        val pngItxtCompressed = buildPng(itxtChunk("prompt", promptJson, compressed = true))
        assertEquals(
            PngWorkflowExtractResult.ApiPromptFound(promptJson),
            PngWorkflowExtractor.extract(pngItxtCompressed),
        )

        val pngZtxt = buildPng(ztxtChunk("prompt", promptJson))
        assertEquals(
            PngWorkflowExtractResult.ApiPromptFound(promptJson),
            PngWorkflowExtractor.extract(pngZtxt),
        )
    }

    @Test
    fun distinguishesUiWorkflowNoMetadataAndNonPng() {
        val pngUiOnly = buildPng(textChunk("tEXt", "workflow", """{"nodes":[]}"""))
        assertTrue(PngWorkflowExtractor.extract(pngUiOnly) is PngWorkflowExtractResult.UiWorkflowOnly)

        val pngNoWorkflow = buildPng(textChunk("tEXt", "Comment", "plain image"))
        assertTrue(
            PngWorkflowExtractor.extract(pngNoWorkflow) is PngWorkflowExtractResult.NoWorkflowMetadata,
        )

        assertTrue(
            PngWorkflowExtractor.extract("""{"1":{}}""".toByteArray()) is PngWorkflowExtractResult.NotPng,
        )
    }

    private fun buildPng(vararg chunks: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        chunks.forEach(out::write)
        out.write(chunk("IEND", ByteArray(0)))
        return out.toByteArray()
    }

    private fun textChunk(type: String, keyword: String, text: String): ByteArray {
        val payload = keyword.toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(0) +
            text.toByteArray(Charsets.UTF_8)
        return chunk(type, payload)
    }

    private fun ztxtChunk(keyword: String, text: String): ByteArray {
        val payload = keyword.toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(0, 0) +
            deflate(text.toByteArray(Charsets.UTF_8))
        return chunk("zTXt", payload)
    }

    private fun itxtChunk(keyword: String, text: String, compressed: Boolean): ByteArray {
        val header = keyword.toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(0, if (compressed) 1 else 0, 0, 0, 0)
        val rawText = text.toByteArray(Charsets.UTF_8)
        val body = if (compressed) deflate(rawText) else rawText
        return chunk("iTXt", header + body)
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun chunk(type: String, data: ByteArray): ByteArray {
        val typeBytes = type.toByteArray(Charsets.ISO_8859_1)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        return ByteBuffer.allocate(12 + data.size)
            .putInt(data.size)
            .put(typeBytes)
            .put(data)
            .putInt(crc)
            .array()
    }
}
