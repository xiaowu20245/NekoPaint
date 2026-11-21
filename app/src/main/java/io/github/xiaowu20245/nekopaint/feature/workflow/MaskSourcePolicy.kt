package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef

internal const val MASK_SOURCE_LIMIT = 60

/** 刚上传到 ComfyUI input 的原图；没有可展示 URL 时不能作为蒙版来源。 */
internal fun UploadedImageRef.toMaskSource(): HistoryImage? {
    val imageUrl = url?.takeIf { it.isNotBlank() } ?: return null
    return HistoryImage(
        filename = fileName,
        subfolder = subfolder,
        type = "input",
        url = imageUrl,
    )
}

/**
 * 合并“本次刚上传的原图”和“历史输出图”，上传原图优先。
 * 按 URL（无 URL 时按 type/subfolder/filename）去重，避免重新上传后出现重复项。
 */
internal fun mergeMaskSourceImages(
    uploaded: List<HistoryImage>,
    history: List<HistoryEntry>,
    limit: Int = MASK_SOURCE_LIMIT,
): List<HistoryImage> {
    val output = history.flatMap { entry ->
        entry.images.filter { it.type == "output" }
    }
    return (uploaded + output)
        .distinctBy { image -> image.key() }
        .take(limit)
}

private fun HistoryImage.key(): String =
    url?.takeIf { it.isNotBlank() } ?: "$type/$subfolder/$filename"
