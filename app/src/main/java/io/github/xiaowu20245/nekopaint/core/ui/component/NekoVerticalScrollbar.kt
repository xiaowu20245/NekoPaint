package io.github.xiaowu20245.nekopaint.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlinx.coroutines.delay

internal data class LazyScrollbarMetrics(
    val thumbTopPx: Float,
    val thumbHeightPx: Float,
)

/**
 * 基于 LazyList 当前可见项估算垂直滚动条位置与高度；不可滚动时返回 null。
 */
internal fun computeLazyScrollbarMetrics(
    viewportHeightPx: Float,
    topPaddingPx: Float,
    bottomPaddingPx: Float,
    minThumbHeightPx: Float,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    visibleItemsTotalSizePx: Int,
    visibleItemCount: Int,
    totalItemCount: Int,
    mainAxisItemSpacingPx: Int,
    beforeContentPaddingPx: Int,
    afterContentPaddingPx: Int,
    atBottom: Boolean = false,
): LazyScrollbarMetrics? {
    if (visibleItemCount <= 0) return null
    val avgItemSizePx = (visibleItemsTotalSizePx.toFloat() / visibleItemCount.toFloat())
        .coerceAtLeast(1f)
    return computeScrollbarMetricsFromUnits(
        viewportHeightPx = viewportHeightPx,
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        minThumbHeightPx = minThumbHeightPx,
        avgUnitSizePx = avgItemSizePx,
        totalUnitCount = totalItemCount,
        unitSpacingPx = mainAxisItemSpacingPx,
        beforeContentPaddingPx = beforeContentPaddingPx,
        afterContentPaddingPx = afterContentPaddingPx,
        currentScrolledUnits = firstVisibleItemIndex.toFloat(),
        currentUnitOffsetPx = firstVisibleItemScrollOffset.toFloat(),
        atBottom = atBottom,
    )
}

/**
 * 基于 LazyGrid 当前可见行估算垂直滚动条位置与高度（兼容跨列标题行）；不可滚动时返回 null。
 */
internal fun computeLazyGridScrollbarMetrics(
    viewportHeightPx: Float,
    topPaddingPx: Float,
    bottomPaddingPx: Float,
    minThumbHeightPx: Float,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    visibleRowHeightsPx: List<Int>,
    visibleItemCount: Int,
    totalItemCount: Int,
    mainAxisItemSpacingPx: Int,
    beforeContentPaddingPx: Int,
    afterContentPaddingPx: Int,
    atBottom: Boolean = false,
): LazyScrollbarMetrics? {
    if (totalItemCount <= 0 || visibleItemCount <= 0 || visibleRowHeightsPx.isEmpty()) {
        return null
    }
    val visibleRowCount = visibleRowHeightsPx.size
    val avgRowHeightPx = (visibleRowHeightsPx.sum().toFloat() / visibleRowCount.toFloat())
        .coerceAtLeast(1f)
    val itemsPerRow = (visibleItemCount.toFloat() / visibleRowCount.toFloat()).coerceAtLeast(1f)
    val estimatedTotalRows = ceil(totalItemCount.toFloat() / itemsPerRow)
        .toInt()
        .coerceAtLeast(visibleRowCount)
    val currentScrolledRows = firstVisibleItemIndex.toFloat() / itemsPerRow

    return computeScrollbarMetricsFromUnits(
        viewportHeightPx = viewportHeightPx,
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        minThumbHeightPx = minThumbHeightPx,
        avgUnitSizePx = avgRowHeightPx,
        totalUnitCount = estimatedTotalRows,
        unitSpacingPx = mainAxisItemSpacingPx,
        beforeContentPaddingPx = beforeContentPaddingPx,
        afterContentPaddingPx = afterContentPaddingPx,
        currentScrolledUnits = currentScrolledRows,
        currentUnitOffsetPx = firstVisibleItemScrollOffset.toFloat(),
        atBottom = atBottom,
    )
}

private fun computeScrollbarMetricsFromUnits(
    viewportHeightPx: Float,
    topPaddingPx: Float,
    bottomPaddingPx: Float,
    minThumbHeightPx: Float,
    avgUnitSizePx: Float,
    totalUnitCount: Int,
    unitSpacingPx: Int,
    beforeContentPaddingPx: Int,
    afterContentPaddingPx: Int,
    currentScrolledUnits: Float,
    currentUnitOffsetPx: Float,
    atBottom: Boolean,
): LazyScrollbarMetrics? {
    if (totalUnitCount <= 0 || viewportHeightPx <= 0f) return null
    val trackHeightPx = viewportHeightPx - topPaddingPx - bottomPaddingPx
    if (trackHeightPx <= 0f) return null

    val unitCountMinusOne = (totalUnitCount - 1).coerceAtLeast(0)
    val totalContentHeightPx =
        beforeContentPaddingPx.toFloat() +
            afterContentPaddingPx.toFloat() +
            totalUnitCount * avgUnitSizePx +
            unitCountMinusOne * unitSpacingPx.toFloat()

    val maxScrollPx = (totalContentHeightPx - viewportHeightPx).coerceAtLeast(0f)
    if (maxScrollPx <= 1f) return null

    val minThumb = minThumbHeightPx.coerceAtMost(trackHeightPx)
    val maxThumb = (trackHeightPx * 0.75f).coerceAtLeast(minThumb)
    val thumbHeightPx = (trackHeightPx * (viewportHeightPx / totalContentHeightPx))
        .coerceIn(minThumb, maxThumb)

    val unitStepPx = avgUnitSizePx + unitSpacingPx.toFloat()
    val progress = if (atBottom) {
        1f
    } else {
        val estimatedScrollPx = (currentScrolledUnits * unitStepPx + currentUnitOffsetPx)
            .coerceAtLeast(0f)
        (estimatedScrollPx / maxScrollPx).coerceIn(0f, 1f)
    }

    val thumbTopPx = topPaddingPx + (trackHeightPx - thumbHeightPx) * progress
    return LazyScrollbarMetrics(
        thumbTopPx = thumbTopPx,
        thumbHeightPx = thumbHeightPx,
    )
}

