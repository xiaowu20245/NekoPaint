package io.github.xiaowu20245.nekopaint.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 构造 ComfyUI `/view` 图片地址。
 *
 * 文件名和子目录可能包含空格、中文、`#`、`?` 等字符，必须交给 HttpUrl 编码，
 * 不能直接字符串拼接，否则服务器会收到错误的查询参数。
 */
object ComfyImageUrlBuilder {

    fun build(
        baseUrl: String,
        filename: String,
        subfolder: String,
        type: String,
    ): String? = runCatching {
        baseUrl.toHttpUrl()
            .newBuilder()
            .addPathSegment("view")
            .addQueryParameter("filename", filename)
            .addQueryParameter("subfolder", subfolder)
            .addQueryParameter("type", type)
            .build()
            .toString()
    }.getOrNull()

    /**
     * 根据 ComfyUI 图片引用值（如 `foo.png`、`sub/foo.png [output]`）构造 `/view` 预览地址。
     */
    fun buildInputPreview(
        baseUrl: String,
        reference: String,
    ): String? {
        val raw = reference.trim()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase()
        val (type, cleanPath) = when {
            lower.endsWith(" [output]") -> "output" to raw.dropLast(" [output]".length).trimEnd()
            lower.endsWith(" [temp]") -> "temp" to raw.dropLast(" [temp]".length).trimEnd()
            lower.endsWith(" [input]") -> "input" to raw.dropLast(" [input]".length).trimEnd()
            else -> "input" to raw
        }
        val normalized = cleanPath.replace('\\', '/')
        val lastSlash = normalized.lastIndexOf('/')
        val (subfolder, filename) = if (lastSlash >= 0) {
            normalized.substring(0, lastSlash).trim('/') to normalized.substring(lastSlash + 1)
        } else {
            "" to normalized
        }
        if (filename.isBlank()) return null
        return build(
            baseUrl = baseUrl,
            filename = filename,
            subfolder = subfolder,
            type = type,
        )
    }
}
