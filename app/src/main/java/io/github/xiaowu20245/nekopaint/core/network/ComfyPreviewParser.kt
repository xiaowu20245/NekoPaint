package io.github.xiaowu20245.nekopaint.core.network

import java.nio.ByteBuffer

/** ComfyUI binary preview frame: 4-byte event type, 4-byte image type, image payload. */
internal data class ParsedComfyPreview(
    val mimeType: String,
    val bytes: ByteArray,
)

internal fun parseComfyPreview(data: ByteArray): ParsedComfyPreview? {
    if (data.size <= 8) return null
    val buffer = ByteBuffer.wrap(data)
    val eventType = buffer.int
    if (eventType != PREVIEW_EVENT_TYPE) return null
    val imageType = buffer.int
    val mimeType = when (imageType) {
        IMAGE_TYPE_JPEG -> "image/jpeg"
        IMAGE_TYPE_PNG -> "image/png"
        else -> return null
    }
    val image = ByteArray(buffer.remaining())
    buffer.get(image)
    return ParsedComfyPreview(mimeType = mimeType, bytes = image)
}

private const val PREVIEW_EVENT_TYPE = 1
private const val IMAGE_TYPE_JPEG = 1
private const val IMAGE_TYPE_PNG = 2

/** 已归属到当前 prompt 的采样预览帧。 */
class ComfyPreviewFrame(
    val endpointKey: String,
    val connectionToken: Long,
    val socketToken: Long,
    val promptId: String?,
    val mimeType: String,
    val bytes: ByteArray,
    val receivedAt: Long,
)
