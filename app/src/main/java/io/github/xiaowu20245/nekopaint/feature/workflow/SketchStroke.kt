package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.geometry.Offset
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage

/** 归一化坐标的彩色草图/色块笔迹；UI 与后台渲染共用，不持有 Bitmap。 */
data class SketchStroke(
    val points: List<Offset>,
    val widthFraction: Float,
    val colorArgb: Int,
    val alpha: Float = 1f,
    val eraser: Boolean = false,
)

data class SketchCanvasPreset(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
)

data class SketchExportState(
    val rendering: Boolean = false,
    val uploading: Boolean = false,
    val error: NekoMessage? = null,
    val success: Boolean = false,
) {
    val busy: Boolean
        get() = rendering || uploading
}
