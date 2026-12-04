package io.github.xiaowu20245.nekopaint.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class LightboxItem(
    val entry: HistoryEntry,
    val image: HistoryImage,
)

internal data class LightboxSession(
    val items: List<LightboxItem>,
    val initialIndex: Int,
)

/**
 * 跨批次全屏浏览列表构建策略：把当前筛选下的所有可见批次图片展平为有序列表，
 * 让用户左右滑动时既能看同批次多图，也能无缝切到前后批次的成图。
 */
internal object HistoryLightboxPolicy {

    fun buildSession(
        entries: List<HistoryEntry>,
        showTempImages: Boolean,
        targetEntry: HistoryEntry,
        targetImage: HistoryImage,
    ): LightboxSession {
        val flattened = entries.flatMap { entry ->
            entry.visibleImages(showTempImages).map { image -> LightboxItem(entry, image) }
        }
        val matchIndex = flattened.indexOfFirst { item ->
            item.entry.promptId == targetEntry.promptId &&
                item.image.filename == targetImage.filename &&
                item.image.subfolder == targetImage.subfolder &&
                item.image.type == targetImage.type
        }
        if (matchIndex >= 0) {
            return LightboxSession(items = flattened, initialIndex = matchIndex)
        }
        return LightboxSession(
            items = listOf(LightboxItem(targetEntry, targetImage)) + flattened,
            initialIndex = 0,
        )
    }

    /**
     * 按图片经 ContentScale.Fit 适配后的真实渲染尺寸计算最大平移边界，
     * 避免横图或竖图放大时把图片外的黑色空白区域拖入画面。
     */
    fun maxPanOffset(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
        scale: Float,
    ): Pair<Float, Float> {
        if (scale <= 1f || containerWidth <= 0f || containerHeight <= 0f) return 0f to 0f
        val (fittedW, fittedH) = if (imageWidth > 0f && imageHeight > 0f) {
            val fitRatio = minOf(containerWidth / imageWidth, containerHeight / imageHeight)
            (imageWidth * fitRatio) to (imageHeight * fitRatio)
        } else {
            containerWidth to containerHeight
        }
        val maxX = ((fittedW * scale - containerWidth) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * scale - containerHeight) / 2f).coerceAtLeast(0f)
        return maxX to maxY
    }

    /** 双击放大时以点击位置为焦点计算目标偏移，并钳位到图片真实边界内。 */
    fun doubleTapTargetOffset(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
        tapX: Float,
        tapY: Float,
        targetScale: Float,
    ): Offset {
        if (targetScale <= 1f || containerWidth <= 0f || containerHeight <= 0f) return Offset.Zero
        val (maxX, maxY) = maxPanOffset(
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            scale = targetScale,
        )
        val rawX = (containerWidth / 2f - tapX) * (targetScale - 1f)
        val rawY = (containerHeight / 2f - tapY) * (targetScale - 1f)
        return Offset(
            x = rawX.coerceIn(-maxX, maxX),
            y = rawY.coerceIn(-maxY, maxY),
        )
    }
}

/**
 * 保存图片防连点冷却门控：同一张图保存成功后在 [perImageCooldownMs] 内阻止重复写入相册，
 * 避免短时间误触多次产生重复 `(1)` 文件；切换不同图片仍可快速连续保存。
 */
