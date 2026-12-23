package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoEditorCanvas
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.data.repository.ImageDimensionReader
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 全屏沉浸式单图蒙版编辑器。
 *
 * 不修改原图，只记录归一化笔迹；画布铺满整屏，工具栏悬浮于上下安全区，
 * 作画或双指缩放时平滑收缩并淡出，抬手后自动伸展回位。
 */
@Composable
fun MaskEditorDialog(
    images: List<HistoryImage>,
    uploading: Boolean,
    uploadError: NekoMessage?,
    initialImage: HistoryImage? = null,
    dimensionReader: ImageDimensionReader? = null,
    onDismiss: () -> Unit,
    onUpload: (List<MaskStroke>, IntSize, Boolean, Float) -> Unit,
) {
    var selectedImage by remember(initialImage?.url) {
        mutableStateOf(initialImage?.takeIf { !it.url.isNullOrBlank() })
    }
    var sourceSize by remember { mutableStateOf<IntSize?>(null) }
    var decodedSize by remember { mutableStateOf<IntSize?>(null) }
    var imageLoadFailed by remember { mutableStateOf(false) }
    var loadTimedOut by remember { mutableStateOf(false) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var brushSize by remember { mutableFloatStateOf(28f) }
    var eraser by remember { mutableStateOf(false) }
    var featherPreset by remember { mutableStateOf(MaskExportPolicy.DEFAULT_FEATHER) }
    var inverted by remember { mutableStateOf(false) }
    var currentStroke by remember { mutableStateOf<MaskStroke?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<MaskStroke>() }
    val redoStrokes = remember { mutableStateListOf<MaskStroke>() }
    val candidates = remember(images) { images.filter { !it.url.isNullOrBlank() } }
    val hasChanges = MaskEditorPolicy.requiresExitConfirmation(strokes, inverted)
    val requestClose: () -> Unit = {
        if (hasChanges) showDiscardConfirm = true else onDismiss()
    }

    LaunchedEffect(selectedImage?.url, loadAttempt) {
        sourceSize = null
        decodedSize = null
        imageLoadFailed = false
        loadTimedOut = false
        currentStroke = null
        strokes.clear()
        redoStrokes.clear()
        inverted = false
        val url = selectedImage?.url
        if (url != null && dimensionReader != null) {
            dimensionReader.read(url.toUri()).getOrNull()?.let { dimensions ->
                // 头解析得到的是源图尺寸，不能被 Coil 的解码/显示尺寸覆盖。
                sourceSize = IntSize(dimensions.width, dimensions.height)
            }
        }
        if (selectedImage != null) {
            delay(20_000)
            if (decodedSize == null) {
                loadTimedOut = true
            }
        }
    }

    CanvasStudioDialog(onDismissRequest = requestClose) {
        if (showDiscardConfirm) {
            NekoConfirmDialog(
                title = stringResource(R.string.mask_editor_discard_title),
                message = stringResource(R.string.mask_editor_discard_message),
                confirmLabel = stringResource(R.string.mask_editor_discard_confirm),
                onConfirm = {
                    showDiscardConfirm = false
                    onDismiss()
                },
                onDismiss = { showDiscardConfirm = false },
            )
        }

        if (selectedImage == null) {
            ImageSourcePicker(
                images = candidates,
                onSelect = { selectedImage = it },
                onClose = requestClose,
            )
        } else {
            MaskEditorStudioBody(
                image = selectedImage!!,
                strokes = strokes,
                currentStroke = currentStroke,
                brushSize = brushSize,
                eraser = eraser,
                featherPreset = featherPreset,
                inverted = inverted,
                imageSize = decodedSize ?: sourceSize,
                imageLoadFailed = imageLoadFailed,
                loadTimedOut = loadTimedOut,
                loadAttempt = loadAttempt,
                canUndo = strokes.isNotEmpty(),
                canRedo = redoStrokes.isNotEmpty(),
                uploading = uploading,
                canUpload = (strokes.isNotEmpty() || inverted) && sourceSize != null,
                uploadError = uploadError,
                onBrushSizeChange = { brushSize = it },
                onEraserChange = { eraser = it },
                onFeatherPresetChange = { featherPreset = it },
                onToggleInverted = { inverted = MaskEditorPolicy.toggleInverted(inverted) },
                onRetry = {
                    imageLoadFailed = false
                    loadTimedOut = false
                    loadAttempt += 1
                },
                onImageSize = { decoded ->
                    decodedSize = decoded
                    if (sourceSize == null) sourceSize = decoded
                },
                onImageFailed = { imageLoadFailed = true },
                onStrokeChange = { currentStroke = it },
                onStrokeCommit = { stroke ->
                    strokes.add(stroke)
                    redoStrokes.clear()
                    currentStroke = null
                },
                onUndo = {
                    val history = MaskEditorPolicy.undo(strokes.toList(), redoStrokes.toList())
                    strokes.clear()
                    strokes.addAll(history.strokes)
                    redoStrokes.clear()
                    redoStrokes.addAll(history.redo)
                    currentStroke = null
                },
                onRedo = {
                    val history = MaskEditorPolicy.redo(strokes.toList(), redoStrokes.toList())
                    strokes.clear()
                    strokes.addAll(history.strokes)
                    redoStrokes.clear()
                    redoStrokes.addAll(history.redo)
                    currentStroke = null
                },
                onClear = {
                    val cleared = MaskEditorPolicy.clear()
                    strokes.clear()
                    strokes.addAll(cleared.strokes)
                    redoStrokes.clear()
                    inverted = false
                    currentStroke = null
                },
                onChangeImage = { selectedImage = null },
                onClose = requestClose,
                onUpload = {
                    val size = sourceSize ?: return@MaskEditorStudioBody
                    onUpload(strokes.toList(), size, inverted, featherPreset.ratio)
                },
            )
        }
    }
}

@Composable
private fun MaskEditorStudioBody(
    image: HistoryImage,
    strokes: List<MaskStroke>,
    currentStroke: MaskStroke?,
    brushSize: Float,
    eraser: Boolean,
    featherPreset: MaskFeatherPreset,
    inverted: Boolean,
    imageSize: IntSize?,
    imageLoadFailed: Boolean,
    loadTimedOut: Boolean,
    loadAttempt: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    uploading: Boolean,
    canUpload: Boolean,
    uploadError: NekoMessage?,
    onBrushSizeChange: (Float) -> Unit,
    onEraserChange: (Boolean) -> Unit,
    onFeatherPresetChange: (MaskFeatherPreset) -> Unit,
    onToggleInverted: () -> Unit,
    onRetry: () -> Unit,
    onImageSize: (IntSize) -> Unit,
    onImageFailed: () -> Unit,
    onStrokeChange: (MaskStroke?) -> Unit,
    onStrokeCommit: (MaskStroke) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onChangeImage: () -> Unit,
    onClose: () -> Unit,
    onUpload: () -> Unit,
) {
    var zoom by remember(image.url) { mutableFloatStateOf(1f) }
    var pan by remember(image.url) { mutableStateOf(Offset.Zero) }
    var gestureActive by remember(image.url) { mutableStateOf(false) }
    var manuallyCollapsed by remember(image.url) { mutableStateOf(false) }
    var activePopover by remember(image.url) { mutableStateOf<MaskStudioPopover?>(null) }
    var adjustingBrushSize by remember(image.url) { mutableStateOf(false) }

    val chromeVisible = CanvasStudioMotion.rememberChromeVisible(
        gestureActive = gestureActive,
        manuallyCollapsed = manuallyCollapsed,
    )
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NekoEditorCanvas),
    ) {
        // Layer 0：100% 全屏 Edge-to-Edge 画布
        MaskFullScreenCanvas(
            image = image,
            strokes = strokes,
            currentStroke = currentStroke,
            brushSize = brushSize,
            eraser = eraser,
            inverted = inverted,
            imageSize = imageSize,
            imageLoadFailed = imageLoadFailed,
            loadTimedOut = loadTimedOut,
            loadAttempt = loadAttempt,
            zoom = zoom,
            pan = pan,
            hasOpenPopover = activePopover != null,
            onDismissPopover = {
                activePopover = null
                adjustingBrushSize = false
            },
            onViewportTransform = { newZoom, newPan ->
                zoom = newZoom
                pan = newPan
            },
            onGestureActiveChange = { active ->
                gestureActive = active
                if (active) {
                    activePopover = null
                    adjustingBrushSize = false
                }
            },
            onRetry = onRetry,
            onImageSize = onImageSize,
            onImageFailed = onImageFailed,
            onStrokeChange = onStrokeChange,
            onStrokeCommit = onStrokeCommit,
            modifier = Modifier.fillMaxSize(),
        )

        // 中心笔头大小 HUD（拖动粗细滑块时实时显示）
        val hudDiameterPx = with(density) { brushSize.dp.toPx() * zoom }
        CanvasBrushSizeHud(
            visible = adjustingBrushSize,
            diameterPx = hudDiameterPx,
            fillColor = if (eraser) {
                Color.White.copy(alpha = 0.22f)
            } else {
                MaskOverlaySolidColor.copy(alpha = MASK_OVERLAY_ALPHA)
            },
            valueLabel = "${brushSize.roundToInt()} dp",
            modifier = Modifier.align(Alignment.Center),
        )

        // Layer 1（顶部）：浮动顶栏 + 缩放重置胶囊 + 上传错误横幅
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
        ) {
            CanvasFloatingTopBar(
                visible = chromeVisible,
                canUndo = canUndo,
                canRedo = canRedo,
                primaryLabel = stringResource(
                    if (uploading) R.string.mask_editor_uploading else R.string.mask_editor_upload,
                ),
                primaryEnabled = canUpload,
                uploading = uploading,
                closeContentDescription = stringResource(R.string.mask_editor_close),
                onClose = onClose,
                onUndo = onUndo,
                onRedo = onRedo,
                onCollapseChrome = {
                    activePopover = null
                    adjustingBrushSize = false
                    manuallyCollapsed = true
                },
                onPrimaryAction = onUpload,
                extraActionIcon = NekoIcons.ImageFrame,
                extraActionDescription = stringResource(R.string.mask_editor_change_image),
                onExtraAction = onChangeImage,
            )

            CanvasZoomResetPill(
                visible = chromeVisible && (zoom > 1.02f || pan != Offset.Zero),
                zoom = zoom,
                onReset = {
                    zoom = 1f
                    pan = Offset.Zero
                },
            )

            if (uploadError != null) {
                CanvasStudioHintPill(
                    text = uploadError.asString(),
                    isError = true,
                )
            }
        }

        // Layer 1（底部）：轻提示 + 二级调节卡 + 浮动单行工具坞
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = NekoSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
        ) {
            if (chromeVisible && activePopover == null) {
                val hintText = when {
                    inverted -> stringResource(R.string.mask_editor_invert_hint)
                    strokes.isEmpty() && currentStroke == null -> stringResource(R.string.mask_editor_hint)
                    else -> null
                }
                if (hintText != null) {
                    CanvasStudioHintPill(text = hintText)
                }
            }

            MaskStudioPopoverCard(
                visible = chromeVisible,
                activePopover = activePopover,
                brushSize = brushSize,
                onBrushSizeChange = {
                    adjustingBrushSize = true
                    onBrushSizeChange(it)
                },
                onBrushSizeDragEnd = { adjustingBrushSize = false },
                eraser = eraser,
                featherPreset = featherPreset,
                onFeatherPresetChange = onFeatherPresetChange,
                uploading = uploading,
            )

            MaskStudioBottomDock(
                visible = chromeVisible,
                brushSize = brushSize,
                eraser = eraser,
                featherPreset = featherPreset,
                inverted = inverted,
                canClear = strokes.isNotEmpty() || inverted,
                uploading = uploading,
                activePopover = activePopover,
                onSelectBrush = {
                    if (!eraser) {
                        activePopover = if (activePopover == MaskStudioPopover.BRUSH) {
                            null
                        } else {
                            MaskStudioPopover.BRUSH
                        }
                    } else {
                        onEraserChange(false)
                        activePopover = MaskStudioPopover.BRUSH
                    }
                },
                onSelectEraser = {
                    if (eraser) {
                        activePopover = if (activePopover == MaskStudioPopover.BRUSH) {
                            null
                        } else {
                            MaskStudioPopover.BRUSH
                        }
                    } else {
                        onEraserChange(true)
                        activePopover = MaskStudioPopover.BRUSH
                    }
                },
                onToggleFeatherPopover = {
                    activePopover = if (activePopover == MaskStudioPopover.FEATHER) {
                        null
                    } else {
                        MaskStudioPopover.FEATHER
                    }
                },
                onToggleInverted = {
                    activePopover = null
                    onToggleInverted()
                },
                onClear = {
                    activePopover = null
                    onClear()
                },
            )
        }

        // 手动收起后的角落展开圆钮
        CanvasExpandChromeFab(
            visible = manuallyCollapsed && !gestureActive,
            onExpand = { manuallyCollapsed = false },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = NekoSpacing.md, bottom = NekoSpacing.md),
        )
    }
}

