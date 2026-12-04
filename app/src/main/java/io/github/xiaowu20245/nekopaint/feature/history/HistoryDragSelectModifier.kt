package io.github.xiaowu20245.nekopaint.feature.history

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot

internal data class DragSelectTile(
    val key: Any,
    val entry: HistoryEntry,
)

private data class DragSession(
    val baseSelected: Set<String>,
    val anchorIndex: Int,
    val targetSelect: Boolean,
    var lastAppliedIndex: Int,
)

private val EdgeScrollZoneDp = 56.dp
private val MaxAutoScrollStepDp = 18.dp
private const val AUTO_SCROLL_FRAME_MS = 16L

@Composable
internal fun Modifier.historyGridDragSelect(
    gridState: LazyGridState,
    tiles: List<DragSelectTile>,
    leftContentPaddingPx: Float,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    selectableIds: Set<String>,
    onEnterSelection: (HistoryEntry) -> Unit,
    onUpdateSelectedIds: (Set<String>) -> Unit,
    onReadOnlyNotify: (String) -> Unit,
): Modifier {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    val edgeZonePx = with(density) { EdgeScrollZoneDp.toPx() }
    val maxScrollStepPx = with(density) { MaxAutoScrollStepDp.toPx() }

    val tileIndexByKey = remember(tiles) {
        tiles.withIndex().associate { (index, tile) -> tile.key to index }
    }
    val orderedPromptIds = remember(tiles) {
        tiles.map { it.entry.promptId }
    }

    val currentTiles by rememberUpdatedState(tiles)
    val currentTileIndexByKey by rememberUpdatedState(tileIndexByKey)
    val currentOrderedPromptIds by rememberUpdatedState(orderedPromptIds)
    val currentLeftPadding by rememberUpdatedState(leftContentPaddingPx)
    val currentSelectionMode by rememberUpdatedState(selectionMode)
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentSelectableIds by rememberUpdatedState(selectableIds)
    val currentOnEnterSelection by rememberUpdatedState(onEnterSelection)
    val currentOnUpdateSelectedIds by rememberUpdatedState(onUpdateSelectedIds)
    val currentOnReadOnlyNotify by rememberUpdatedState(onReadOnlyNotify)

    var autoScrollSpeed by remember(gridState) { mutableFloatStateOf(0f) }
    var activeDragPointer by remember(gridState) { mutableStateOf<Offset?>(null) }
    val activeSession = remember(gridState) { arrayOfNulls<DragSession>(1) }

    fun applyHit(position: Offset) {
        val session = activeSession[0] ?: return
        val hitIndex = hitTestDragTile(
            gridState = gridState,
            tileIndexByKey = currentTileIndexByKey,
            leftPaddingPx = currentLeftPadding,
            position = position,
        ) ?: return
        if (hitIndex != session.lastAppliedIndex) {
            session.lastAppliedIndex = hitIndex
            currentOnUpdateSelectedIds(
                HistorySelectionPolicy.applyDragRange(
                    baseSelected = session.baseSelected,
                    orderedPromptIds = currentOrderedPromptIds,
                    startIndex = session.anchorIndex,
                    endIndex = hitIndex,
                    select = session.targetSelect,
                    selectable = currentSelectableIds,
                ),
            )
        }
    }

    LaunchedEffect(gridState, autoScrollSpeed != 0f) {
        if (autoScrollSpeed == 0f) return@LaunchedEffect
        while (autoScrollSpeed != 0f) {
            val scrolled = gridState.scrollBy(autoScrollSpeed)
            activeDragPointer?.let(::applyHit)
            if (scrolled == 0f) break
            delay(AUTO_SCROLL_FRAME_MS)
        }
    }

    return this.pointerInput(gridState) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial,
            )
            val startIndex = hitTestExactTile(
                gridState = gridState,
                tileIndexByKey = currentTileIndexByKey,
                leftPaddingPx = currentLeftPadding,
                position = down.position,
            ) ?: return@awaitEachGesture
            val startTile = currentTiles.getOrNull(startIndex) ?: return@awaitEachGesture

            var cancelled = false
            var horizontalLockedAt: Offset? = null
            var lastObservedPosition = down.position

            // 未锁定滑动多选前不消费事件，保留单击打开/切换与纵向列表滚动；
            // 多选态横向起滑或任意态长按静止均切换为区间滑选。
            val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var tracking = true
                while (tracking) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed || change.isConsumed) {
                        cancelled = true
                        tracking = false
                    } else {
                        lastObservedPosition = change.position
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (hypot(dx, dy) >= viewConfiguration.touchSlop) {
                            if (currentSelectionMode && abs(dx) >= abs(dy) * 0.85f) {
                                change.consume()
                                horizontalLockedAt = change.position
                            } else {
                                cancelled = true
                            }
                            tracking = false
                        }
                    }
                }
            } == null

            if (cancelled) return@awaitEachGesture
            val initialPosition = horizontalLockedAt
                ?: if (timedOut) lastObservedPosition else return@awaitEachGesture

            if (startTile.entry.promptId !in currentSelectableIds) {
                currentOnReadOnlyNotify(startTile.entry.serverId)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                }
                return@awaitEachGesture
            }

            val baseSelected: Set<String>
            val targetSelect: Boolean
            if (!currentSelectionMode) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnEnterSelection(startTile.entry)
                baseSelected = setOf(startTile.entry.promptId)
                targetSelect = true
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                baseSelected = currentSelectedIds
                targetSelect = startTile.entry.promptId !in baseSelected
            }

            val firstHit = hitTestDragTile(
                gridState = gridState,
                tileIndexByKey = currentTileIndexByKey,
                leftPaddingPx = currentLeftPadding,
                position = initialPosition,
            ) ?: startIndex

            activeSession[0] = DragSession(
                baseSelected = baseSelected,
                anchorIndex = startIndex,
                targetSelect = targetSelect,
                lastAppliedIndex = firstHit,
            )
            currentOnUpdateSelectedIds(
                HistorySelectionPolicy.applyDragRange(
                    baseSelected = baseSelected,
                    orderedPromptIds = currentOrderedPromptIds,
                    startIndex = startIndex,
                    endIndex = firstHit,
                    select = targetSelect,
                    selectable = currentSelectableIds,
                ),
            )

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change: PointerInputChange = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    val pos = change.position
                    activeDragPointer = pos
                    autoScrollSpeed = computeAutoScrollSpeed(
                        pointerY = pos.y,
                        viewportHeight = gridState.layoutInfo.viewportSize.height.toFloat(),
                        edgeZonePx = edgeZonePx,
                        maxStepPx = maxScrollStepPx,
                    )
                    applyHit(pos)
                }
            } finally {
                autoScrollSpeed = 0f
                activeDragPointer = null
                activeSession[0] = null
            }
        }
    }
}