internal class ImageSaveCooldownGate(
    private val perImageCooldownMs: Long = DEFAULT_PER_IMAGE_COOLDOWN_MS,
    private val globalCooldownMs: Long = DEFAULT_GLOBAL_COOLDOWN_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val savedAtByUrl = LinkedHashMap<String, Long>()
    private var lastSavedAt: Long = 0L

    fun remainingMs(url: String): Long {
        val current = now()
        val perImageRemaining = savedAtByUrl[url]
            ?.let { savedAt -> (savedAt + perImageCooldownMs - current).coerceAtLeast(0L) }
            ?: 0L
        val globalRemaining = if (lastSavedAt > 0L) {
            (lastSavedAt + globalCooldownMs - current).coerceAtLeast(0L)
        } else {
            0L
        }
        return maxOf(perImageRemaining, globalRemaining)
    }

    fun recordSuccess(url: String) {
        val current = now()
        lastSavedAt = current
        savedAtByUrl[url] = current
        // 清理已过期记录，避免长会话 map 无限增长。
        if (savedAtByUrl.size > 64) {
            val cutoff = current - perImageCooldownMs
            savedAtByUrl.entries.removeAll { it.value < cutoff }
        }
    }

    companion object {
        const val DEFAULT_PER_IMAGE_COOLDOWN_MS = 3_000L
        const val DEFAULT_GLOBAL_COOLDOWN_MS = 600L
    }
}

@Composable
internal fun HistoryLightboxDialog(
    session: LightboxSession,
    savingImageUrl: String? = null,
    sharingImageUrl: String? = null,
    recentlySavedImageUrl: String? = null,
    snackbarHostState: SnackbarHostState? = null,
    onDismiss: () -> Unit,
    onSaveImage: (HistoryImage) -> Unit,
    onShareImage: (HistoryImage) -> Unit,
    onSendToWorkflow: ((HistoryImage) -> Unit)? = null,
    favoritePromptIds: Set<String> = emptySet(),
    onToggleFavorite: ((HistoryEntry) -> Unit)? = null,
    onMore: (LightboxItem) -> Unit,
) {
    if (session.items.isEmpty()) return
    val startIndex = session.initialIndex.coerceIn(0, session.items.lastIndex)
    val pagerState = rememberPagerState(initialPage = startIndex) { session.items.size }
    val zoomScales = remember { mutableStateMapOf<Int, Float>() }
    var pagerEnabled by remember { mutableStateOf(true) }
    var showOverlay by remember { mutableStateOf(true) }
    var overlayBeforeZoom by remember { mutableStateOf(true) }
    var wasZoomed by remember { mutableStateOf(false) }

    val currentItem = session.items[pagerState.currentPage.coerceIn(0, session.items.lastIndex)]
    val isFavorite = currentItem.entry.promptId in favoritePromptIds
    val currentScale = zoomScales[pagerState.currentPage] ?: 1f
    val isZoomed = currentScale > 1.01f
    val currentUrl = currentItem.image.url
    val isSaving = currentUrl != null && savingImageUrl == currentUrl
    val isSharing = currentUrl != null && sharingImageUrl == currentUrl
    val isRecentlySaved = currentUrl != null && recentlySavedImageUrl == currentUrl

    LaunchedEffect(pagerState.currentPage) {
        pagerEnabled = (zoomScales[pagerState.currentPage] ?: 1f) <= 1.01f
    }

    // 放大时自动淡出操作按钮不挡画面细节；缩回 1x 时恢复放大前的显隐状态。
    LaunchedEffect(isZoomed) {
        if (isZoomed && !wasZoomed) {
            overlayBeforeZoom = showOverlay
            showOverlay = false
        } else if (!isZoomed && wasZoomed) {
            showOverlay = overlayBeforeZoom
        }
        wasZoomed = isZoomed
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = pagerEnabled,
                key = { page ->
                    val item = session.items[page]
                    "${item.entry.promptId}:${item.image.type}:${item.image.subfolder}:${item.image.filename}:$page"
                },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = session.items[page]
                ZoomableLightboxImage(
                    image = item.image,
                    onScaleChange = { scale ->
                        zoomScales[page] = scale
                        if (page == pagerState.currentPage) {
                            pagerEnabled = scale <= 1.01f
                        }
                    },
                    onTap = { showOverlay = !showOverlay },
                    onLongPress = { onMore(item) },
                )
            }

            // 顶部无标题栏，仅在右上角保留轻量半透明关闭按钮。
            AnimatedVisibility(
                visible = showOverlay,
                enter = fadeIn(animationSpec = tween(OVERLAY_FADE_MS)),
                exit = fadeOut(animationSpec = tween(OVERLAY_FADE_MS)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp, end = 8.dp),
            ) {
                LightboxIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.image_viewer_close),
                    circleBackdrop = true,
                    onClick = onDismiss,
                )
            }

            // 右下角紧凑纯图标操作胶囊（保存 / 分享 / 更多），去掉冗余文字说明。
            AnimatedVisibility(
                visible = showOverlay,
                enter = fadeIn(animationSpec = tween(OVERLAY_FADE_MS)),
                exit = fadeOut(animationSpec = tween(OVERLAY_FADE_MS)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 14.dp, bottom = 14.dp),
            ) {
                Surface(
                    shape = NekoShape.pill,
                    color = Color.Black.copy(alpha = 0.56f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        LightboxIconButton(
                            icon = if (isRecentlySaved) Icons.Outlined.Check else NekoIcons.Download,
                            contentDescription = stringResource(R.string.history_sheet_save),
                            busy = isSaving,
                            dimmed = isRecentlySaved,
                            onClick = { onSaveImage(currentItem.image) },
                        )
                        LightboxIconButton(
                            icon = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.history_action_share),
                            busy = isSharing,
                            onClick = { onShareImage(currentItem.image) },
                        )
                        if (onSendToWorkflow != null) {
                            LightboxIconButton(
                                icon = NekoIcons.Send,
                                contentDescription = stringResource(R.string.history_action_send_to_workflow),
                                onClick = { onSendToWorkflow(currentItem.image) },
                            )
                        }
                        if (onToggleFavorite != null) {
                            LightboxIconButton(
                                icon = if (isFavorite) NekoIcons.StarFilled else NekoIcons.StarOutline,
                                contentDescription = stringResource(
                                    if (isFavorite) {
                                        R.string.history_action_unfavorite
                                    } else {
                                        R.string.history_action_favorite
                                    },
                                ),
                                iconTint = if (isFavorite) Color(0xFFF5B400) else Color.White,
                                onClick = { onToggleFavorite(currentItem.entry) },
                            )
                        }
                        LightboxIconButton(
                            icon = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.history_more_actions),
                            onClick = { onMore(currentItem) },
                        )
                    }
                }
            }

            snackbarHostState?.let { host ->
                SnackbarHost(
                    hostState = host,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (showOverlay) 76.dp else 20.dp,
                        ),
                )
            }
        }
    }
}

