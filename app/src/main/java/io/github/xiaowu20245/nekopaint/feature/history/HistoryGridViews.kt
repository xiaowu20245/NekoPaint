package io.github.xiaowu20245.nekopaint.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
internal fun HistoryDateGroupHeader(
    title: String,
    countLabel: String,
    horizontalPadding: Dp = 0.dp,
    topPadding: Dp = 6.dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topPadding,
                bottom = 2.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------- VIEW B: MEDIA-FIRST GRID ----------------

@Composable
internal fun GalleryGridView(
    entries: List<HistoryEntry>,
    tasksById: Map<String, TaskRecord>,
    hostNames: Map<String, String>,
    activeServerIds: Set<String>,
    favoritePromptIds: Set<String> = emptySet(),
    showHostBadge: Boolean,
    showTempPreviews: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    selectableIds: Set<String>,
    onEnterSelection: (HistoryEntry) -> Unit,
    onToggleSelect: (HistoryEntry) -> Unit,
    onUpdateSelectedIds: (Set<String>) -> Unit,
    onReadOnlyNotify: (String) -> Unit,
    onOpenSheet: (HistoryEntry, Int) -> Unit,
    onOpenLightbox: (HistoryEntry, Int) -> Unit,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
) {
    val todayLabel = stringResource(R.string.history_group_today)
    val yesterdayLabel = stringResource(R.string.history_group_yesterday)
    val earlierLabel = stringResource(R.string.history_group_earlier)
    val groupedEntries = remember(entries, todayLabel, yesterdayLabel, earlierLabel) {
        entries.groupBy {
            formatDateGroup(it.timestamp, todayLabel, yesterdayLabel, earlierLabel)
        }.entries.toList()
    }
    val dragTiles = remember(groupedEntries) {
        groupedEntries.flatMap { (_, groupEntries) ->
            groupEntries.map { entry ->
                DragSelectTile(key = galleryItemKey(entry), entry = entry)
            }
        }
    }
    val gridState = rememberLazyGridState()
    val contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    val leftPaddingPx = with(LocalDensity.current) {
        contentPadding.calculateLeftPadding(LocalLayoutDirection.current).toPx()
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .nekoVerticalScrollbar(
                state = gridState,
                topPadding = 8.dp,
                bottomPadding = 24.dp,
            )
            .historyGridDragSelect(
                gridState = gridState,
                tiles = dragTiles,
                leftContentPaddingPx = leftPaddingPx,
                selectionMode = selectionMode,
                selectedIds = selectedIds,
                selectableIds = selectableIds,
                onEnterSelection = onEnterSelection,
                onUpdateSelectedIds = onUpdateSelectedIds,
                onReadOnlyNotify = onReadOnlyNotify,
            ),
    ) {
        groupedEntries.forEachIndexed { groupIndex, (dateGroup, groupEntries) ->
            item(
                key = "grid_header_$dateGroup",
                span = { GridItemSpan(2) },
                contentType = "date_header",
            ) {
                HistoryDateGroupHeader(
                    title = dateGroup,
                    countLabel = stringResource(R.string.history_group_entry_count, groupEntries.size),
                    topPadding = if (groupIndex == 0) 2.dp else 8.dp,
                )
            }

            items(
                items = groupEntries,
                key = ::galleryItemKey,
                contentType = { "grid_card" },
            ) { entry ->
                val task = tasksById[entry.promptId]
                val selected = entry.promptId in selectedIds
                val firstImage = remember(entry, showTempPreviews) {
                    entry.visibleImages(showTempPreviews).firstOrNull()
                }
                val metadata = remember(task, entry) {
                    HistoryMetadataExtractor.extract(task, entry)
                }

                GalleryGridCard(
                    entry = entry,
                    task = task,
                    image = firstImage,
                    metadata = metadata,
                    hostName = hostNames[entry.serverId] ?: entry.serverId.take(8),
                    isActiveHost = entry.serverId in activeServerIds,
                    showHostBadge = showHostBadge,
                    favorite = entry.promptId in favoritePromptIds,
                    selected = selected,
                    selectionMode = selectionMode,
                    onClick = {
                        if (selectionMode) {
                            onToggleSelect(entry)
                        } else {
                            onOpenSheet(entry, 0)
                        }
                    },
                    onImageClick = {
                        if (selectionMode) {
                            onToggleSelect(entry)
                        } else {
                            onOpenLightbox(entry, 0)
                        }
                    },
                )
            }
        }

        if (hasMore || loadingMore) {
            item(span = { GridItemSpan(2) }) {
                GridLoadMoreFooter(
                    loadingMore = loadingMore,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

private fun galleryItemKey(entry: HistoryEntry): String = "${entry.serverId}_${entry.promptId}"

@Composable
private fun GalleryGridCard(
    entry: HistoryEntry,
    task: TaskRecord?,
    image: HistoryImage?,
    metadata: ExtractedTaskMetadata,
    hostName: String,
    isActiveHost: Boolean,
    showHostBadge: Boolean,
    favorite: Boolean = false,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onImageClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(NekoRadius.mdPlus),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = NekoRadius.mdPlus, topEnd = NekoRadius.mdPlus))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onImageClick),
            ) {
                if (image?.url != null) {
                    HistorySubcomposeImage(
                        url = image.url,
                        modifier = Modifier.fillMaxSize(),
                        imageDescription = stringResource(
                            R.string.history_image_description,
                            image.filename,
                        ),
                        thumbnailPx = 512,
                    )
                } else {
                    val outputSummary = nonImageOutputSummary(entry.otherOutputs)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = outputSummary ?: stringResource(R.string.history_no_images),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (showHostBadge) {
                    HostBadge(
                        hostName = hostName,
                        active = isActiveHost,
                        overlay = true,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .widthIn(max = 124.dp),
                    )
                }

                if (favorite && !selectionMode) {
                    FavoriteStarBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    )
                }

                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onClick() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            uncheckedColor = Color.White,
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                    )
                }

                if (image != null) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.xxs),
                        color = if (image.type == "output") Color.Black.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = if (image.type == "output") stringResource(R.string.history_tag_output)
                            else stringResource(R.string.history_tag_temp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (image.type == "output") Color.White else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = task?.templateName ?: shortId(entry.promptId),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val prompt = metadata.prompt ?: HistoryMetadataExtractor.extractPrompt(task, null)
                if (!prompt.isNullOrBlank()) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                entry.timestamp?.let { ts ->
                    Text(
                        text = formatDateTime(ts),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

// ---------------- VIEW C: COMPACT 3-COLUMN ALBUM ----------------

@Composable
internal fun CompactAlbumView(
    entries: List<HistoryEntry>,
    hostNames: Map<String, String>,
    activeServerIds: Set<String>,
    favoritePromptIds: Set<String> = emptySet(),
    showHostBadge: Boolean,
    showTempPreviews: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    selectableIds: Set<String>,
    onEnterSelection: (HistoryEntry) -> Unit,
    onToggleSelect: (HistoryEntry) -> Unit,
    onUpdateSelectedIds: (Set<String>) -> Unit,
    onReadOnlyNotify: (String) -> Unit,
    onOpenLightbox: (HistoryEntry, Int) -> Unit,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
) {
    val todayLabel = stringResource(R.string.history_group_today)
    val yesterdayLabel = stringResource(R.string.history_group_yesterday)
    val earlierLabel = stringResource(R.string.history_group_earlier)
    // 先展平可见图片再按日期分组，避免仅有无图任务的日期出现空分组标题。
    val groupedImages = remember(
        entries,
        showTempPreviews,
        todayLabel,
        yesterdayLabel,
        earlierLabel,
    ) {
        entries.flatMap { entry ->
            entry.visibleImages(showTempPreviews).mapIndexed { idx, img ->
                Triple(entry, img, idx)
            }
        }.groupBy { (entry, _, _) ->
            formatDateGroup(entry.timestamp, todayLabel, yesterdayLabel, earlierLabel)
        }.entries.toList()
    }
    val dragTiles = remember(groupedImages) {
        groupedImages.flatMap { (_, groupImages) ->
            groupImages.map { triple ->
                DragSelectTile(
                    key = albumItemKey(triple),
                    entry = triple.first,
                )
            }
        }
    }
    val gridState = rememberLazyGridState()
    val contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp)
    val leftPaddingPx = with(LocalDensity.current) {
        contentPadding.calculateLeftPadding(LocalLayoutDirection.current).toPx()
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .fillMaxSize()
            .nekoVerticalScrollbar(
                state = gridState,
                topPadding = 8.dp,
                bottomPadding = 24.dp,
            )
            .historyGridDragSelect(
                gridState = gridState,
                tiles = dragTiles,
                leftContentPaddingPx = leftPaddingPx,
                selectionMode = selectionMode,
                selectedIds = selectedIds,
                selectableIds = selectableIds,
                onEnterSelection = onEnterSelection,
                onUpdateSelectedIds = onUpdateSelectedIds,
                onReadOnlyNotify = onReadOnlyNotify,
            ),
    ) {
        groupedImages.forEachIndexed { groupIndex, (dateGroup, groupImages) ->
            item(
                key = "album_header_$dateGroup",
                span = { GridItemSpan(3) },
                contentType = "date_header",
            ) {
                HistoryDateGroupHeader(
                    title = dateGroup,
                    countLabel = stringResource(R.string.history_group_image_count, groupImages.size),
                    horizontalPadding = 8.dp,
                    topPadding = if (groupIndex == 0) 4.dp else 10.dp,
                )
            }

            items(
                items = groupImages,
                key = ::albumItemKey,
                contentType = { "album_tile" },
            ) { (entry, image, index) ->
                val selected = entry.promptId in selectedIds
                val favorite = entry.promptId in favoritePromptIds

                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(NekoRadius.xxs))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable {
                            if (selectionMode) {
                                onToggleSelect(entry)
                            } else {
                                onOpenLightbox(entry, index)
                            }
                        },
                ) {
                    HistorySubcomposeImage(
                        url = image.url,
                        modifier = Modifier.fillMaxSize(),
                        imageDescription = stringResource(
                            R.string.history_image_description,
                            image.filename,
                        ),
                        thumbnailPx = 384,
                    )

                    if (showHostBadge) {
                        HostBadge(
                            hostName = hostNames[entry.serverId] ?: entry.serverId.take(8),
                            active = entry.serverId in activeServerIds,
                            overlay = true,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                                .widthIn(max = 94.dp),
                        )
                    }

                    if (favorite && !selectionMode) {
                        FavoriteStarBadge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp),
                        )
                    }

                    if (selectionMode) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onToggleSelect(entry) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = Color.White,
                            ),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp),
                        )
                    }
                }
            }
        }

        if (hasMore || loadingMore) {
            item(span = { GridItemSpan(3) }) {
                GridLoadMoreFooter(
                    loadingMore = loadingMore,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

private fun albumItemKey(item: Triple<HistoryEntry, HistoryImage, Int>): String {
    val (entry, image, index) = item
    return "${entry.serverId}_${entry.promptId}_${image.type}_${image.subfolder}_${image.filename}_$index"
}

@Composable
private fun GridLoadMoreFooter(
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedButton(
            onClick = onLoadMore,
            enabled = !loadingMore,
            shape = NekoShape.pill,
        ) {
            if (loadingMore) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                stringResource(
                    if (loadingMore) R.string.history_loading_more else R.string.history_load_more,
                ),
            )
        }
    }
}

@Composable
private fun FavoriteStarBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.56f),
        modifier = modifier,
    ) {
        Icon(
            imageVector = NekoIcons.StarFilled,
            contentDescription = null,
            tint = Color(0xFFF5B400),
            modifier = Modifier
                .padding(4.dp)
                .size(13.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun HistoryDateGroupHeaderPreview() {
    NekoPaintTheme {
        HistoryDateGroupHeader(
            title = "今天",
            countLabel = "12 张",
            horizontalPadding = 12.dp,
        )
    }
}
