package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoEditorCanvas
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import kotlin.math.min

internal val MaskOverlaySolidColor = Color(0xFFFF3B5C)
internal const val MASK_OVERLAY_ALPHA = 0.45f

/**
 * 全屏蒙版画布层：支持双指缩放平移、离屏均匀半透明遮罩与反选实时反转预览。
 */
@Composable
internal fun MaskFullScreenCanvas(
    image: HistoryImage,
    strokes: List<MaskStroke>,
    currentStroke: MaskStroke?,
    brushSize: Float,
    eraser: Boolean,
    inverted: Boolean,
    imageSize: IntSize?,
    imageLoadFailed: Boolean,
    loadTimedOut: Boolean,
    loadAttempt: Int,
    zoom: Float,
    pan: Offset,
    hasOpenPopover: Boolean,
    onDismissPopover: () -> Unit,
    onViewportTransform: (Float, Offset) -> Unit,
    onGestureActiveChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onImageSize: (IntSize) -> Unit,
    onImageFailed: () -> Unit,
    onStrokeChange: (MaskStroke?) -> Unit,
    onStrokeCommit: (MaskStroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(NekoEditorCanvas),
    ) {
        val density = LocalDensity.current
        val source = imageSize?.takeIf { it.width > 0 && it.height > 0 }
        val fullWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // 1.0x 初始展示自动避让上下浮动栏与系统安全区，放大后可滑满整块屏幕。
        val safeHorizontalInsetPx = with(density) { 12.dp.toPx() * 2f }
        val safeVerticalInsetPx = with(density) { (statusTopDp + navBottomDp + 168.dp).toPx() }
        val fitWidthPx = (fullWidthPx - safeHorizontalInsetPx).coerceAtLeast(fullWidthPx * 0.6f)
        val fitHeightPx = (fullHeightPx - safeVerticalInsetPx).coerceAtLeast(fullHeightPx * 0.45f)

        val scale = if (source != null) {
            min(fitWidthPx / source.width.toFloat(), fitHeightPx / source.height.toFloat())
        } else {
            1f
        }
        val displayWidthPx = if (source != null) {
            (source.width * scale).coerceAtLeast(1f)
        } else {
            fitWidthPx
        }
        val displayHeightPx = if (source != null) {
            (source.height * scale).coerceAtLeast(1f)
        } else {
            fitHeightPx
        }
        val displayWidthDp = with(density) { displayWidthPx.toDp() }
        val displayHeightDp = with(density) { displayHeightPx.toDp() }
        val brushFraction = if (displayWidthDp.value > 0f) {
            brushSize / displayWidthDp.value
        } else {
            0.02f
        }

        val latestDisplayWidthPx by rememberUpdatedState(displayWidthPx)
        val latestDisplayHeightPx by rememberUpdatedState(displayHeightPx)
        val latestFitWidthPx by rememberUpdatedState(fitWidthPx)
        val latestFitHeightPx by rememberUpdatedState(fitHeightPx)
        val latestBrushFraction by rememberUpdatedState(brushFraction)
        val latestEraser by rememberUpdatedState(eraser)
        val latestZoom by rememberUpdatedState(zoom)
        val latestPan by rememberUpdatedState(pan)
        val latestHasOpenPopover by rememberUpdatedState(hasOpenPopover)
        val latestOnDismissPopover by rememberUpdatedState(onDismissPopover)
        val latestOnViewportTransform by rememberUpdatedState(onViewportTransform)
        val latestOnGestureActiveChange by rememberUpdatedState(onGestureActiveChange)
        val latestOnStrokeChange by rememberUpdatedState(onStrokeChange)
        val latestOnStrokeCommit by rememberUpdatedState(onStrokeCommit)

        // 手势监听挂在外层未缩放全屏视口上，避免 graphicsLayer 二次逆变换导致落点偏移。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (source != null) {
                        Modifier.pointerInput(image.url) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (latestHasOpenPopover) {
                                    latestOnDismissPopover()
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.none { it.pressed }) break
                                        event.changes.forEach { it.consume() }
                                    }
                                    return@awaitEachGesture
                                }

                                var currentZoom = latestZoom
                                var currentPan = latestPan
                                fun normalized(position: Offset): Offset =
                                    MaskEditorPolicy.screenToNormalized(
                                        position = position,
                                        viewportWidth = size.width.toFloat().coerceAtLeast(1f),
                                        viewportHeight = size.height.toFloat().coerceAtLeast(1f),
                                        baseWidth = latestDisplayWidthPx,
                                        baseHeight = latestDisplayHeightPx,
                                        zoom = currentZoom,
                                        pan = currentPan,
                                    )

                                val strokeBrush = latestBrushFraction
                                val strokeEraser = latestEraser
                                val points = mutableListOf(normalized(down.position))
                                var drawing = true
                                var transforming = false
                                latestOnGestureActiveChange(true)
                                latestOnStrokeChange(
                                    MaskStroke(
                                        points = points.toList(),
                                        widthFraction = strokeBrush,
                                        eraser = strokeEraser,
                                    ),
                                )
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.size >= 2) {
                                            if (drawing) {
                                                drawing = false
                                                latestOnStrokeChange(null)
                                            }
                                            transforming = true
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            currentZoom = MaskEditorPolicy.clampZoom(currentZoom * zoomChange)
                                            currentPan = MaskEditorPolicy.clampPan(
                                                pan = currentPan + panChange,
                                                viewportWidth = latestFitWidthPx,
                                                viewportHeight = latestFitHeightPx,
                                                baseWidth = latestDisplayWidthPx,
                                                baseHeight = latestDisplayHeightPx,
                                                zoom = currentZoom,
                                            )
                                            latestOnViewportTransform(currentZoom, currentPan)
                                            event.changes.forEach { it.consume() }
                                        } else if (pressed.size == 1 && !transforming) {
                                            points += normalized(pressed.first().position)
                                            latestOnStrokeChange(
                                                MaskStroke(
                                                    points = points.toList(),
                                                    widthFraction = strokeBrush,
                                                    eraser = strokeEraser,
                                                ),
                                            )
                                            pressed.first().consume()
                                        } else if (pressed.isEmpty()) {
                                            break
                                        }
                                    }
                                    if (drawing) {
                                        latestOnStrokeCommit(
                                            MaskStroke(
                                                points = points.toList(),
                                                widthFraction = strokeBrush,
                                                eraser = strokeEraser,
                                            ),
                                        )
                                    }
                                } finally {
                                    latestOnGestureActiveChange(false)
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(displayWidthDp, displayHeightDp)
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    },
            ) {
                key(loadAttempt) {
                    AsyncImage(
                        model = image.url,
                        contentDescription = image.filename,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { success ->
                            val size = IntSize(
                                success.result.image.width,
                                success.result.image.height,
                            )
                            if (size.width > 0 && size.height > 0) {
                                if (size != imageSize) onImageSize(size)
                            } else {
                                onImageFailed()
                            }
                        },
                        onError = { onImageFailed() },
                    )
                }

                if (source != null) {
                    // 离屏实色绘制后整层统一 45% 透明度，避免来回叠涂发深；反选时用 SrcOut 实时反转遮罩。
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = MASK_OVERLAY_ALPHA
                                compositingStrategy = CompositingStrategy.Offscreen
                            },
                    ) {
                        strokes.forEach { drawMaskStroke(it) }
                        currentStroke?.let { drawMaskStroke(it) }
                        if (inverted) {
                            drawRect(
                                color = MaskOverlaySolidColor,
                                blendMode = BlendMode.SrcOut,
                            )
                        }
                    }
                }

                if (source == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                        ) {
                            if (imageLoadFailed || loadTimedOut) {
                                Text(
                                    text = stringResource(
                                        if (loadTimedOut) {
                                            R.string.mask_editor_load_timeout
                                        } else {
                                            R.string.mask_editor_image_failed
                                        },
                                    ),
                                    color = Color.White,
                                )
                                Button(onClick = onRetry) {
                                    Text(stringResource(R.string.mask_editor_retry))
                                }
                            } else {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.mask_editor_loading_image),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMaskStroke(stroke: MaskStroke) {
    val color = if (stroke.eraser) Color.Transparent else MaskOverlaySolidColor
    val blendMode = if (stroke.eraser) BlendMode.Clear else BlendMode.SrcOver
    val width = (stroke.widthFraction * size.width).coerceAtLeast(1f)
    if (stroke.points.size == 1) {
        val point = stroke.points.first()
        drawCircle(
            color = color,
            radius = width / 2f,
            center = Offset(point.x * size.width, point.y * size.height),
            blendMode = blendMode,
        )
    } else {
        val path = Path().apply {
            val first = stroke.points.first()
            moveTo(first.x * size.width, first.y * size.height)
            stroke.points.drop(1).forEach { point ->
                lineTo(point.x * size.width, point.y * size.height)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
            blendMode = blendMode,
        )
    }
}
