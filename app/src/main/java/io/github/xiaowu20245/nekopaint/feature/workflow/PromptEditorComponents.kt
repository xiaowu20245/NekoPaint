package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartSpecialKind
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartWeightCodec
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagExpander
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

private data class PromptSummaryStats(
    val referencedGroups: List<PromptTagGroup>,
    val partCount: Int,
    val tokenCount: Int,
)

/**
 * 简单模式下的简略提示词卡：两行预览 + 标签组/词条统计，点击进入智能编辑器。
 */
@Composable
internal fun PromptSummaryCard(
    candidate: ParameterCandidate,
    groups: List<PromptTagGroup>,
    isPrimary: Boolean = false,
    canSetPrimary: Boolean = true,
    onTogglePrimary: () -> Unit = {},
    onOpen: () -> Unit,
) {
    val promptStats = remember(candidate.value, groups) {
        val expandedValue = PromptTagExpander.expand(candidate.value, groups)
        PromptSummaryStats(
            referencedGroups = PromptTagExpander.referencedGroups(candidate.value, groups),
            partCount = PromptTagExpander.promptPartCount(expandedValue),
            tokenCount = PromptTagExpander.estimateTokenCount(expandedValue),
        )
    }
    val isNegative = candidate.label.contains("负")
    val referencedGroups = promptStats.referencedGroups
    val partCount = promptStats.partCount
    val tokenCount = promptStats.tokenCount

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NekoRadius.md))
            .clickable(onClick = onOpen),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = candidate.label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isPrimary) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.xs),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.workflow_primary_prompt),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (canSetPrimary) {
                    NekoIconButton(
                        icon = Icons.Outlined.Star,
                        contentDescription = stringResource(
                            if (isPrimary) {
                                R.string.workflow_unset_primary_prompt
                            } else {
                                R.string.workflow_set_primary_prompt
                            },
                        ),
                        onClick = onTogglePrimary,
                        tint = if (isPrimary) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Text(
                    text = "#${candidate.nodeId}",
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NekoIconButton(
                    icon = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.prompt_editor_smart_edit),
                    onClick = onOpen,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Text(
                text = candidate.value.ifBlank {
                    stringResource(R.string.prompt_editor_empty)
                },
                style = NekoMonoSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isNegative) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (referencedGroups.isNotEmpty() || !isNegative) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (referencedGroups.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.prompt_editor_group_count,
                                    referencedGroups.size,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.prompt_editor_item_count, partCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = pluralStringResource(
                            R.plurals.prompt_editor_token_count,
                            tokenCount,
                            tokenCount,
                        ),
                        style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}


internal data class PromptSuggestionItem(
    val key: String,
    val primary: String,
    val secondary: String,
    val insertValue: String,
)

@Composable
internal fun PromptSuggestionPanel(
    query: String,
    items: List<PromptSuggestionItem>,
    @StringRes titleRes: Int = R.string.prompt_editor_suggestion_title,
    onSelect: (PromptSuggestionItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val closeDescription = stringResource(R.string.prompt_editor_suggestion_close)
    val listState = rememberLazyListState()
    LaunchedEffect(query) {
        listState.scrollToItem(0)
    }

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
        ),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(
                        titleRes,
                        query,
                        items.size,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = closeDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "×",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .suggestionVerticalScrollbar(
                        state = listState,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    ),
            ) {
                itemsIndexed(
                    items = items,
                    key = { index, item -> "${item.key}:$index" },
                ) { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                    SuggestionRow(
                        primary = item.primary,
                        secondary = item.secondary,
                        highlighted = index == 0,
                        onClick = { onSelect(item) },
                    )
                }
            }
        }
    }
}

private fun Modifier.suggestionVerticalScrollbar(
    state: LazyListState,
    color: Color,
): Modifier = drawWithContent {
    drawContent()
    if (!state.canScrollForward && !state.canScrollBackward) return@drawWithContent
    val layoutInfo = state.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty() || totalItems <= 0) return@drawWithContent

    val viewportHeight = layoutInfo.viewportSize.height.toFloat()
    if (viewportHeight <= 0f) return@drawWithContent

    val barWidthPx = 3.dp.toPx()
    val endPaddingPx = 2.dp.toPx()
    val verticalPaddingPx = 4.dp.toPx()
    val trackHeight = (viewportHeight - verticalPaddingPx * 2f).coerceAtLeast(1f)
    val avgItemHeight = (visibleItems.sumOf { it.size }.toFloat() / visibleItems.size).coerceAtLeast(1f)
    val estimatedTotalHeight = (avgItemHeight * totalItems).coerceAtLeast(viewportHeight + 1f)
    val minThumb = minOf(18.dp.toPx(), trackHeight)
    val thumbHeight = (trackHeight * (viewportHeight / estimatedTotalHeight))
        .coerceIn(minThumb, trackHeight)

    val maxScrollPx = (estimatedTotalHeight - viewportHeight).coerceAtLeast(1f)
    val firstItem = visibleItems.first()
    val currentScrollPx = (firstItem.index * avgItemHeight - firstItem.offset).coerceIn(0f, maxScrollPx)
    val scrolledFraction = (currentScrollPx / maxScrollPx).coerceIn(0f, 1f)
    val thumbTop = verticalPaddingPx + (trackHeight - thumbHeight) * scrolledFraction

    drawRoundRect(
        color = color,
        topLeft = Offset(size.width - barWidthPx - endPaddingPx, thumbTop),
        size = Size(barWidthPx, thumbHeight),
        cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f),
    )
}

