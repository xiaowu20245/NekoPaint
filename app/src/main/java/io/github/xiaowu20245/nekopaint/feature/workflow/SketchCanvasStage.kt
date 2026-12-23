package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoEditorCanvas
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import kotlin.math.min

/**
 * 全屏草图/色块画布层：铺满整屏暗色工作室底板，1.0x 自动避让上下浮动栏，
 * 缩放后画布可自由滑满全屏，手势监听挂在外层未变换全屏容器以确保落点零偏移。
 */
@Composable
internal fun SketchCanvasStage(
    canvasPreset: SketchCanvasPreset,
    backgroundArgb: Int,
    activeBaseImageUrl: String?,
    brushColorArgb: Int,
    brushFraction: Float,
    brushAlpha: Float,
    eraser: Boolean,
    softBlur: Boolean,
    strokes: List<SketchStroke>,
    currentStroke: SketchStroke?,
    zoom: Float,
    pan: Offset,
    hasOpenPopover: Boolean,
    onTapCanvas: () -> Unit,
    onViewportTransform: (Float, Offset) -> Unit,
    onGestureActiveChange: (Boolean) -> Unit,
    onDisplayWidthChange: (Float) -> Unit,
    onBaseImageLoaded: (IntSize) -> Unit,
    onBaseImageError: () -> Unit,
    onStrokeChange: (SketchStroke?) -> Unit,
    onStrokeCommit: (SketchStroke) -> Unit,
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
        val fullWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val safeHorizontalInsetPx = with(density) { 4.dp.toPx() * 2f }
        val safeVerticalInsetPx = with(density) { (statusTopDp + navBottomDp + 124.dp).toPx() }
        val fitWidthPx = (fullWidthPx - safeHorizontalInsetPx).coerceAtLeast(fullWidthPx * 0.7f)
        val fitHeightPx = (fullHeightPx - safeVerticalInsetPx).coerceAtLeast(fullHeightPx * 0.55f)

        val displayScale = min(
            fitWidthPx / canvasPreset.width.toFloat().coerceAtLeast(1f),
            fitHeightPx / canvasPreset.height.toFloat().coerceAtLeast(1f),
        )
        val displayWidthPx = (canvasPreset.width * displayScale).coerceAtLeast(1f)
        val displayHeightPx = (canvasPreset.height * displayScale).coerceAtLeast(1f)
        val displayWidthDp = with(density) { displayWidthPx.toDp() }
        val displayHeightDp = with(density) { displayHeightPx.toDp() }

        LaunchedEffect(displayWidthPx) {
            onDisplayWidthChange(displayWidthPx)
        }

        val latestDisplayWidthPx by rememberUpdatedState(displayWidthPx)
        val latestDisplayHeightPx by rememberUpdatedState(displayHeightPx)
        val latestFitWidthPx by rememberUpdatedState(fitWidthPx)
        val latestFitHeightPx by rememberUpdatedState(fitHeightPx)
        val latestBrushColorArgb by rememberUpdatedState(brushColorArgb)
        val latestBrushFraction by rememberUpdatedState(brushFraction)
        val latestBrushAlpha by rememberUpdatedState(brushAlpha)
        val latestEraser by rememberUpdatedState(eraser)
        val latestZoom by rememberUpdatedState(zoom)
        val latestPan by rememberUpdatedState(pan)
        val latestHasOpenPopover by rememberUpdatedState(hasOpenPopover)
        val latestOnTapCanvas by rememberUpdatedState(onTapCanvas)
        val latestOnViewportTransform by rememberUpdatedState(onViewportTransform)
        val latestOnGestureActiveChange by rememberUpdatedState(onGestureActiveChange)
        val latestOnStrokeChange by rememberUpdatedState(onStrokeChange)
        val latestOnStrokeCommit by rememberUpdatedState(onStrokeCommit)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(canvasPreset.id, activeBaseImageUrl) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
                        if (latestHasOpenPopover) {
                            latestOnTapCanvas()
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

                        val strokeColor = latestBrushColorArgb
                        val strokeWidth = latestBrushFraction
                        val strokeEraser = latestEraser
                        val strokeAlpha = if (strokeEraser) 1f else latestBrushAlpha
                        val startScreenPos = down.position
                        val points = mutableListOf(normalized(startScreenPos))
                        var strokeStarted = false
                        var transforming = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size >= 2) {
                                    if (strokeStarted) {
                                        strokeStarted = false
                                        latestOnStrokeChange(null)
                                    }
                                    if (!transforming) {
                                        transforming = true
                                        latestOnGestureActiveChange(true)
                                    }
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
                                    val change = pressed.first()
                                    if (!strokeStarted && (change.position - startScreenPos).getDistanceSquared() >= touchSlopSq) {
                                        strokeStarted = true
                                        latestOnGestureActiveChange(true)
                                    }
                                    if (strokeStarted) {
                                        val next = normalized(change.position)
                                        val last = points.last()
                                        if ((next - last).getDistanceSquared() > 0.00001f) {
                                            points.add(next)
                                            latestOnStrokeChange(
                                                SketchStroke(
                                                    points = points.toList(),
                                                    widthFraction = strokeWidth,
                                                    colorArgb = strokeColor,
                                                    alpha = strokeAlpha,
                                                    eraser = strokeEraser,
                                                ),
                                            )
                                        }
                                        change.consume()
                                    }
                                } else if (pressed.isEmpty()) {
                                    break
                                }
                            }
                            if (strokeStarted) {
                                latestOnStrokeCommit(
                                    SketchStroke(
                                        points = points.toList(),
                                        widthFraction = strokeWidth,
                                        colorArgb = strokeColor,
                                        alpha = strokeAlpha,
                                        eraser = strokeEraser,
                                    ),
                                )
                            } else if (!transforming) {
                                // 轻点切换工具栏显隐（与历史大图灯箱一致），滑动即起笔绘制。
                                latestOnTapCanvas()
                            }
                        } finally {
                            latestOnGestureActiveChange(false)
                        }
                    }
                },
        ) {
            val paperShape = RoundedCornerShape(NekoRadius.xs)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(displayWidthDp, displayHeightDp)
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
                    .clip(paperShape)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        shape = paperShape,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(backgroundArgb)),
                )

                if (activeBaseImageUrl != null) {
                    AsyncImage(
                        model = activeBaseImageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { success ->
                            val imgSize = IntSize(
                                width = success.result.image.width,
                                height = success.result.image.height,
                            )
                            if (imgSize.width > 0 && imgSize.height > 0) {
                                onBaseImageLoaded(imgSize)
                            }
                        },
                        onError = { onBaseImageError() },
                    )
                }

                val blurEffect = if (softBlur && (strokes.isNotEmpty() || currentStroke != null)) {
                    remember(softBlur) {
                        BlurEffect(10f, 10f, TileMode.Clamp)
                    }
                } else {
                    null
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            renderEffect = blurEffect
                        },
                ) {
                    val allStrokes = if (currentStroke != null) strokes + currentStroke else strokes
                    allStrokes.forEach { stroke -> drawSketchStroke(stroke) }
                }
            }
        }
    }
}

private fun DrawScope.drawSketchStroke(stroke: SketchStroke) {
    val color = if (stroke.eraser) {
        Color.Transparent
    } else {
        Color(stroke.colorArgb).copy(alpha = stroke.alpha.coerceIn(0.05f, 1f))
    }
    val blendMode = if (stroke.eraser) BlendMode.Clear else BlendMode.SrcOver
    val strokePx = (stroke.widthFraction * size.width).coerceAtLeast(2f)
    if (stroke.points.size == 1) {
        val pt = stroke.points.first()
        drawCircle(
            color = color,
            radius = strokePx / 2f,
            center = Offset(pt.x * size.width, pt.y * size.height),
            blendMode = blendMode,
        )
    } else if (stroke.points.size > 1) {
        val path = Path().apply {
            val first = stroke.points.first()
            moveTo(first.x * size.width, first.y * size.height)
            stroke.points.drop(1).forEach { pt ->
                lineTo(pt.x * size.width, pt.y * size.height)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
            blendMode = blendMode,
        )
    }
}
