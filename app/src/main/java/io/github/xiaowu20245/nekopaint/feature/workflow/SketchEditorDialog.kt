package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.core.net.toUri
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.icon.CanvasIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoEditorCanvas
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.data.repository.ImageDimensionReader
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlin.math.roundToInt

/**
 * 全屏沉浸式彩色草图/色块画板，支持跟随工作流/原图比例、载入已有图片涂改、
 * 双指缩放平移、按需浮动调节面板与作画自动收缩退避。
 */
@Composable
internal fun SketchEditorDialog(
    uploading: Boolean,
    uploadError: NekoMessage?,
    initialWorkflowWidth: Int? = null,
    initialWorkflowHeight: Int? = null,
    initialBaseImageUrl: String? = null,
    dimensionReader: ImageDimensionReader? = null,
    onDismiss: () -> Unit,
    onUpload: (
        strokes: List<SketchStroke>,
        width: Int,
        height: Int,
        backgroundArgb: Int,
        softBlur: Boolean,
        baseImageUrl: String?,
    ) -> Unit,
) {
    var baseImageSize by remember(initialBaseImageUrl) { mutableStateOf<IntSize?>(null) }
    var activeBaseImageUrl by remember(initialBaseImageUrl) { mutableStateOf(initialBaseImageUrl) }
    var baseLoadFailedBanner by remember(initialBaseImageUrl) { mutableStateOf(false) }

    LaunchedEffect(initialBaseImageUrl, dimensionReader) {
        if (!initialBaseImageUrl.isNullOrBlank() && dimensionReader != null) {
            dimensionReader.read(initialBaseImageUrl.toUri()).getOrNull()?.let { dims ->
                if (dims.width > 0 && dims.height > 0) {
                    baseImageSize = IntSize(dims.width, dims.height)
                }
            }
        }
    }

    val (canvasOptions, defaultPreset) = remember(
        initialWorkflowWidth,
        initialWorkflowHeight,
        activeBaseImageUrl,
        baseImageSize,
    ) {
        val useBaseSize = if (activeBaseImageUrl != null) baseImageSize else null
        SketchEditorPolicy.resolveCanvasOptions(
            workflowWidth = initialWorkflowWidth,
            workflowHeight = initialWorkflowHeight,
            baseImageWidth = useBaseSize?.width,
            baseImageHeight = useBaseSize?.height,
        )
    }

    var canvasPreset by remember(initialWorkflowWidth, initialWorkflowHeight, initialBaseImageUrl) {
        mutableStateOf(defaultPreset)
    }
    var userPickedPreset by remember(initialWorkflowWidth, initialWorkflowHeight, initialBaseImageUrl) {
        mutableStateOf(false)
    }
    LaunchedEffect(defaultPreset) {
        if (!userPickedPreset) {
            canvasPreset = defaultPreset
        }
    }

    var backgroundArgb by remember { mutableIntStateOf(SketchEditorPolicy.BACKGROUND_PALETTE_ARGB.first()) }
    var brushColorArgb by remember { mutableIntStateOf(SketchEditorPolicy.BRUSH_PALETTE_ARGB.first()) }
    var brushFraction by remember { mutableFloatStateOf(0.06f) }
    var brushAlpha by remember { mutableFloatStateOf(1f) }
    var eraser by remember { mutableStateOf(false) }
    var softBlur by remember { mutableStateOf(false) }
    var currentStroke by remember { mutableStateOf<SketchStroke?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    val customColors = remember { mutableStateListOf<Int>() }
    val strokes = remember { mutableStateListOf<SketchStroke>() }
    val redoStrokes = remember { mutableStateListOf<SketchStroke>() }

    val hasContent = strokes.isNotEmpty() ||
        (initialBaseImageUrl == null && backgroundArgb != SketchEditorPolicy.BACKGROUND_PALETTE_ARGB.first()) ||
        (initialBaseImageUrl != null && activeBaseImageUrl != initialBaseImageUrl)
    val requestClose: () -> Unit = {
        if (strokes.isNotEmpty()) showDiscardConfirm = true else onDismiss()
    }

    CanvasStudioDialog(onDismissRequest = requestClose) {
        if (showColorPicker) {
            SketchColorPickerDialog(
                initialColorArgb = brushColorArgb,
                onConfirm = { picked ->
                    brushColorArgb = picked
                    eraser = false
                    if (picked !in SketchEditorPolicy.BRUSH_PALETTE_ARGB) {
                        customColors.remove(picked)
                        customColors.add(0, picked)
                        while (customColors.size > 4) {
                            customColors.removeAt(customColors.lastIndex)
                        }
                    }
                    showColorPicker = false
                },
                onDismiss = { showColorPicker = false },
            )
        }

        if (showDiscardConfirm) {
            NekoConfirmDialog(
                title = stringResource(R.string.sketch_editor_discard_title),
                message = stringResource(R.string.sketch_editor_discard_message),
                confirmLabel = stringResource(R.string.sketch_editor_discard_confirm),
                onConfirm = {
                    showDiscardConfirm = false
                    onDismiss()
                },
                onDismiss = { showDiscardConfirm = false },
            )
        }

        SketchEditorStudioBody(
            canvasOptions = canvasOptions,
            canvasPreset = canvasPreset,
            backgroundArgb = backgroundArgb,
            hasInitialBaseImage = initialBaseImageUrl != null,
            activeBaseImageUrl = activeBaseImageUrl,
            baseLoadFailedBanner = baseLoadFailedBanner,
            brushColorArgb = brushColorArgb,
            brushFraction = brushFraction,
            brushAlpha = brushAlpha,
            customColors = customColors,
            eraser = eraser,
            softBlur = softBlur,
            strokes = strokes,
            currentStroke = currentStroke,
            canUndo = strokes.isNotEmpty(),
            canRedo = redoStrokes.isNotEmpty(),
            canUpload = hasContent && !uploading,
            uploading = uploading,
            uploadError = uploadError,
            onSelectPreset = {
                userPickedPreset = true
                canvasPreset = it
            },
            onSelectOriginalBase = {
                baseLoadFailedBanner = false
                activeBaseImageUrl = initialBaseImageUrl
            },
            onSelectBackground = {
                activeBaseImageUrl = null
                backgroundArgb = it
            },
            onBaseImageLoaded = { imgSize ->
                if (baseImageSize == null) {
                    baseImageSize = imgSize
                }
            },
            onBaseImageError = {
                activeBaseImageUrl = null
                baseLoadFailedBanner = true
            },
            onSelectBrushColor = {
                brushColorArgb = it
                eraser = false
            },
            onOpenColorPicker = { showColorPicker = true },
            onBrushFractionChange = { brushFraction = it },
            onBrushAlphaChange = { brushAlpha = it },
            onEraserChange = { eraser = it },
            onSoftBlurChange = { softBlur = it },
            onStrokeChange = { currentStroke = it },
            onStrokeCommit = { stroke ->
                strokes.add(stroke)
                redoStrokes.clear()
                currentStroke = null
            },
            onUndo = {
                SketchEditorPolicy.undo(strokes, redoStrokes)
                currentStroke = null
            },
            onRedo = {
                SketchEditorPolicy.redo(strokes, redoStrokes)
                currentStroke = null
            },
            onClear = {
                SketchEditorPolicy.clear(strokes, redoStrokes)
                currentStroke = null
            },
            onClose = requestClose,
            onUpload = {
                onUpload(
                    strokes.toList(),
                    canvasPreset.width,
                    canvasPreset.height,
                    backgroundArgb,
                    softBlur,
                    activeBaseImageUrl,
                )
            },
        )
    }
}

@Composable
private fun SketchEditorStudioBody(
    canvasOptions: List<SketchCanvasPreset>,
    canvasPreset: SketchCanvasPreset,
    backgroundArgb: Int,
    hasInitialBaseImage: Boolean,
    activeBaseImageUrl: String?,
    baseLoadFailedBanner: Boolean,
    brushColorArgb: Int,
    brushFraction: Float,
    brushAlpha: Float,
    customColors: List<Int>,
    eraser: Boolean,
    softBlur: Boolean,
    strokes: List<SketchStroke>,
    currentStroke: SketchStroke?,
    canUndo: Boolean,
    canRedo: Boolean,
    canUpload: Boolean,
    uploading: Boolean,
    uploadError: NekoMessage?,
    onSelectPreset: (SketchCanvasPreset) -> Unit,
    onSelectOriginalBase: () -> Unit,
    onSelectBackground: (Int) -> Unit,
    onBaseImageLoaded: (IntSize) -> Unit,
    onBaseImageError: () -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onOpenColorPicker: () -> Unit,
    onBrushFractionChange: (Float) -> Unit,
    onBrushAlphaChange: (Float) -> Unit,
    onEraserChange: (Boolean) -> Unit,
    onSoftBlurChange: (Boolean) -> Unit,
    onStrokeChange: (SketchStroke?) -> Unit,
    onStrokeCommit: (SketchStroke) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onUpload: () -> Unit,
) {
    var zoom by remember(canvasPreset.id, activeBaseImageUrl) { mutableFloatStateOf(1f) }
    var pan by remember(canvasPreset.id, activeBaseImageUrl) { mutableStateOf(Offset.Zero) }
    var displayWidthPx by remember { mutableFloatStateOf(1f) }
    var activePopover by remember { mutableStateOf<SketchStudioPopover?>(null) }
    var adjustingBrushSize by remember { mutableStateOf(false) }

    val isZoomed = zoom > 1.02f
    val chromeState = rememberCanvasChromeState(
        key = canvasPreset.id to activeBaseImageUrl,
        isZoomed = isZoomed,
    )
    val chromeVisible = chromeState.visible

    LaunchedEffect(chromeVisible) {
        if (!chromeVisible) {
            activePopover = null
            adjustingBrushSize = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NekoEditorCanvas),
    ) {
        // Layer 0：100% 全屏 Edge-to-Edge 画布
        SketchCanvasStage(
            canvasPreset = canvasPreset,
            backgroundArgb = backgroundArgb,
            activeBaseImageUrl = activeBaseImageUrl,
            brushColorArgb = brushColorArgb,
            brushFraction = brushFraction,
            brushAlpha = brushAlpha,
            eraser = eraser,
            softBlur = softBlur,
            strokes = strokes,
            currentStroke = currentStroke,
            zoom = zoom,
            pan = pan,
            hasOpenPopover = activePopover != null,
            onTapCanvas = {
                if (activePopover != null) {
                    activePopover = null
                    adjustingBrushSize = false
                } else {
                    chromeState.toggle()
                }
            },
            onViewportTransform = { newZoom, newPan ->
                zoom = newZoom
                pan = newPan
            },
            onGestureActiveChange = { active ->
                if (active) {
                    activePopover = null
                    adjustingBrushSize = false
                }
            },
            onDisplayWidthChange = { displayWidthPx = it },
            onBaseImageLoaded = onBaseImageLoaded,
            onBaseImageError = onBaseImageError,
            onStrokeChange = onStrokeChange,
            onStrokeCommit = onStrokeCommit,
            modifier = Modifier.fillMaxSize(),
        )

        // 中心等比例笔头预览 HUD
        CanvasBrushSizeHud(
            visible = adjustingBrushSize,
            diameterPx = brushFraction * displayWidthPx * zoom,
            fillColor = if (eraser) {
                Color.White.copy(alpha = 0.22f)
            } else {
                Color(brushColorArgb).copy(alpha = brushAlpha.coerceIn(0.15f, 1f))
            },
            valueLabel = "${(brushFraction * 100f).roundToInt()}%",
            modifier = Modifier.align(Alignment.Center),
        )

        // Layer 1（顶部）：从屏幕最顶边起算的无边界暗角顶栏 + 错误提示（仅出错时显示）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CanvasFloatingTopBar(
                visible = chromeVisible,
                canUndo = canUndo,
                canRedo = canRedo,
                uploading = uploading,
                closeContentDescription = stringResource(R.string.action_cancel),
                onClose = onClose,
                onUndo = onUndo,
                onRedo = onRedo,
                extraActionIcon = CanvasIcons.CanvasFrame,
                extraActionDescription = stringResource(R.string.canvas_studio_canvas_settings),
                extraActionSelected = activePopover == SketchStudioPopover.CANVAS,
                onExtraAction = {
                    activePopover = if (activePopover == SketchStudioPopover.CANVAS) {
                        null
                    } else {
                        SketchStudioPopover.CANVAS
                    }
                },
            )

            if (uploadError != null) {
                CanvasErrorPill(
                    text = uploadError.asString(),
                    modifier = Modifier.padding(top = NekoSpacing.xs),
                )
            } else if (baseLoadFailedBanner) {
                CanvasErrorPill(
                    text = stringResource(R.string.sketch_editor_base_load_failed),
                    modifier = Modifier.padding(top = NekoSpacing.xs),
                )
            }
        }

        // Layer 1（底部）：按需调节卡片 + 标准 MD3 Floating Toolbar & Companion FAB
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = NekoSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
        ) {
            SketchStudioPopoverCard(
                visible = chromeVisible,
                activePopover = activePopover,
                canvasOptions = canvasOptions,
                canvasPreset = canvasPreset,
                backgroundArgb = backgroundArgb,
                hasInitialBaseImage = hasInitialBaseImage,
                activeBaseImageUrl = activeBaseImageUrl,
                brushColorArgb = brushColorArgb,
                brushFraction = brushFraction,
                brushAlpha = brushAlpha,
                customColors = customColors,
                eraser = eraser,
                softBlur = softBlur,
                uploading = uploading,
                onSelectPreset = onSelectPreset,
                onSelectOriginalBase = onSelectOriginalBase,
                onSelectBackground = onSelectBackground,
                onSelectBrushColor = onSelectBrushColor,
                onOpenColorPicker = onOpenColorPicker,
                onBrushFractionChange = {
                    adjustingBrushSize = true
                    onBrushFractionChange(it)
                },
                onBrushSizeDragEnd = { adjustingBrushSize = false },
                onBrushAlphaChange = onBrushAlphaChange,
                onSoftBlurChange = onSoftBlurChange,
            )

            SketchStudioBottomDock(
                visible = chromeVisible,
                brushColorArgb = brushColorArgb,
                eraser = eraser,
                canClear = canUndo || canRedo,
                canUpload = canUpload,
                uploading = uploading,
                activePopover = activePopover,
                onSelectBrush = {
                    if (!eraser) {
                        activePopover = if (activePopover == SketchStudioPopover.BRUSH) {
                            null
                        } else {
                            SketchStudioPopover.BRUSH
                        }
                    } else {
                        onEraserChange(false)
                    }
                },
                onSelectEraser = {
                    if (eraser) {
                        activePopover = if (activePopover == SketchStudioPopover.BRUSH) {
                            null
                        } else {
                            SketchStudioPopover.BRUSH
                        }
                    } else {
                        onEraserChange(true)
                    }
                },
                onToggleColorPopover = {
                    activePopover = if (activePopover == SketchStudioPopover.COLOR) {
                        null
                    } else {
                        SketchStudioPopover.COLOR
                    }
                },
                onToggleBrushPopover = {
                    activePopover = if (activePopover == SketchStudioPopover.BRUSH) {
                        null
                    } else {
                        SketchStudioPopover.BRUSH
                    }
                },
                onClear = {
                    activePopover = null
                    onClear()
                },
                onUpload = onUpload,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820)
@Composable
private fun SketchEditorPreview() {
    NekoPaintTheme(darkTheme = true) {
        Surface(color = NekoEditorCanvas) {
            SketchEditorStudioBody(
                canvasOptions = SketchEditorPolicy.CANVAS_PRESETS,
                canvasPreset = SketchEditorPolicy.DEFAULT_PRESET,
                backgroundArgb = SketchEditorPolicy.BACKGROUND_PALETTE_ARGB.first(),
                hasInitialBaseImage = false,
                activeBaseImageUrl = null,
                baseLoadFailedBanner = false,
                brushColorArgb = SketchEditorPolicy.BRUSH_PALETTE_ARGB[3],
                brushFraction = 0.08f,
                brushAlpha = 1f,
                customColors = listOf(0xFF9C27B0.toInt()),
                eraser = false,
                softBlur = true,
                strokes = emptyList(),
                currentStroke = null,
                canUndo = false,
                canRedo = false,
                canUpload = false,
                uploading = false,
                uploadError = null,
                onSelectPreset = {},
                onSelectOriginalBase = {},
                onSelectBackground = {},
                onBaseImageLoaded = {},
                onBaseImageError = {},
                onSelectBrushColor = {},
                onOpenColorPicker = {},
                onBrushFractionChange = {},
                onBrushAlphaChange = {},
                onEraserChange = {},
                onSoftBlurChange = {},
                onStrokeChange = {},
                onStrokeCommit = {},
                onUndo = {},
                onRedo = {},
                onClear = {},
                onClose = {},
                onUpload = {},
            )
        }
    }
}