@Composable
private fun ImageSourcePicker(
    images: List<HistoryImage>,
    onSelect: (HistoryImage) -> Unit,
    onClose: () -> Unit,
) {
    val galleryFallbackName = stringResource(R.string.mask_editor_gallery_image_name)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onSelect(
                HistoryImage(
                    filename = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                        ?: galleryFallbackName,
                    subfolder = "",
                    type = "local",
                    url = uri.toString(),
                ),
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NekoSpacing.sm, vertical = NekoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.mask_editor_close),
                )
            }
            Text(
                text = stringResource(R.string.mask_editor_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { galleryLauncher.launch("image/*") },
                shape = NekoShape.pill,
            ) {
                Text(stringResource(R.string.mask_editor_pick_from_gallery))
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = NekoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.mask_editor_pick_image),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (images.isEmpty()) {
                Text(
                    text = stringResource(R.string.mask_editor_no_images),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                ) {
                    itemsIndexed(
                        images,
                        key = { index, image ->
                            "${image.url ?: "${image.type}_${image.subfolder}_${image.filename}"}_$index"
                        },
                    ) { _, image ->
                        Card(
                            onClick = { onSelect(image) },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        ) {
                            AsyncImage(
                                model = image.url,
                                contentDescription = image.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(156.dp),
                            )
                            Text(
                                text = image.filename,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = NekoSpacing.sm, vertical = NekoSpacing.xs),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820)
@Composable
private fun MaskEditorStudioPreview() {
    NekoPaintTheme(darkTheme = true) {
        Surface(color = NekoEditorCanvas) {
            MaskEditorStudioBody(
                image = HistoryImage(
                    filename = "sample.png",
                    subfolder = "",
                    type = "output",
                    url = "https://example.invalid/sample.png",
                ),
                strokes = emptyList(),
                currentStroke = null,
                brushSize = 28f,
                eraser = false,
                featherPreset = MaskFeatherPreset.SOFT,
                inverted = false,
                imageSize = IntSize(832, 1216),
                imageLoadFailed = false,
                loadTimedOut = false,
                loadAttempt = 0,
                canUndo = true,
                canRedo = false,
                uploading = false,
                canUpload = true,
                uploadError = null,
                onBrushSizeChange = {},
                onEraserChange = {},
                onFeatherPresetChange = {},
                onToggleInverted = {},
                onRetry = {},
                onImageSize = {},
                onImageFailed = {},
                onStrokeChange = {},
                onStrokeCommit = {},
                onUndo = {},
                onRedo = {},
                onClear = {},
                onChangeImage = {},
                onClose = {},
                onUpload = {},
            )
        }
    }
}
