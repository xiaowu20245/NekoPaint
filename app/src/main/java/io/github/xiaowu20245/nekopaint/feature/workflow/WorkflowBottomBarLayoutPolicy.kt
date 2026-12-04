package io.github.xiaowu20245.nekopaint.feature.workflow

/** 底部提交栏从单行切换为上下两行的字体缩放阈值。 */
internal const val WORKFLOW_BOTTOM_BAR_STACKED_FONT_SCALE = 1.5f

/**
 * 大字号或较窄屏幕下左右并排会把“提交生成”挤成竖排或截断；
 * 达到阈值或预估单行所需宽度超过可用宽度时，改为上下两行。
 */
internal fun useStackedWorkflowBottomBar(fontScale: Float): Boolean =
    fontScale >= WORKFLOW_BOTTOM_BAR_STACKED_FONT_SCALE

internal fun useStackedWorkflowBottomBar(
    fontScale: Float,
    availableWidthDp: Float,
    hasSeedStrategy: Boolean,
    isPresetUpdateLabel: Boolean,
): Boolean {
    if (fontScale >= WORKFLOW_BOTTOM_BAR_STACKED_FONT_SCALE) return true
    val saveWidth = (if (isPresetUpdateLabel) 46f else 28f) * fontScale + 18f
    val seedWidth = if (hasSeedStrategy) 14f + 4f + 46f * fontScale + 16f + 6f else 0f
    val capsuleWidth = 108f + 74f * fontScale
    val requiredWidth = saveWidth + seedWidth + 8f + capsuleWidth
    return availableWidthDp < requiredWidth
}
