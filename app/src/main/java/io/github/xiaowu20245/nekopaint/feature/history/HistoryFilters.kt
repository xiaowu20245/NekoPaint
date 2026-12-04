package io.github.xiaowu20245.nekopaint.feature.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryOutputItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryOutputKind
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoEmptyState
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusBadge
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusMapper
import io.github.xiaowu20245.nekopaint.core.ui.component.icon
import io.github.xiaowu20245.nekopaint.core.ui.component.label
import io.github.xiaowu20245.nekopaint.core.ui.component.tone
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun HistorySubHeader(
    filter: HistoryFilter,
    totalCount: Int,
    favoriteCount: Int = 0,
    selectedCount: Int?,
    hosts: List<HistoryHost>,
    selectedHostId: String?,
    showTempPreviews: Boolean,
    tempSwitchEnabled: Boolean,
    onHostChange: (String?) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onShowTempChange: (Boolean) -> Unit,
) {
    var hostMenuExpanded by remember { mutableStateOf(false) }
    val selectedHost = hosts.firstOrNull { it.id == selectedHostId }
    val hostButtonLabel = selectedHost?.let { host ->
        if (host.aliasCount > 1) {
            "${host.name} +${host.aliasCount - 1}"
        } else {
            host.name
        }
    } ?: stringResource(R.string.history_host_all)
    val filterScrollState = rememberScrollState()
    val edgeBg = MaterialTheme.colorScheme.background

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            HostFilterButton(
                label = hostButtonLabel,
                selected = selectedHost != null,
                expanded = hostMenuExpanded,
                onClick = { hostMenuExpanded = true },
            )

            DropdownMenu(
                expanded = hostMenuExpanded,
                onDismissRequest = { hostMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.history_host_all)) },
                    onClick = {
                        hostMenuExpanded = false
                        onHostChange(null)
                    },
                )
                hosts.forEach { host ->
                    DropdownMenuItem(
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = host.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (host.active) FontWeight.SemiBold
                                        else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (host.active) {
                                        Text(
                                            text = stringResource(R.string.history_host_current),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                if (host.aliasCount > 1) {
                                    Text(
                                        text = host.aliasNames.joinToString(" / ") +
                                            " · " + stringResource(R.string.history_host_same_address),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            hostMenuExpanded = false
                            onHostChange(host.id)
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(start = 6.dp, end = 4.dp)
                .width(1.dp)
                .height(18.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        )

        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(filterScrollState)
                    .padding(start = 2.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedCount != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CircleShape,
                        modifier = Modifier.height(32.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.history_selected_count, selectedCount),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                HistoryFilterPill(
                    label = stringResource(R.string.history_filter_all_count, totalCount),
                    selected = filter == HistoryFilter.ALL,
                    onClick = { onFilterChange(HistoryFilter.ALL) },
                )
                HistoryFilterPill(
                    label = if (favoriteCount > 0) {
                        stringResource(R.string.history_filter_favorites_count, favoriteCount)
                    } else {
                        stringResource(R.string.history_filter_favorites)
                    },
                    selected = filter == HistoryFilter.FAVORITES,
                    onClick = { onFilterChange(HistoryFilter.FAVORITES) },
                )
                HistoryFilterPill(
                    label = stringResource(R.string.history_filter_output_label),
                    selected = filter == HistoryFilter.OUTPUTS,
                    onClick = { onFilterChange(HistoryFilter.OUTPUTS) },
                )
                HistoryFilterPill(
                    label = stringResource(R.string.history_filter_temp_label),
                    selected = filter == HistoryFilter.TEMP,
                    onClick = { onFilterChange(HistoryFilter.TEMP) },
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(14.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                )
                HistoryTempTogglePill(
                    label = stringResource(R.string.history_show_temp_switch),
                    checked = showTempPreviews,
                    enabled = tempSwitchEnabled,
                    onCheckedChange = onShowTempChange,
                )
                if (!tempSwitchEnabled) {
                    Text(
                        text = stringResource(R.string.history_temp_forced_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (filterScrollState.canScrollBackward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(12.dp)
                        .height(44.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(edgeBg, edgeBg.copy(alpha = 0f)),
                            ),
                        ),
                )
            }
            if (filterScrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(18.dp)
                        .height(44.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(edgeBg.copy(alpha = 0f), edgeBg),
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun HostFilterButton(
    label: String,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(NekoRadius.smPlus)
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        null
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            modifier = Modifier
                .widthIn(max = 148.dp)
                .height(32.dp)
                .clip(shape)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(color = contentColor),
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = NekoIcons.ServerRack,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = NekoIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(if (expanded) 270f else 90f),
                )
            }
        }
    }
}

@Composable
private fun HistoryFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) {
        null
    } else {
        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = NekoShape.pill,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            modifier = Modifier
                .height(32.dp)
                .clip(NekoShape.pill)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(color = contentColor),
                ),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HistoryTempTogglePill(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = if (checked) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = if (checked) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (checked) {
        null
    } else {
        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = NekoShape.pill,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            modifier = Modifier
                .height(32.dp)
                .alpha(if (enabled) 1f else 0.55f)
                .clip(NekoShape.pill)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(color = contentColor),
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (checked && enabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun HistorySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        singleLine = true,
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        placeholder = {
            Text(
                text = stringResource(R.string.history_search_hint),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = {
            IconButton(
                onClick = {
                    if (query.isNotEmpty()) onQueryChange("") else onClose()
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.history_search_clear),
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    )
}

@Composable
internal fun EmptyHistory(
    loading: Boolean,
    emptyTitle: String = stringResource(R.string.history_empty),
    emptySubtitle: String = stringResource(R.string.history_empty_desc),
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(strokeWidth = 2.dp)
            Text(
                text = stringResource(R.string.history_detail_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            NekoEmptyState(
                icon = NekoIcons.Timeline,
                title = emptyTitle,
                subtitle = emptySubtitle,
            )
        }
    }
}

@Composable
internal fun HostBadge(
    hostName: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
) {
    val containerColor = when {
        overlay -> Color.Black.copy(alpha = 0.62f)
        active -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when {
        overlay -> Color.White
        active -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = NekoShape.pill,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (active) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (overlay) Color.White else MaterialTheme.colorScheme.primary,
                        ),
                )
            }
            Text(
                text = hostName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    val mapped = NekoStatusMapper.task(status)
    NekoStatusBadge(
        text = mapped.label(),
        tone = mapped.tone(),
        icon = mapped.icon(),
    )
}

@Composable
fun durationText(start: Long?, end: Long?): String? {
    if (start == null || end == null || end < start) return null
    val totalSeconds = ((end - start) / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> stringResource(R.string.history_duration_hours, hours, minutes)
        minutes > 0 -> stringResource(R.string.history_duration_minutes, minutes, seconds)
        else -> stringResource(R.string.history_duration_seconds, seconds)
    }
}

@Composable
internal fun historyOutputKindLabel(kind: HistoryOutputKind): String = when (kind) {
    HistoryOutputKind.VIDEO -> stringResource(R.string.history_output_kind_video)
    HistoryOutputKind.AUDIO -> stringResource(R.string.history_output_kind_audio)
    HistoryOutputKind.THREE_D -> stringResource(R.string.history_output_kind_3d)
    HistoryOutputKind.TEXT -> stringResource(R.string.history_output_kind_text)
    HistoryOutputKind.FILE -> stringResource(R.string.history_output_kind_file)
}

@Composable
internal fun nonImageOutputSummary(outputs: List<HistoryOutputItem>): String? {
    if (outputs.isEmpty()) return null
    val primary = outputs.first()
    if (primary.kind == HistoryOutputKind.TEXT) {
        return stringResource(R.string.history_non_image_text_summary, primary.label)
    }
    val grouped = outputs.groupBy { it.kind }
    val parts = mutableListOf<String>()
    for ((kind, list) in grouped) {
        parts += stringResource(
            R.string.history_non_image_count_summary,
            list.size,
            historyOutputKindLabel(kind),
        )
    }
    return parts.joinToString(" · ")
}

fun HistoryEntry.visibleImages(showTempPreviews: Boolean): List<HistoryImage> =
    if (showTempPreviews) images else images.filter { it.type == "output" }

fun shortId(promptId: String): String =
    if (promptId.length <= 8) promptId else promptId.take(8)

fun formatTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

fun formatTimeShort(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

internal fun formatDateGroup(
    timestamp: Long?,
    todayLabel: String,
    yesterdayLabel: String,
    earlierLabel: String,
): String {
    if (timestamp == null || timestamp <= 0) return earlierLabel
    val cal = Calendar.getInstance()
    val todayYear = cal.get(Calendar.YEAR)
    val todayDay = cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = timestamp
    val targetYear = cal.get(Calendar.YEAR)
    val targetDay = cal.get(Calendar.DAY_OF_YEAR)

    return when {
        todayYear == targetYear && todayDay == targetDay -> todayLabel
        todayYear == targetYear && todayDay - targetDay == 1 -> yesterdayLabel
        todayYear == targetYear -> SimpleDateFormat("MM-dd", Locale.getDefault())
            .format(Date(timestamp))
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun HistorySubHeaderPreview() {
    val hosts = listOf(
        HistoryHost(id = "h1", name = "主力显卡主机", active = true),
        HistoryHost(id = "h2", name = "笔记本", active = false),
    )
    NekoPaintTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HistorySubHeader(
                filter = HistoryFilter.ALL,
                totalCount = 25,
                selectedCount = null,
                hosts = hosts,
                selectedHostId = null,
                showTempPreviews = false,
                tempSwitchEnabled = true,
                onHostChange = {},
                onFilterChange = {},
                onShowTempChange = {},
            )
            HistorySubHeader(
                filter = HistoryFilter.OUTPUTS,
                totalCount = 12,
                selectedCount = null,
                hosts = hosts,
                selectedHostId = "h1",
                showTempPreviews = true,
                tempSwitchEnabled = true,
                onHostChange = {},
                onFilterChange = {},
                onShowTempChange = {},
            )
            EmptyHistory(loading = false)
        }
    }
}