private fun hitTestExactTile(
    gridState: LazyGridState,
    tileIndexByKey: Map<Any, Int>,
    leftPaddingPx: Float,
    position: Offset,
): Int? {
    val layoutInfo = gridState.layoutInfo
    val contentX = position.x - leftPaddingPx
    val contentY = position.y + layoutInfo.viewportStartOffset
    for (item in layoutInfo.visibleItemsInfo) {
        val index = tileIndexByKey[item.key] ?: continue
        if (item.contains(contentX, contentY)) {
            return index
        }
    }
    return null
}

private fun hitTestDragTile(
    gridState: LazyGridState,
    tileIndexByKey: Map<Any, Int>,
    leftPaddingPx: Float,
    position: Offset,
): Int? {
    hitTestExactTile(gridState, tileIndexByKey, leftPaddingPx, position)?.let { return it }
    val layoutInfo = gridState.layoutInfo
    val contentX = position.x - leftPaddingPx
    val contentY = position.y + layoutInfo.viewportStartOffset
    var bestIndex: Int? = null
    var bestDistanceSq = Float.POSITIVE_INFINITY
    for (item in layoutInfo.visibleItemsInfo) {
        val index = tileIndexByKey[item.key] ?: continue
        val distSq = item.distanceSqTo(contentX, contentY)
        if (distSq < bestDistanceSq) {
            bestDistanceSq = distSq
            bestIndex = index
        }
    }
    return bestIndex
}

private fun LazyGridItemInfo.contains(x: Float, y: Float): Boolean {
    val left = offset.x.toFloat()
    val top = offset.y.toFloat()
    return x >= left && x <= left + size.width && y >= top && y <= top + size.height
}

private fun LazyGridItemInfo.distanceSqTo(x: Float, y: Float): Float {
    val dx = when {
        x < offset.x -> offset.x - x
        x > offset.x + size.width -> x - (offset.x + size.width)
        else -> 0f
    }
    val dy = when {
        y < offset.y -> offset.y - y
        y > offset.y + size.height -> y - (offset.y + size.height)
        else -> 0f
    }
    return dx * dx + dy * dy
}

private fun computeAutoScrollSpeed(
    pointerY: Float,
    viewportHeight: Float,
    edgeZonePx: Float,
    maxStepPx: Float,
): Float {
    if (viewportHeight <= 0f || edgeZonePx <= 0f) return 0f
    return when {
        pointerY < edgeZonePx -> {
            val ratio = ((edgeZonePx - pointerY) / edgeZonePx).coerceIn(0f, 1f)
            -maxStepPx * (0.25f + 0.75f * ratio)
        }
        pointerY > viewportHeight - edgeZonePx -> {
            val ratio = ((pointerY - (viewportHeight - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
            maxStepPx * (0.25f + 0.75f * ratio)
        }
        else -> 0f
    }
}
