package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import kotlin.math.min

/**
 * 草图/色块中央画布区：支持底图叠加、独立笔迹层（仅模糊笔迹、局部橡皮露底图）以及双指缩放平移。
 */
@Composable
internal fun SketchCanvasStage(
    canvasPreset: SketchCanvasPreset,
    backgroundArgb: Int,
    activeBaseImageUrl: String?,
    baseLoadFailedBanner: Boolean,
    brushColorArgb: Int,
    brushFraction: Float,
    brushAlpha: Float,
    eraser: Boolean,
    softBlur: Boolean,
    strokes: List<SketchStroke>,
    currentStroke: SketchStroke?,
    onBaseImageLoaded: (IntSize) -> Unit,
    onBaseImageError: () -> Unit,
    onStrokeChange: (SketchStroke?) -> Unit,
    onStrokeCommit: (SketchStroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember(canvasPreset.id, activeBaseImageUrl) { mutableFloatStateOf(1f) }
    var pan by remember(canvasPreset.id, activeBaseImageUrl) { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val ratio = canvasPreset.width.toFloat() / canvasPreset.height.toFloat()
        val displayScale = min(
            maxWidthPx / canvasPreset.width.toFloat().coerceAtLeast(1f),
            maxHeightPx / canvasPreset.height.toFloat().coerceAtLeast(1f),
        )
        val displayWidthPx = (canvasPreset.width * displayScale).coerceAtLeast(1f)
        val displayHeightPx = (canvasPreset.height * displayScale).coerceAtLeast(1f)
        val displayWidthDp = with(density) { displayWidthPx.toDp() }
        val displayHeightDp = with(density) { displayHeightPx.toDp() }

        Box(
            modifier = Modifier
                .size(displayWidthDp, displayHeightDp)
                .clip(RoundedCornerShape(NekoRadius.smPlus))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(NekoRadius.smPlus),
                )
                .clipToBounds()
                .pointerInput(
                    canvasPreset,
                    activeBaseImageUrl,
                    brushColorArgb,
                    brushFraction,
                    brushAlpha,
                    eraser,
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        fun normalized(position: Offset): Offset =
                            MaskEditorPolicy.screenToNormalized(
                                position = position,
                                viewportWidth = width,
                                viewportHeight = height,
                                baseWidth = width,
                                baseHeight = height,
                                zoom = zoom,
                                pan = pan,
                            )

                        val points = mutableListOf(normalized(down.position))
                        var drawing = true
                        var transforming = false
                        val strokeAlpha = if (eraser) 1f else brushAlpha
                        onStrokeChange(
                            SketchStroke(
                                points = points.toList(),
                                widthFraction = brushFraction,
                                colorArgb = brushColorArgb,
                                alpha = strokeAlpha,
                                eraser = eraser,
                            ),
                        )

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                if (drawing) {
                                    drawing = false
                                    onStrokeChange(null)
                                }
                                transforming = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val newZoom = MaskEditorPolicy.clampZoom(zoom * zoomChange)
                                zoom = newZoom
                                pan = MaskEditorPolicy.clampPan(
                                    pan = pan + panChange,
                                    viewportWidth = displayWidthPx,
                                    viewportHeight = displayHeightPx,
                                    baseWidth = displayWidthPx,
                                    baseHeight = displayHeightPx,
                                    zoom = newZoom,
                                )
                                event.changes.forEach { it.consume() }
                            } else if (pressed.size == 1 && !transforming) {
                                val next = normalized(pressed.first().position)
                                val last = points.last()
                                if ((next - last).getDistanceSquared() > 0.00001f) {
                                    points.add(next)
                                    onStrokeChange(
                                        SketchStroke(
                                            points = points.toList(),
                                            widthFraction = brushFraction,
                                            colorArgb = brushColorArgb,
                                            alpha = strokeAlpha,
                                            eraser = eraser,
                                        ),
                                    )
                                }
                                pressed.first().consume()
                            } else if (pressed.isEmpty()) {
                                break
                            }
                        }
                        if (drawing) {
                            onStrokeCommit(
                                SketchStroke(
                                    points = points.toList(),
                                    widthFraction = brushFraction,
                                    colorArgb = brushColorArgb,
                                    alpha = strokeAlpha,
                                    eraser = eraser,
                                ),
                            )
                        }
                    }
                },
        ) {
            // 内层随 zoom/pan 缩放；外层保留原始屏幕坐标系以精确反算指尖落点与裁剪边界。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    },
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

                val blurEffect = if (softBlur && strokes.isNotEmpty()) {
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

        if (zoom > 1.02f || pan != Offset.Zero) {
            Surface(
                shape = NekoShape.pill,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(NekoShape.pill)
                    .clickable(role = Role.Button) {
                        zoom = 1f
                        pan = Offset.Zero
                    },
            ) {
                Text(
                    text = stringResource(R.string.sketch_editor_zoom_reset),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (baseLoadFailedBanner) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(NekoRadius.smPlus),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Text(
                    text = stringResource(R.string.sketch_editor_base_load_failed),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (strokes.isEmpty() && currentStroke == null && activeBaseImageUrl == null && ratio > 0f) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                shape = RoundedCornerShape(NekoRadius.smPlus),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            ) {
                Text(
                    text = stringResource(R.string.sketch_editor_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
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
