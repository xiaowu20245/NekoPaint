package io.github.xiaowu20245.nekopaint.core.workflow

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.InflaterInputStream

sealed interface PngWorkflowExtractResult {
    data object NotPng : PngWorkflowExtractResult
    data class ApiPromptFound(val promptJson: String) : PngWorkflowExtractResult
    data object UiWorkflowOnly : PngWorkflowExtractResult
    data object NoWorkflowMetadata : PngWorkflowExtractResult
}

/**
 * 从 ComfyUI 生成的 PNG 原图 `tEXt` / `iTXt` / `zTXt` 数据块提取工作流 JSON。
 *
 * 优先级：`prompt`（API 格式）> `workflow`（仅 UI 画布格式）。
 */
object PngWorkflowExtractor {

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
    )

    private const val DEFAULT_MAX_TEXT_BYTES = 10 * 1024 * 1024

    fun extract(
        bytes: ByteArray,
        maxTextBytes: Int = DEFAULT_MAX_TEXT_BYTES,
    ): PngWorkflowExtractResult {
        if (bytes.size < PNG_SIGNATURE.size) return PngWorkflowExtractResult.NotPng
        for (i in PNG_SIGNATURE.indices) {
            if (bytes[i] != PNG_SIGNATURE[i]) return PngWorkflowExtractResult.NotPng
        }

        var promptJson: String? = null
        var hasUiWorkflow = false
        var offset = PNG_SIGNATURE.size

        while (offset + 8 <= bytes.size) {
            val lengthLong = ((bytes[offset].toInt() and 0xFF).toLong() shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF).toLong() shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF).toLong() shl 8) or
                (bytes[offset + 3].toInt() and 0xFF).toLong()
            if (lengthLong < 0L || lengthLong > Int.MAX_VALUE) break
            val length = lengthLong.toInt()
            val dataStart = offset + 8
            val nextOffset = dataStart.toLong() + length.toLong() + 4L
            if (nextOffset > bytes.size.toLong()) break

            val chunkType = String(bytes, offset + 4, 4, Charsets.ISO_8859_1)
            when (chunkType) {
                "tEXt" -> parseTextChunk(bytes, dataStart, length)?.let { (k, v) ->
                    if (k == "prompt" && v.isNotBlank() && promptJson == null) promptJson = v
                    if (k == "workflow" && v.isNotBlank()) hasUiWorkflow = true
                }

                "zTXt" -> parseZtxtChunk(bytes, dataStart, length, maxTextBytes)?.let { (k, v) ->
                    if (k == "prompt" && v.isNotBlank() && promptJson == null) promptJson = v
                    if (k == "workflow" && v.isNotBlank()) hasUiWorkflow = true
                }

                "iTXt" -> parseItxtChunk(bytes, dataStart, length, maxTextBytes)?.let { (k, v) ->
                    if (k == "prompt" && v.isNotBlank() && promptJson == null) promptJson = v
                    if (k == "workflow" && v.isNotBlank()) hasUiWorkflow = true
                }

                "IEND" -> break
            }
            if (promptJson != null) {
                return PngWorkflowExtractResult.ApiPromptFound(promptJson)
            }
            offset = nextOffset.toInt()
        }

        return when {
            promptJson != null -> PngWorkflowExtractResult.ApiPromptFound(promptJson)
            hasUiWorkflow -> PngWorkflowExtractResult.UiWorkflowOnly
            else -> PngWorkflowExtractResult.NoWorkflowMetadata
        }
    }

    private fun parseTextChunk(
        bytes: ByteArray,
        start: Int,
        length: Int,
    ): Pair<String, String>? {
        val nul = indexOfZero(bytes, start, start + length)
        if (nul <= start) return null
        val keyword = String(bytes, start, nul - start, Charsets.ISO_8859_1)
        val textStart = nul + 1
        val textLength = start + length - textStart
        val text = decodeUtf8OrLatin1(bytes, textStart, textLength)
        return keyword to text
    }

    private fun parseZtxtChunk(
        bytes: ByteArray,
        start: Int,
        length: Int,
        maxTextBytes: Int,
    ): Pair<String, String>? {
        val end = start + length
        val nul = indexOfZero(bytes, start, end)
        if (nul <= start || nul + 2 > end) return null
        val keyword = String(bytes, start, nul - start, Charsets.ISO_8859_1)
        val method = bytes[nul + 1].toInt() and 0xFF
        if (method != 0) return null
        val compressedStart = nul + 2
        val text = inflateBounded(bytes, compressedStart, end - compressedStart, maxTextBytes)
            ?: return null
        return keyword to text
    }

    private fun parseItxtChunk(
        bytes: ByteArray,
        start: Int,
        length: Int,
        maxTextBytes: Int,
    ): Pair<String, String>? {
        val end = start + length
        val keywordEnd = indexOfZero(bytes, start, end)
        if (keywordEnd <= start || keywordEnd + 3 > end) return null
        val keyword = String(bytes, start, keywordEnd - start, Charsets.ISO_8859_1)
        val compressionFlag = bytes[keywordEnd + 1].toInt() and 0xFF
        val compressionMethod = bytes[keywordEnd + 2].toInt() and 0xFF
        val langEnd = indexOfZero(bytes, keywordEnd + 3, end)
        if (langEnd < 0) return null
        val translatedEnd = indexOfZero(bytes, langEnd + 1, end)
        if (translatedEnd < 0) return null
        val textStart = translatedEnd + 1
        val textLength = end - textStart
        val text = when (compressionFlag) {
            0 -> decodeUtf8OrLatin1(bytes, textStart, textLength)
            1 -> if (compressionMethod == 0) {
                inflateBounded(bytes, textStart, textLength, maxTextBytes) ?: return null
            } else {
                return null
            }
            else -> return null
        }
        return keyword to text
    }

    private fun indexOfZero(bytes: ByteArray, start: Int, end: Int): Int {
        for (i in start until end) {
            if (bytes[i] == 0.toByte()) return i
        }
        return -1
    }

    private fun inflateBounded(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        maxTextBytes: Int,
    ): String? {
        if (length <= 0) return ""
        return runCatching {
            InflaterInputStream(ByteArrayInputStream(bytes, offset, length)).use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > maxTextBytes) error("PNG text metadata exceeds limit")
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
        }.getOrNull()
    }

    private fun decodeUtf8OrLatin1(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        fallback: Charset = Charsets.ISO_8859_1,
    ): String {
        if (length <= 0) return ""
        return runCatching {
            String(bytes, offset, length, Charsets.UTF_8)
        }.getOrElse {
            String(bytes, offset, length, fallback)
        }
    }
}
