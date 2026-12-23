package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.geometry.Offset

data class MaskHistory(
    val strokes: List<MaskStroke>,
    val redo: List<MaskStroke>,
)

/**
 * 蒙版编辑的纯状态策略：撤销/重做栈、缩放边界、平移边界、反选和退出确认。
 */
object MaskEditorPolicy {

    const val MAX_REDO = 20
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    fun pushStroke(strokes: List<MaskStroke>, stroke: MaskStroke): MaskHistory =
        MaskHistory(strokes = strokes + stroke, redo = emptyList())

    fun undo(strokes: List<MaskStroke>, redo: List<MaskStroke>): MaskHistory {
        if (strokes.isEmpty()) return MaskHistory(strokes, redo)
        val removed = strokes.last()
        val nextRedo = (redo + removed).takeLast(MAX_REDO)
        return MaskHistory(strokes = strokes.dropLast(1), redo = nextRedo)
    }

    fun redo(strokes: List<MaskStroke>, redo: List<MaskStroke>): MaskHistory {
        if (redo.isEmpty()) return MaskHistory(strokes, redo)
        return MaskHistory(
            strokes = strokes + redo.last(),
            redo = redo.dropLast(1),
        )
    }

    fun clear(): MaskHistory = MaskHistory(emptyList(), emptyList())

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    /**
     * 以视口中心为基准限制平移；缩放到 1x 时强制回到中心。
     */
    fun clampPan(
        pan: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        baseWidth: Float,
        baseHeight: Float,
        zoom: Float,
    ): Offset {
        val safeZoom = clampZoom(zoom)
        val maxX = ((baseWidth * safeZoom - viewportWidth) / 2f).coerceAtLeast(0f)
        val maxY = ((baseHeight * safeZoom - viewportHeight) / 2f).coerceAtLeast(0f)
        return Offset(
            x = pan.x.coerceIn(-maxX, maxX),
            y = pan.y.coerceIn(-maxY, maxY),
        )
    }

    /**
     * 将未变换外层视口坐标系下的触点反算为底图归一化坐标（`[0, 1] × [0, 1]`）。
     *
     * 底图在视口中心按 `baseWidth × baseHeight` 居中排版，并在内层容器应用以中心为原点的
     * `scale(zoom)` 与 `translation(pan)`；手势监听必须挂在外层未变换容器上，避免 Compose
     * 对已缩放子节点提前做一次逆变换导致二次反算偏移。
     */
    fun screenToNormalized(
        position: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        baseWidth: Float,
        baseHeight: Float,
        zoom: Float,
        pan: Offset,
    ): Offset {
        val safeZoom = clampZoom(zoom)
        val safeBaseWidth = baseWidth.coerceAtLeast(1f)
        val safeBaseHeight = baseHeight.coerceAtLeast(1f)
        val vx = viewportWidth / 2f
        val vy = viewportHeight / 2f
        return Offset(
            x = ((position.x - vx - pan.x) / (safeBaseWidth * safeZoom) + 0.5f).coerceIn(0f, 1f),
            y = ((position.y - vy - pan.y) / (safeBaseHeight * safeZoom) + 0.5f).coerceIn(0f, 1f),
        )
    }

    fun toggleInverted(inverted: Boolean): Boolean = !inverted

    fun requiresExitConfirmation(strokes: List<MaskStroke>, inverted: Boolean): Boolean =
        strokes.isNotEmpty() || inverted
}