@Composable
private fun rememberScrollbarAlpha(
    canScroll: Boolean,
    isScrollInProgress: Boolean,
): State<Float> {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(canScroll, isScrollInProgress) {
        if (!canScroll) {
            visible = false
        } else if (isScrollInProgress) {
            visible = true
        } else if (visible) {
            delay(IDLE_FADE_DELAY_MS)
            visible = false
        }
    }

    return animateFloatAsState(
        targetValue = if (canScroll && visible) 0.62f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) SHOW_ANIM_MS else FADE_OUT_ANIM_MS,
        ),
        label = "nekoVerticalScrollbarAlpha",
    )
}

private fun DrawScope.drawScrollbarThumb(
    metrics: LazyScrollbarMetrics,
    color: Color,
    alpha: Float,
    width: Dp,
    endPadding: Dp,
) {
    val barWidthPx = width.toPx()
    val endPaddingPx = endPadding.toPx()
    val radius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(size.width - endPaddingPx - barWidthPx, metrics.thumbTopPx),
        size = Size(barWidthPx, metrics.thumbHeightPx),
        cornerRadius = radius,
        alpha = alpha,
    )
}

/**
 * 在可滚动的 [LazyListState] 右侧绘制轻量圆角垂直滚动条。
 * 滚动时快速显现，停止滚动约 900ms 后自动淡出，兼顾位置反馈与画面清爽。
 */
fun Modifier.nekoVerticalScrollbar(
    state: LazyListState,
    topPadding: Dp = 6.dp,
    bottomPadding: Dp = 6.dp,
    endPadding: Dp = 3.dp,
    width: Dp = 4.dp,
    minThumbHeight: Dp = 32.dp,
): Modifier = composed {
    val canScroll by remember(state) {
        derivedStateOf { state.canScrollForward || state.canScrollBackward }
    }
    val alphaState = rememberScrollbarAlpha(canScroll, state.isScrollInProgress)
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant

    drawWithContent {
        drawContent()
        val alpha = alphaState.value
        if (alpha <= 0.01f) return@drawWithContent

        val layoutInfo = state.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val metrics = computeLazyScrollbarMetrics(
            viewportHeightPx = size.height,
            topPaddingPx = topPadding.toPx(),
            bottomPaddingPx = bottomPadding.toPx(),
            minThumbHeightPx = minThumbHeight.toPx(),
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            visibleItemsTotalSizePx = visibleItems.sumOf { it.size },
            visibleItemCount = visibleItems.size,
            totalItemCount = layoutInfo.totalItemsCount,
            mainAxisItemSpacingPx = layoutInfo.mainAxisItemSpacing,
            beforeContentPaddingPx = layoutInfo.beforeContentPadding,
            afterContentPaddingPx = layoutInfo.afterContentPadding,
            atBottom = !state.canScrollForward && state.canScrollBackward,
        ) ?: return@drawWithContent

        drawScrollbarThumb(metrics, thumbColor, alpha, width, endPadding)
    }
}

/**
 * 在可滚动的 [LazyGridState] 右侧绘制轻量圆角垂直滚动条（滚动显现、静止自动淡出）。
 */
fun Modifier.nekoVerticalScrollbar(
    state: LazyGridState,
    topPadding: Dp = 6.dp,
    bottomPadding: Dp = 6.dp,
    endPadding: Dp = 3.dp,
    width: Dp = 4.dp,
    minThumbHeight: Dp = 32.dp,
): Modifier = composed {
    val canScroll by remember(state) {
        derivedStateOf { state.canScrollForward || state.canScrollBackward }
    }
    val alphaState = rememberScrollbarAlpha(canScroll, state.isScrollInProgress)
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant

    drawWithContent {
        drawContent()
        val alpha = alphaState.value
        if (alpha <= 0.01f) return@drawWithContent

        val layoutInfo = state.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return@drawWithContent
        val visibleRowHeights = visibleItems
            .filter { it.row != LazyGridItemInfo.UnknownRow }
            .groupBy { it.row }
            .values
            .map { rowItems -> rowItems.maxOf { it.size.height } }
            .ifEmpty { listOf(visibleItems.maxOf { it.size.height }) }

        val metrics = computeLazyGridScrollbarMetrics(
            viewportHeightPx = size.height,
            topPaddingPx = topPadding.toPx(),
            bottomPaddingPx = bottomPadding.toPx(),
            minThumbHeightPx = minThumbHeight.toPx(),
            firstVisibleItemIndex = state.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
            visibleRowHeightsPx = visibleRowHeights,
            visibleItemCount = visibleItems.size,
            totalItemCount = layoutInfo.totalItemsCount,
            mainAxisItemSpacingPx = layoutInfo.mainAxisItemSpacing,
            beforeContentPaddingPx = layoutInfo.beforeContentPadding,
            afterContentPaddingPx = layoutInfo.afterContentPadding,
            atBottom = !state.canScrollForward && state.canScrollBackward,
        ) ?: return@drawWithContent

        drawScrollbarThumb(metrics, thumbColor, alpha, width, endPadding)
    }
}

private const val IDLE_FADE_DELAY_MS = 900L
private const val SHOW_ANIM_MS = 120
private const val FADE_OUT_ANIM_MS = 350
