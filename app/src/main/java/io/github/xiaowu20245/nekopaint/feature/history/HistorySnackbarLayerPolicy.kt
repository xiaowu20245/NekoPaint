package io.github.xiaowu20245.nekopaint.feature.history

/**
 * 历史页在多个 Android Window 叠层（主页面 / 参数抽屉 / 全屏大图 / 操作菜单）下，
 * 决定由哪一层承载唯一的 SnackbarHost，确保保存/复制等提示始终显示在最上层且不重复渲染。
 */
internal enum class HistorySnackbarLayer {
    SCREEN,
    DETAIL_SHEET,
    LIGHTBOX,
    ACTION_SHEET,
}

internal object HistorySnackbarLayerPolicy {

    fun activeLayer(
        hasActionSheet: Boolean,
        hasLightbox: Boolean,
        hasDetailSheet: Boolean,
    ): HistorySnackbarLayer = when {
        hasActionSheet -> HistorySnackbarLayer.ACTION_SHEET
        hasLightbox -> HistorySnackbarLayer.LIGHTBOX
        hasDetailSheet -> HistorySnackbarLayer.DETAIL_SHEET
        else -> HistorySnackbarLayer.SCREEN
    }

    /**
     * 切换 SnackbarHost 承载窗口时，避免尚未到期的提示在新窗口重新入场并重置计时；
     * 操作菜单点击后会立刻关闭并把提示交给下层展示，因此离开 ACTION_SHEET 时保留。
     */
    fun shouldDismissOnTransition(
        previous: HistorySnackbarLayer,
        current: HistorySnackbarLayer,
    ): Boolean = previous != current && previous != HistorySnackbarLayer.ACTION_SHEET
}