@Composable
private fun LightboxIconButton(
    icon: ImageVector,
    contentDescription: String,
    busy: Boolean = false,
    dimmed: Boolean = false,
    circleBackdrop: Boolean = false,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (circleBackdrop) Color.Black.copy(alpha = 0.48f) else Color.Transparent,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint.copy(alpha = if (dimmed) 0.65f else 0.94f),
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomableLightboxImage(
    image: HistoryImage,
    onScaleChange: (Float) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    var animJob by remember { mutableStateOf<Job?>(null) }
    var imageSize by remember { mutableStateOf(Size.Unspecified) }

    LaunchedEffect(scaleAnim.value) {
        onScaleChange(scaleAnim.value)
    }

    fun animateZoomTo(targetScale: Float, targetOffset: Offset) {
        animJob?.cancel()
        animJob = scope.launch {
            val scaleSpec = tween<Float>(ZOOM_TRANSITION_MS, easing = FastOutSlowInEasing)
            val offsetSpec = tween<Offset>(ZOOM_TRANSITION_MS, easing = FastOutSlowInEasing)
            launch { scaleAnim.animateTo(targetScale, scaleSpec) }
            launch { offsetAnim.animateTo(targetOffset, offsetSpec) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var gestured = false
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val currentScale = scaleAnim.value
                        // 未放大时把单指横滑留给 HorizontalPager；仅在双指或实际产生缩放/拖动时消费，
                        // 避免放大状态下把单击显隐和双击还原手势误吞掉。
                        if (pressedCount > 1 || currentScale > 1.01f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val hasTransform = kotlin.math.abs(zoomChange - 1f) > 0.001f ||
                                panChange != Offset.Zero
                            if (pressedCount > 1 || hasTransform) {
                                gestured = true
                                animJob?.cancel()
                                val nextScale = if (pressedCount > 1) {
                                    (currentScale * zoomChange).coerceIn(
                                        LIGHTBOX_MIN_RUBBER_SCALE,
                                        LIGHTBOX_MAX_RUBBER_SCALE,
                                    )
                                } else {
                                    currentScale
                                }
                                val (maxX, maxY) = HistoryLightboxPolicy.maxPanOffset(
                                    containerWidth = size.width.toFloat(),
                                    containerHeight = size.height.toFloat(),
                                    imageWidth = if (imageSize.isSpecified) imageSize.width else 0f,
                                    imageHeight = if (imageSize.isSpecified) imageSize.height else 0f,
                                    scale = nextScale.coerceAtLeast(1f),
                                )
                                val nextOffset = if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        x = (offsetAnim.value.x + panChange.x).coerceIn(-maxX, maxX),
                                        y = (offsetAnim.value.y + panChange.y).coerceIn(-maxY, maxY),
                                    )
                                }
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    scaleAnim.snapTo(nextScale)
                                    offsetAnim.snapTo(nextOffset)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    // 双指松手时，若超出 1x~4x 弹性区间或接近 1x，平滑过渡回弹到有效边界。
                    if (gestured) {
                        val endScale = scaleAnim.value
                        if (endScale < 1.04f) {
                            animateZoomTo(1f, Offset.Zero)
                        } else if (endScale > LIGHTBOX_MAX_SCALE) {
                            val (maxX, maxY) = HistoryLightboxPolicy.maxPanOffset(
                                containerWidth = size.width.toFloat(),
                                containerHeight = size.height.toFloat(),
                                imageWidth = if (imageSize.isSpecified) imageSize.width else 0f,
                                imageHeight = if (imageSize.isSpecified) imageSize.height else 0f,
                                scale = LIGHTBOX_MAX_SCALE,
                            )
                            animateZoomTo(
                                targetScale = LIGHTBOX_MAX_SCALE,
                                targetOffset = Offset(
                                    x = offsetAnim.value.x.coerceIn(-maxX, maxX),
                                    y = offsetAnim.value.y.coerceIn(-maxY, maxY),
                                ),
                            )
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        if (scaleAnim.value > 1.01f) {
                            animateZoomTo(1f, Offset.Zero)
                        } else {
                            val targetOffset = HistoryLightboxPolicy.doubleTapTargetOffset(
                                containerWidth = size.width.toFloat(),
                                containerHeight = size.height.toFloat(),
                                imageWidth = if (imageSize.isSpecified) imageSize.width else 0f,
                                imageHeight = if (imageSize.isSpecified) imageSize.height else 0f,
                                tapX = tapOffset.x,
                                tapY = tapOffset.y,
                                targetScale = LIGHTBOX_DOUBLE_TAP_SCALE,
                            )
                            animateZoomTo(LIGHTBOX_DOUBLE_TAP_SCALE, targetOffset)
                        }
                    },
                    onLongPress = { onLongPress() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = image.url,
            contentDescription = image.filename,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val intrinsic = state.painter.intrinsicSize
                if (intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f) {
                    imageSize = intrinsic
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scaleAnim.value,
                    scaleY = scaleAnim.value,
                    translationX = offsetAnim.value.x,
                    translationY = offsetAnim.value.y,
                ),
            loading = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                }
            },
            error = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = NekoIcons.BrokenImage,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = stringResource(R.string.history_image_expired),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
            },
        )
    }
}

private const val LIGHTBOX_MIN_RUBBER_SCALE = 0.85f
private const val LIGHTBOX_MAX_SCALE = 4f
private const val LIGHTBOX_MAX_RUBBER_SCALE = 4.4f
private const val LIGHTBOX_DOUBLE_TAP_SCALE = 2.5f
private const val ZOOM_TRANSITION_MS = 240
private const val OVERLAY_FADE_MS = 200
