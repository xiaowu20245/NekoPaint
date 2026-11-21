package io.github.xiaowu20245.nekopaint.feature.workflow

/** 底部提交栏从单行切换为上下两行的字体缩放阈值。 */
internal const val WORKFLOW_BOTTOM_BAR_STACKED_FONT_SCALE = 1.5f

/**
 * 大字号下左右并排会把“提交生成”挤成竖排；达到阈值后底部栏改为上下两行。
 */
internal fun useStackedWorkflowBottomBar(fontScale: Float): Boolean =
    fontScale >= WORKFLOW_BOTTOM_BAR_STACKED_FONT_SCALE
