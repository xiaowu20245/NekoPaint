package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Bitmap
import android.net.Uri
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class WorkflowImageController(
    private val repository: WorkflowRepository,
    private val state: MutableStateFlow<WorkflowDetailUiState>,
    private val maskState: MutableStateFlow<MaskExportState>,
    private val sketchState: MutableStateFlow<SketchExportState>,
    private val maskScope: CoroutineScope,
    private val uploadScope: CoroutineScope,
) {

    fun uploadImage(candidateId: String, uri: Uri) {
        uploadToCandidate(candidateId) { repository.uploadImage(uri) }
    }

    fun uploadHistoryImage(candidateId: String, image: HistoryImage) {
        uploadToCandidate(candidateId) { repository.uploadHistoryImage(image) }
    }

    /**
     * 在后台按预算渲染蒙版并上传，Bitmap 只在本次导出内持有，所有路径 finally recycle。
     */
    fun exportMask(
        candidateId: String,
        strokes: List<MaskStroke>,
        sourceWidth: Int,
        sourceHeight: Int,
        inverted: Boolean = false,
        featherRatio: Float = 0f,
    ) {
        if (maskState.value.busy) return
        if ((strokes.isEmpty() && !inverted) || sourceWidth <= 0 || sourceHeight <= 0) {
            maskState.value = MaskExportState(
                error = NekoMessage(
                    NekoMessageKey.MASK_EXPORT_FAILED,
                    listOf("invalid mask bounds"),
                ),
            )
            return
        }
        maskState.value = MaskExportState(rendering = true)
        maskScope.launch {
            var bitmap: Bitmap? = null
            try {
                val target = MaskExportPolicy.targetSizeForFeather(
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                    featherEnabled = featherRatio > 0f,
                )
                // 让渲染完成并把 Bitmap 赋给可清理变量后再响应取消，避免返回窗口泄漏。
                bitmap = withContext(Dispatchers.Default + NonCancellable) {
                    MaskBitmapRenderer.render(target, strokes, inverted, featherRatio)
                }
                maskState.update { it.copy(rendering = false, uploading = true) }
                repository.uploadMask(bitmap)
                    .onSuccess { uploaded ->
                        state.update { state ->
                            val template = state.template ?: return@update state
                            state.copy(
                                template = template.copy(
                                    candidates = template.candidates.map { candidate ->
                                        if (candidate.id == candidateId) {
                                            candidate.copy(value = uploaded.reference)
                                        } else {
                                            candidate
                                        }
                                    },
                                ),
                                uploadedImageName = uploaded.fileName,
                                imageUploadError = null,
                                dirty = true,
                                saved = false,
                                fieldErrors = state.fieldErrors - candidateId,
                                submission = null,
                                submitError = null,
                            )
                        }
                        maskState.value = MaskExportState(success = true)
                    }
                    .onFailure { throwable ->
                        maskState.value = MaskExportState(
                            error = throwable.toWorkflowMessage(NekoMessageKey.MASK_UPLOAD_FAILED),
                        )
                    }
            } catch (oom: OutOfMemoryError) {
                maskState.value = MaskExportState(
                    error = NekoMessage(
                        NekoMessageKey.MASK_EXPORT_FAILED,
                        listOf("OutOfMemoryError"),
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                maskState.value = MaskExportState(
                    error = throwable.toWorkflowMessage(NekoMessageKey.MASK_EXPORT_FAILED),
                )
            } finally {
                bitmap?.recycle()
                maskState.update { state ->
                    if (state.busy) state.copy(rendering = false, uploading = false) else state
                }
            }
        }
    }

    fun resetMaskExportState() {
        maskState.value = MaskExportState()
    }

    /**
     * 在后台把彩色草图/色块（可选叠在已有底图上）渲染为 PNG 并上传到 ComfyUI input 目录。
     */
    fun exportSketch(
        candidateId: String,
        strokes: List<SketchStroke>,
        width: Int,
        height: Int,
        backgroundArgb: Int,
        softBlur: Boolean,
        baseImageUrl: String? = null,
    ) {
        if (sketchState.value.busy) return
        if (width <= 0 || height <= 0) {
            sketchState.value = SketchExportState(
                error = NekoMessage(
                    NekoMessageKey.SKETCH_EXPORT_FAILED,
                    listOf("invalid sketch bounds"),
                ),
            )
            return
        }
        sketchState.value = SketchExportState(rendering = true)
        maskScope.launch {
            var baseBitmap: Bitmap? = null
            var bitmap: Bitmap? = null
            try {
                baseBitmap = if (!baseImageUrl.isNullOrBlank()) {
                    repository.downloadImageBitmap(
                        url = baseImageUrl,
                        maxSide = SketchEditorPolicy.MAX_EXPORT_SIDE,
                    ).getOrThrow()
                } else {
                    null
                }
                bitmap = withContext(Dispatchers.Default + NonCancellable) {
                    SketchBitmapRenderer.render(
                        width = width,
                        height = height,
                        backgroundArgb = backgroundArgb,
                        strokes = strokes,
                        softBlur = softBlur,
                        baseImage = baseBitmap,
                    )
                }
                sketchState.update { it.copy(rendering = false, uploading = true) }
                repository.uploadSketch(bitmap)
                    .onSuccess { uploaded ->
                        applyUploadedImageSuccess(candidateId, uploaded)
                        sketchState.value = SketchExportState(success = true)
                    }
                    .onFailure { throwable ->
                        sketchState.value = SketchExportState(
                            error = throwable.toWorkflowMessage(NekoMessageKey.SKETCH_UPLOAD_FAILED),
                        )
                    }
            } catch (oom: OutOfMemoryError) {
                sketchState.value = SketchExportState(
                    error = NekoMessage(
                        NekoMessageKey.SKETCH_EXPORT_FAILED,
                        listOf("OutOfMemoryError"),
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                sketchState.value = SketchExportState(
                    error = throwable.toWorkflowMessage(NekoMessageKey.SKETCH_EXPORT_FAILED),
                )
            } finally {
                bitmap?.recycle()
                baseBitmap?.recycle()
                sketchState.update { current ->
                    if (current.busy) current.copy(rendering = false, uploading = false) else current
                }
            }
        }
    }

    fun resetSketchExportState() {
        sketchState.value = SketchExportState()
    }

    private fun uploadToCandidate(
        candidateId: String,
        upload: suspend () -> Result<UploadedImageRef>,
    ) {
        if (state.value.uploadingCandidateId != null) return
        uploadScope.launch {
            state.update {
                it.copy(
                    uploadingCandidateId = candidateId,
                    uploadedImageName = null,
                    imageUploadError = null,
                )
            }
            upload()
                .onSuccess { uploaded ->
                    applyUploadedImageSuccess(candidateId, uploaded)
                }
                .onFailure { throwable ->
                    state.update {
                        it.copy(
                            uploadingCandidateId = null,
                            imageUploadError = throwable.toWorkflowMessage(
                                NekoMessageKey.IMAGE_UPLOAD_FAILED,
                            ),
                        )
                    }
                }
        }
    }

    private fun applyUploadedImageSuccess(
        candidateId: String,
        uploaded: UploadedImageRef,
    ) {
        state.update { current ->
            val template = current.template ?: return@update current
            val updatedTemplate = if (candidateId == DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID) {
                val baseRef = template.dynamicReferenceImage ?: DynamicReferenceImageConfig()
                template.copy(
                    dynamicReferenceImage = baseRef.copy(
                        enabled = true,
                        image = uploaded.reference,
                    ),
                )
            } else {
                template.copy(
                    candidates = template.candidates.map { candidate ->
                        if (candidate.id == candidateId) {
                            candidate.copy(value = uploaded.reference)
                        } else {
                            candidate
                        }
                    },
                )
            }
            current.copy(
                template = updatedTemplate,
                uploadingCandidateId = null,
                uploadedImageName = uploaded.fileName,
                uploadedImageSources = uploaded.toMaskSource()?.let { source ->
                    mergeMaskSourceImages(
                        uploaded = listOf(source) + current.uploadedImageSources,
                        history = emptyList(),
                    )
                } ?: current.uploadedImageSources,
                dirty = true,
                saved = false,
                fieldErrors = current.fieldErrors - candidateId,
                submission = null,
                submitError = null,
            )
        }
    }

    fun clearImageUploadNotice() {
        state.update {
            it.copy(uploadedImageName = null, imageUploadError = null)
        }
    }
}
