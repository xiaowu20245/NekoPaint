package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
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
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing

/**
 * 严格遵循 Material Design 3 `FloatingToolbarTokens` 与 M3 Expressive Motion 规范的全屏画板共享组件：
 * - 顶栏：从屏幕最顶端 `y = 0`（含状态栏）平滑铺下的自然暗角 Scrim + 纯透明无底色图标；
 * - 底栏：`64.dp` 高全圆角胶囊 `CircleShape`、`surfaceContainer`、`8.dp` 水平内边距、`4.dp` 间距 + `56.dp` FAB；
 * - 动效：Spatial Spring 物理位移/微缩放 + Effects 快速无过冲淡入淡出（不使用会裁切圆角的 `expandVertically`）。
 */
internal object CanvasStudioMotion {
    private val chromeSlideInSpec = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    private val chromeSlideOutSpec = tween<IntOffset>(durationMillis = 150)
    private val popoverScaleInSpec = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMedium,
    )
    private val popoverSlideInSpec = spring<IntOffset>(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMedium,
    )
    private val popoverOrigin = TransformOrigin(0.5f, 1f)

    val topEnter: EnterTransition =
        slideInVertically(chromeSlideInSpec) { -it / 3 } +
            fadeIn(tween(140))

    val topExit: ExitTransition =
        slideOutVertically(chromeSlideOutSpec) { -it / 3 } +
            fadeOut(tween(110))

    val bottomEnter: EnterTransition =
        slideInVertically(chromeSlideInSpec) { it / 2 } +
            fadeIn(tween(140))

    val bottomExit: ExitTransition =
        slideOutVertically(chromeSlideOutSpec) { it / 2 } +
            fadeOut(tween(110))

    val popoverEnter: EnterTransition =
        scaleIn(popoverScaleInSpec, initialScale = 0.92f, transformOrigin = popoverOrigin) +
            slideInVertically(popoverSlideInSpec) { it / 5 } +
            fadeIn(tween(140))

    val popoverExit: ExitTransition =
        scaleOut(tween(110), targetScale = 0.94f, transformOrigin = popoverOrigin) +
            slideOutVertically(tween(110)) { it / 6 } +
            fadeOut(tween(100))
}

@Stable
internal class CanvasChromeState {
    var visible by mutableStateOf(true)
        private set
    private var visibleBeforeZoom = true
    private var wasZoomed = false

    fun syncZoom(isZoomed: Boolean) {
        if (isZoomed && !wasZoomed) {
            visibleBeforeZoom = visible
            visible = false
        } else if (!isZoomed && wasZoomed) {
            visible = visibleBeforeZoom
        }
        wasZoomed = isZoomed
    }

    fun toggle() {
        visible = !visible
    }
}

@Composable
internal fun rememberCanvasChromeState(
    key: Any?,
    isZoomed: Boolean,
): CanvasChromeState {
    val state = remember(key) { CanvasChromeState() }
    LaunchedEffect(state, isZoomed) {
        state.syncZoom(isZoomed)
    }
    return state
}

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

/**
 * 极简通透顶栏（MD3 全屏媒体暗角方案）：
 * 渐变从屏幕最顶边 `y = 0`（覆盖状态栏）开始，经多段柔化曲线自然消散，无任何硬切边；
 * 图标本身完全无圆底、无边框，左置关闭/撤销/重做，右置可选辅助操作。
 */
@Composable
internal fun CanvasFloatingTopBar(
    visible: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    uploading: Boolean,
    closeContentDescription: String,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.48f),
                        0.45f to Color.Black.copy(alpha = 0.24f),
                        0.78f to Color.Black.copy(alpha = 0.06f),
                        1.00f to Color.Transparent,
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NekoSpacing.xs, vertical = NekoSpacing.xxs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, enabled = !uploading) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = closeContentDescription,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo && !uploading) {
                        Icon(
                            imageVector = CanvasIcons.Undo,
                            contentDescription = stringResource(R.string.sketch_editor_undo),
                            tint = if (canUndo && !uploading) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
                            },
                        )
                    }
                    IconButton(onClick = onRedo, enabled = canRedo && !uploading) {
                        Icon(
                            imageVector = CanvasIcons.Redo,
                            contentDescription = stringResource(R.string.sketch_editor_redo),
                            tint = if (canRedo && !uploading) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
                            },
                        )
                    }
                }

                if (extraActionIcon != null && onExtraAction != null) {
                    IconButton(onClick = onExtraAction, enabled = !uploading) {
                        Icon(
                            imageVector = extraActionIcon,
                            contentDescription = extraActionDescription,
                            tint = if (extraActionSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 标准 MD3 Horizontal Floating Toolbar + Companion FAB（对齐官方 `FloatingToolbarTokens`）：
 * `64.dp` 高全圆角胶囊（`8.dp` 水平内边距、`4.dp` 间距、`surfaceContainer`）+ 右侧 `56.dp` 主操作 FAB。
 */
@Composable
internal fun CanvasFloatingToolbarWithFab(
    visible: Boolean,
    primaryEnabled: Boolean,
    uploading: Boolean,
    primaryContentDescription: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = CanvasStudioMotion.bottomEnter,
        exit = CanvasStudioMotion.bottomExit,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = NekoSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shadowElevation = NekoElevation.level2,
                modifier = Modifier.height(64.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }

            val fabActive = primaryEnabled && !uploading
            FloatingActionButton(
                onClick = { if (fabActive) onPrimaryAction() },
                shape = RoundedCornerShape(NekoRadius.lg),
                containerColor = if (fabActive || uploading) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (fabActive || uploading) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
                },
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = NekoElevation.level2,
                    pressedElevation = NekoElevation.level3,
                ),
            ) {
                if (uploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.2.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = primaryContentDescription,
                    )
                }
            }
        }
    }
}

/**
 * MD3 Floating Toolbar 专用纯图标切换按钮：圆形 `FilledTonalIconToggleButton`（`48dp` 热区）。
 */
@Composable
internal fun CanvasToolbarToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f),
        ),
        modifier = Modifier.size(48.dp),
    ) {
        Box(
            modifier = Modifier.size(NekoIconSize.lg),
            contentAlignment = Alignment.Center,
        ) {
            icon()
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
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = NekoElevation.level3,
            modifier = Modifier
                .padding(horizontal = NekoSpacing.lg)
                .widthIn(max = 396.dp)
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
            drawCircle(color = fillColor, radius = radius)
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
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
internal fun CanvasErrorPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(horizontal = NekoSpacing.lg),
        shape = NekoShape.pill,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
