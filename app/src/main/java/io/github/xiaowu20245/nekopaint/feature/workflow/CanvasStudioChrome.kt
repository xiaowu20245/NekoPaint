package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.icon.CanvasIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.LocalNekoDynamicColor
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoEditorCanvas
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoElevation
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoIconSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMotion
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import kotlinx.coroutines.delay

/**
 * 全屏画板共享工作室容器与 MD3 浮动工具栏组件。
 *
 * 动效策略：伸缩 + 淡出（仅在收起时淡出）。展开时直接从屏幕边缘平滑伸展滑入，
 * 收起时向边缘收缩并同步淡出，兼顾干脆的响应手感与退避时的柔和视觉。
 */
internal object CanvasStudioMotion {
    private const val CHROME_RESTORE_DEBOUNCE_MS = 260L

    val topEnter: EnterTransition =
        slideInVertically(tween(NekoMotion.StandardMs)) { -it / 2 } +
            scaleIn(tween(NekoMotion.StandardMs), initialScale = 0.92f)

    val topExit: ExitTransition =
        slideOutVertically(tween(NekoMotion.FastMs)) { -it / 2 } +
            scaleOut(tween(NekoMotion.FastMs), targetScale = 0.92f) +
            fadeOut(tween(NekoMotion.FastMs))

    val bottomEnter: EnterTransition =
        slideInVertically(tween(NekoMotion.StandardMs)) { it / 2 } +
            scaleIn(tween(NekoMotion.StandardMs), initialScale = 0.92f)

    val bottomExit: ExitTransition =
        slideOutVertically(tween(NekoMotion.FastMs)) { it / 2 } +
            scaleOut(tween(NekoMotion.FastMs), targetScale = 0.92f) +
            fadeOut(tween(NekoMotion.FastMs))

    val popoverEnter: EnterTransition =
        expandVertically(tween(NekoMotion.StandardMs), expandFrom = Alignment.Bottom) +
            scaleIn(tween(NekoMotion.StandardMs), initialScale = 0.95f)

    val popoverExit: ExitTransition =
        shrinkVertically(tween(NekoMotion.FastMs), shrinkTowards = Alignment.Bottom) +
            scaleOut(tween(NekoMotion.FastMs), targetScale = 0.95f) +
            fadeOut(tween(NekoMotion.FastMs))

    @Composable
    fun rememberChromeVisible(
        gestureActive: Boolean,
        manuallyCollapsed: Boolean,
    ): Boolean {
        var autoHidden by remember { mutableStateOf(false) }
        LaunchedEffect(gestureActive) {
            if (gestureActive) {
                autoHidden = true
            } else if (autoHidden) {
                // 连续短笔画间保持工具栏收起，避免反复弹出闪烁。
                delay(CHROME_RESTORE_DEBOUNCE_MS)
                autoHidden = false
            }
        }
        return !manuallyCollapsed && !autoHidden
    }
}

/**
 * 固定暗色工作室底板的全屏 Edge-to-Edge Dialog，继承用户的动态取色偏好并强制浅色系统栏图标。
 */
