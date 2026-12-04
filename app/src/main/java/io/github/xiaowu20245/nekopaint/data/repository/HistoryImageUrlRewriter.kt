package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.network.ComfyImageUrlBuilder

/**
 * 同机更新 IP / 端口后，按新 baseUrl 重建本地缓存历史的 `/view` 图片链接，
 * 避免旧记录仍指向失效 IP 导致缩略图、预览与保存失败。
 */
internal object HistoryImageUrlRewriter {

    fun rewrite(
        entries: List<HistoryEntry>,
        baseUrl: String,
    ): List<HistoryEntry> {
        if (entries.isEmpty() || baseUrl.isBlank()) return entries
        return entries.map { entry ->
            val updatedImages = entry.images.map { image ->
                if (image.filename.isBlank()) {
                    image
                } else {
                    val rebuilt = ComfyImageUrlBuilder.build(
                        baseUrl = baseUrl,
                        filename = image.filename,
                        subfolder = image.subfolder,
                        type = image.type,
                    )
                    if (rebuilt == image.url) image else image.copy(url = rebuilt)
                }
            }
            if (updatedImages == entry.images) entry else entry.copy(images = updatedImages)
        }
    }
}
