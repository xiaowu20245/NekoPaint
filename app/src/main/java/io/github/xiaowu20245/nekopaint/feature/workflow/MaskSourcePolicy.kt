package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.network.ComfyImageUrlBuilder
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowImageSendPolicy

internal const val MASK_SOURCE_LIMIT = 60

/**
 * 若当前工作流已选定非蒙版输入原图，则直接解析为蒙版编辑器默认底图。
 */
internal fun resolveInitialMaskImage(
    template: WorkflowTemplate,
    maskCandidateId: String,
    serverBaseUrl: String?,
): HistoryImage? {
    val baseUrl = serverBaseUrl?.takeIf { it.isNotBlank() } ?: return null
    val maskNodeIds = template.compatibility
        ?.maskSlots
        ?.map { it.nodeId }
        ?.toSet()
        .orEmpty()
    val preferred = WorkflowImageSendPolicy.pickDefaultImageCandidate(template)
        ?.takeIf {
            it.id != maskCandidateId &&
                it.nodeId !in maskNodeIds &&
                it.value.isNotBlank()
        }
    val candidate = preferred ?: template.candidates.firstOrNull {
        !it.readOnly &&
            it.type == ParameterType.IMAGE &&
            it.id != maskCandidateId &&
            it.nodeId !in maskNodeIds &&
            it.value.isNotBlank()
    } ?: return null
    val url = ComfyImageUrlBuilder.buildInputPreview(baseUrl, candidate.value) ?: return null
    val clean = candidate.value.trim()
        .replace(Regex(" \\[(?:output|temp|input)\\]$", RegexOption.IGNORE_CASE), "")
        .trimEnd()
        .replace('\\', '/')
    val lastSlash = clean.lastIndexOf('/')
    val (subfolder, filename) = if (lastSlash >= 0) {
        clean.substring(0, lastSlash).trim('/') to clean.substring(lastSlash + 1)
    } else {
        "" to clean
    }
    if (filename.isBlank()) return null
    return HistoryImage(
        filename = filename,
        subfolder = subfolder,
        type = "input",
        url = url,
    )
}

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