@Composable
internal fun SuggestionRow(
    primary: String,
    secondary: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlighted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = primary,
            style = NekoMonoSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = secondary,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.primary
            },
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.8f),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptSuggestionPanelPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        Box(modifier = Modifier.padding(12.dp)) {
            PromptSuggestionPanel(
                query = "fox",
                items = (1..12).map { index ->
                    PromptSuggestionItem(
                        key = "tag:$index",
                        primary = "fox tag $index",
                        secondary = "狐狸词条 $index",
                        insertValue = "fox tag $index",
                    )
                },
                onSelect = {},
                onDismiss = {},
            )
        }
    }
}

@Composable
internal fun CompactActionButton(
    label: String,
    icon: ImageVector? = null,
    containerColor: Color,
    contentColor: Color,
    height: Dp = 42.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = containerColor,
        contentColor = contentColor.copy(alpha = if (enabled) 1f else 0.5f),
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(NekoRadius.smPlus))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .height(height)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon?.let { imageVector ->
                Icon(
                    imageVector = imageVector,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptSelectedPartsCard(
    parts: List<String>,
    groups: List<PromptTagGroup>,
    onLongClickPart: (Int) -> Unit,
    onRemovePart: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.prompt_editor_selected_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.prompt_editor_expand_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                parts.forEachIndexed { index, part ->
                    val group = groups.firstOrNull { part == "#${it.name}" }
                    PromptPartChip(
                        part = part,
                        group = group,
                        onLongClick = { onLongClickPart(index) },
                        onRemove = { onRemovePart(index) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PromptPartChip(
    part: String,
    group: PromptTagGroup?,
    onLongClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val isGroup = group != null
    val parsed = remember(part) { PromptPartWeightCodec.parsePart(part) }
    val special = remember(parsed.text, isGroup) {
        if (isGroup) PromptPartSpecialKind.Normal else PromptPartWeightCodec.classifyPart(parsed.text)
    }
    val zh = if (isGroup || special !is PromptPartSpecialKind.Normal) {
        null
    } else {
        PromptTagCatalog.zhFor(parsed.text)
    }
    val recognized = zh != null || special !is PromptPartSpecialKind.Normal
    val displayPrimary = when {
        isGroup -> part
        special is PromptPartSpecialKind.Embedding -> special.name
        special is PromptPartSpecialKind.InlineLora -> special.name
        special is PromptPartSpecialKind.Artist -> special.name
        special is PromptPartSpecialKind.Character -> special.name
        else -> parsed.text
    }
    val badgeWeight = when {
        isGroup -> null
        special is PromptPartSpecialKind.InlineLora -> special.modelWeight
        parsed.hasCustomWeight -> parsed.weight
        else -> null
    }
    val displaySecondary = when {
        isGroup -> stringResource(R.string.prompt_editor_tag_group_count, group.tags.size)
        special is PromptPartSpecialKind.Embedding -> stringResource(R.string.prompt_editor_special_embedding)
        special is PromptPartSpecialKind.InlineLora -> stringResource(R.string.prompt_editor_special_inline_lora)
        special is PromptPartSpecialKind.DynamicChoice ->
            stringResource(R.string.prompt_editor_special_dynamic_choice, special.optionCount)
        special is PromptPartSpecialKind.Artist -> stringResource(R.string.prompt_editor_special_artist)
        special is PromptPartSpecialKind.Character -> stringResource(R.string.prompt_editor_special_character)
        special is PromptPartSpecialKind.BreakToken -> stringResource(R.string.prompt_editor_special_break)
        else -> zh ?: stringResource(R.string.prompt_editor_custom_tag)
    }
    val removeDescription = stringResource(R.string.prompt_lexicon_custom_delete, part)
    val longClickLabel = stringResource(R.string.prompt_editor_part_action_open)
    val haptics = LocalHapticFeedback.current
    val backgroundColor = when {
        isGroup -> MaterialTheme.colorScheme.primary
        recognized -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = when {
        isGroup -> MaterialTheme.colorScheme.onPrimary
        recognized -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = backgroundColor,
        contentColor = contentColor,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(NekoRadius.smPlus))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                        onLongClickLabel = longClickLabel,
                    )
                    .padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = displayPrimary,
                        style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badgeWeight != null) {
                        val isWarning = badgeWeight < PromptPartWeightCodec.DEFAULT_WEIGHT - PromptPartWeightCodec.WEIGHT_EPSILON
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = if (!isWarning) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                NekoTheme.colors.warning
                            },
                            contentColor = if (!isWarning) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                NekoTheme.colors.onWarning
                            },
                        ) {
                            Text(
                                text = PromptPartWeightCodec.formatWeightLabel(badgeWeight),
                                style = NekoMonoSmall.copy(
                                    fontSize = NekoFontSize.micro,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = displaySecondary,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                    color = when {
                        isGroup -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        recognized -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .padding(end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onRemove)
                    .semantics { contentDescription = removeDescription },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.75f),
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
