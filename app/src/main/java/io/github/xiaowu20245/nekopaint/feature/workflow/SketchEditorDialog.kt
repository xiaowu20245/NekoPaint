package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.theme.LocalNekoDarkTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.data.repository.ImageDimensionReader
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlin.math.roundToInt

/**
 * 手机端内置彩色草图/色块画板，支持跟随工作流/原图比例、载入已有图片涂改、双指缩放与上传。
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

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val darkTheme = LocalNekoDarkTheme.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow, darkTheme, view) {
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                @Suppress("DEPRECATION")
                dialogWindow.statusBarColor = AndroidColor.TRANSPARENT
                @Suppress("DEPRECATION")
                dialogWindow.navigationBarColor = AndroidColor.TRANSPARENT
                WindowCompat.getInsetsController(dialogWindow, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            onDispose { }
        }

        Surface(modifier = Modifier.fillMaxSize()) {
            SketchEditorBody(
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
}

@Composable
private fun SketchEditorBody(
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        // 顶栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, enabled = !uploading) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                )
            }
            Text(
                text = stringResource(R.string.sketch_editor_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onUpload,
                enabled = canUpload,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                if (uploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(
                        if (uploading) {
                            R.string.sketch_editor_uploading
                        } else {
                            R.string.sketch_editor_upload
                        },
                    ),
                )
            }
        }

        uploadError?.let { error ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                shape = RoundedCornerShape(NekoRadius.smPlus),
            ) {
                Text(
                    text = error.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // 画布比例 + 底色/原图切换条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            canvasOptions.forEach { preset ->
                val selected = preset.id == canvasPreset.id
                val presetLabel = if (preset.id == SketchEditorPolicy.BASE_IMAGE_PRESET_ID) {
                    stringResource(R.string.sketch_editor_canvas_original, preset.width, preset.height)
                } else {
                    preset.label
                }
                Surface(
                    shape = NekoShape.pill,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .height(30.dp)
                        .clip(NekoShape.pill)
                        .clickable(role = Role.Button) { onSelectPreset(preset) },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = presetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.sketch_editor_bg_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasInitialBaseImage) {
                val selectedOriginal = activeBaseImageUrl != null
                Surface(
                    shape = NekoShape.pill,
                    color = if (selectedOriginal) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (selectedOriginal) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .height(28.dp)
                        .clip(NekoShape.pill)
                        .clickable(role = Role.Button, onClick = onSelectOriginalBase),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sketch_editor_bg_original),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selectedOriginal) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            SketchEditorPolicy.BACKGROUND_PALETTE_ARGB.forEach { bgArgb ->
                ColorDot(
                    argb = bgArgb,
                    selected = activeBaseImageUrl == null && bgArgb == backgroundArgb,
                    sizeDp = 24,
                    onClick = { onSelectBackground(bgArgb) },
                )
            }
        }

        SketchCanvasStage(
            canvasPreset = canvasPreset,
            backgroundArgb = backgroundArgb,
            activeBaseImageUrl = activeBaseImageUrl,
            baseLoadFailedBanner = baseLoadFailedBanner,
            brushColorArgb = brushColorArgb,
            brushFraction = brushFraction,
            brushAlpha = brushAlpha,
            eraser = eraser,
            softBlur = softBlur,
            strokes = strokes,
            currentStroke = currentStroke,
            onBaseImageLoaded = onBaseImageLoaded,
            onBaseImageError = onBaseImageError,
            onStrokeChange = onStrokeChange,
            onStrokeCommit = onStrokeCommit,
            modifier = Modifier.weight(1f),
        )

        // 底部工具栏：色板 + 工具开关 + 笔刷滑块
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaletteTriggerChip(
                        currentColorArgb = brushColorArgb,
                        onClick = onOpenColorPicker,
                    )
                    customColors.forEach { argb ->
                        ColorDot(
                            argb = argb,
                            selected = !eraser && argb == brushColorArgb,
                            sizeDp = 30,
                            onClick = { onSelectBrushColor(argb) },
                        )
                    }
                    SketchEditorPolicy.BRUSH_PALETTE_ARGB.forEach { argb ->
                        ColorDot(
                            argb = argb,
                            selected = !eraser && argb == brushColorArgb,
                            sizeDp = 30,
                            onClick = { onSelectBrushColor(argb) },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = !eraser,
                        onClick = { onEraserChange(false) },
                        label = { Text(stringResource(R.string.sketch_editor_brush)) },
                    )
                    FilterChip(
                        selected = eraser,
                        onClick = { onEraserChange(true) },
                        label = { Text(stringResource(R.string.sketch_editor_eraser)) },
                    )
                    FilterChip(
                        selected = softBlur,
                        onClick = { onSoftBlurChange(!softBlur) },
                        label = { Text(stringResource(R.string.sketch_editor_soft_blur)) },
                    )
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onUndo, enabled = canUndo) {
                        Text(stringResource(R.string.sketch_editor_undo))
                    }
                    TextButton(onClick = onRedo, enabled = canRedo) {
                        Text(stringResource(R.string.sketch_editor_redo))
                    }
                    TextButton(onClick = onClear, enabled = canUndo || canRedo) {
                        Text(stringResource(R.string.sketch_editor_clear))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sketch_editor_size_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = brushFraction,
                        onValueChange = onBrushFractionChange,
                        valueRange = SketchEditorPolicy.MIN_BRUSH_FRACTION..SketchEditorPolicy.MAX_BRUSH_FRACTION,
                        modifier = Modifier.weight(1f),
                    )
                    val dotSize = (brushFraction * 160f).coerceIn(6f, 28f).dp
                    Box(
                        modifier = Modifier.size(30.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(
                                    if (eraser) {
                                        Color(backgroundArgb)
                                    } else {
                                        Color(brushColorArgb).copy(alpha = brushAlpha.coerceIn(0.15f, 1f))
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sketch_editor_opacity_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = brushAlpha,
                        onValueChange = onBrushAlphaChange,
                        valueRange = 0.15f..1f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(brushAlpha * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(38.dp),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 780)
@Composable
private fun SketchEditorPreview() {
    NekoPaintTheme {
        Surface {
            SketchEditorBody(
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