@Composable
internal fun CanvasStudioDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dynamicColor = LocalNekoDynamicColor.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow, view) {
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                @Suppress("DEPRECATION")
                dialogWindow.statusBarColor = AndroidColor.TRANSPARENT
                @Suppress("DEPRECATION")
                dialogWindow.navigationBarColor = AndroidColor.TRANSPARENT
                WindowCompat.getInsetsController(dialogWindow, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
            onDispose { }
        }
        NekoPaintTheme(darkTheme = true, dynamicColor = dynamicColor) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = NekoEditorCanvas,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun CanvasFloatingTopBar(
    visible: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    primaryLabel: String,
    primaryEnabled: Boolean,
    uploading: Boolean,
    closeContentDescription: String,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCollapseChrome: () -> Unit,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    extraActionIcon: ImageVector? = null,
    extraActionDescription: String? = null,
    extraActionSelected: Boolean = false,
    onExtraAction: (() -> Unit)? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.topEnter,
        exit = CanvasStudioMotion.topExit,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NekoSpacing.md, vertical = NekoSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧主胶囊：关闭 + 撤销 + 重做
            StudioCapsuleSurface {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, enabled = !uploading) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = closeContentDescription,
                            modifier = Modifier.size(NekoIconSize.md),
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo && !uploading) {
                        Icon(
                            imageVector = CanvasIcons.Undo,
                            contentDescription = stringResource(R.string.sketch_editor_undo),
                            modifier = Modifier.size(NekoIconSize.md),
                        )
                    }
                    IconButton(onClick = onRedo, enabled = canRedo && !uploading) {
                        Icon(
                            imageVector = CanvasIcons.Redo,
                            contentDescription = stringResource(R.string.sketch_editor_redo),
                            modifier = Modifier.size(NekoIconSize.md),
                        )
                    }
                }
            }

            // 右侧动作区：收起工具栏 + 可选设置/换图 + 唯一主操作按钮
            Row(
                horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioCapsuleSurface {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (extraActionIcon != null && onExtraAction != null) {
                            IconButton(
                                onClick = onExtraAction,
                                enabled = !uploading,
                            ) {
                                Icon(
                                    imageVector = extraActionIcon,
                                    contentDescription = extraActionDescription,
                                    tint = if (extraActionSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(NekoIconSize.md),
                                )
                            }
                        }
                        IconButton(
                            onClick = onCollapseChrome,
                            enabled = !uploading,
                        ) {
                            Icon(
                                imageVector = CanvasIcons.CollapseChrome,
                                contentDescription = stringResource(R.string.canvas_studio_collapse_tools),
                                modifier = Modifier.size(NekoIconSize.md),
                            )
                        }
                    }
                }

                Button(
                    onClick = onPrimaryAction,
                    enabled = primaryEnabled && !uploading,
                    shape = NekoShape.pill,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (uploading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = primaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CanvasFloatingBottomDock(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.bottomEnter,
        exit = CanvasStudioMotion.bottomExit,
        modifier = modifier,
    ) {
        StudioCapsuleSurface(
            alpha = 0.94f,
            shadowElevation = NekoElevation.level3,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = NekoSpacing.xs, vertical = NekoSpacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
internal fun CanvasPopoverCard(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.popoverEnter,
        exit = CanvasStudioMotion.popoverExit,
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = NekoElevation.level3,
            border = BorderStroke(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
            modifier = Modifier
                .padding(horizontal = NekoSpacing.md)
                .widthIn(max = 400.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = NekoSpacing.lg, vertical = NekoSpacing.md),
                verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                content = content,
            )
        }
    }
}

@Composable
internal fun CanvasDockToolButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = NekoShape.pill,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(NekoShape.pill)
            .semantics {
                this.selected = selected
                this.contentDescription = label
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 52.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier.size(NekoIconSize.md),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CanvasExpandChromeFab(
    visible: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.bottomEnter,
        exit = CanvasStudioMotion.bottomExit,
        modifier = modifier,
    ) {
        StudioCapsuleSurface(
            alpha = 0.78f,
            shadowElevation = NekoElevation.level2,
        ) {
            IconButton(onClick = onExpand) {
                Icon(
                    imageVector = CanvasIcons.ExpandChrome,
                    contentDescription = stringResource(R.string.canvas_studio_expand_tools),
                    modifier = Modifier.size(NekoIconSize.md),
                )
            }
        }
    }
}

@Composable
internal fun CanvasZoomResetPill(
    visible: Boolean,
    zoom: Float,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.topEnter,
        exit = CanvasStudioMotion.topExit,
        modifier = modifier,
    ) {
        val label = if (zoom > 1.02f) {
            stringResource(R.string.canvas_studio_zoom_reset_fmt, zoom)
        } else {
            stringResource(R.string.canvas_studio_zoom_reset_pan)
        }
        Surface(
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shadowElevation = NekoElevation.level2,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(NekoShape.pill)
                .clickable(role = Role.Button, onClick = onReset),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * 拖动笔刷粗细滑块时，在画布正中央实时渲染等比例笔头圆圈 HUD。
 */
@Composable
internal fun CanvasBrushSizeHud(
    visible: Boolean,
    diameterPx: Float,
    fillColor: Color,
    valueLabel: String,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val density = LocalDensity.current
    val clampedDiameterPx = diameterPx.coerceIn(with(density) { 8.dp.toPx() }, with(density) { 260.dp.toPx() })
    val diameterDp = with(density) { clampedDiameterPx.toDp() }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
    ) {
        Canvas(modifier = Modifier.size(diameterDp)) {
            val radius = (size.minDimension / 2f).coerceAtLeast(2f)
            drawCircle(
                color = fillColor,
                radius = radius,
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = radius,
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = radius,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
        Surface(
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun CanvasStudioHintPill(
    text: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    Surface(
        modifier = modifier.padding(horizontal = NekoSpacing.lg),
        shape = RoundedCornerShape(NekoRadius.md),
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
        },
        contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun StudioCapsuleSurface(
    alpha: Float = 0.92f,
    shadowElevation: androidx.compose.ui.unit.Dp = NekoElevation.level2,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = NekoShape.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = shadowElevation,
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
        content = content,
    )
}
