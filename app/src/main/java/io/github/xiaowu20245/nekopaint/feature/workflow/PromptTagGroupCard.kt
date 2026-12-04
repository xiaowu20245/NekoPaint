package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartSpecialKind
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartWeightCodec
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog

private const val MAX_COLLAPSED_GROUP_TAGS = 6

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptTagGroupCard(
    group: PromptTagGroup,
    onInsert: (() -> Unit)?,
    onEdit: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    var expanded by remember(group.id) { mutableStateOf(false) }
    val hiddenCount = (group.tags.size - MAX_COLLAPSED_GROUP_TAGS).coerceAtLeast(0)
    val visibleTags = if (expanded) group.tags else group.tags.take(MAX_COLLAPSED_GROUP_TAGS)
    val editDesc = stringResource(R.string.prompt_editor_group_edit)
    val deleteDesc = stringResource(R.string.prompt_editor_group_delete)

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = if (hiddenCount > 0) {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NekoRadius.md))
                .clickable { expanded = !expanded }
        } else {
            Modifier.fillMaxWidth()
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "#${group.name}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.xs),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.prompt_editor_group_word_count, group.tags.size),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (onInsert != null) {
                        Surface(
                            shape = NekoShape.pill,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .height(30.dp)
                                .clip(NekoShape.pill)
                                .clickable(role = Role.Button, onClick = onInsert),
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.prompt_editor_group_insert),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onEdit)
                            .semantics { contentDescription = editDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onDeleteRequest)
                            .semantics { contentDescription = deleteDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (group.tags.isEmpty()) {
                Text(
                    text = stringResource(R.string.prompt_editor_group_tags_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                )
            } else {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    visibleTags.forEach { rawTag ->
                        GroupSummaryTagChip(rawTag = rawTag)
                    }
                    if (!expanded && hiddenCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.prompt_editor_group_more_tags, hiddenCount),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = NekoFontSize.micro,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    } else if (expanded && hiddenCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = stringResource(R.string.prompt_editor_group_collapse_tags),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSummaryTagChip(rawTag: String) {
    val parsed = remember(rawTag) { PromptPartWeightCodec.parsePart(rawTag) }
    Surface(
        shape = RoundedCornerShape(NekoRadius.xs),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = parsed.text,
                style = NekoMonoSmall.copy(fontSize = NekoFontSize.micro),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (parsed.hasCustomWeight) {
                PromptWeightMicroBadge(weight = parsed.weight)
            }
        }
    }
}

@Composable
private fun PromptWeightMicroBadge(weight: Float) {
    val isWarning = weight <
        PromptPartWeightCodec.DEFAULT_WEIGHT - PromptPartWeightCodec.WEIGHT_EPSILON
    Surface(
        shape = RoundedCornerShape(NekoRadius.xs),
        color = if (!isWarning) MaterialTheme.colorScheme.primary else NekoTheme.colors.warning,
        contentColor = if (!isWarning) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            NekoTheme.colors.onWarning
        },
    ) {
        Text(
            text = PromptPartWeightCodec.formatWeightLabel(weight),
            style = NekoMonoSmall.copy(
                fontSize = NekoFontSize.micro,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickPickPromptSection(
    selectableParts: List<String>,
    pickedTags: List<String>,
    groupName: String,
    replaceInPrompt: Boolean,
    onToggleTag: (String) -> Unit,
    onPickAll: () -> Unit,
    onClearPicked: () -> Unit,
    onReplaceChange: (Boolean) -> Unit,
) {
    val pickScroll = rememberScrollState()
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.prompt_editor_group_pick_count,
                        pickedTags.size,
                        selectableParts.size,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onPickAll) {
                    Text(text = stringResource(R.string.prompt_editor_group_pick_all))
                }
                if (pickedTags.isNotEmpty()) {
                    TextButton(onClick = onClearPicked) {
                        Text(text = stringResource(R.string.prompt_editor_group_pick_clear))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 136.dp)
                    .scrollStateVerticalScrollbar(
                        state = pickScroll,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    )
                    .verticalScroll(pickScroll)
                    .padding(end = 6.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selectableParts.forEach { tag ->
                        val selected = tag in pickedTags
                        val parsed = remember(tag) { PromptPartWeightCodec.parsePart(tag) }
                        val zh = PromptTagCatalog.zhFor(parsed.text)
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.sm),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(NekoRadius.sm))
                                .clickable(role = Role.Checkbox) { onToggleTag(tag) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tag,
                                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!zh.isNullOrBlank()) {
                                    Text(
                                        text = zh,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (pickedTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(NekoRadius.xs))
                        .clickable { onReplaceChange(!replaceInPrompt) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = replaceInPrompt,
                        onCheckedChange = onReplaceChange,
                    )
                    Text(
                        text = if (groupName.isNotBlank()) {
                            stringResource(R.string.prompt_editor_group_replace_in_prompt, groupName)
                        } else {
                            stringResource(R.string.prompt_editor_group_replace_in_prompt_placeholder)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GroupPreviewChip(
    rawTag: String,
    onRemove: () -> Unit,
) {
    val parsed = remember(rawTag) { PromptPartWeightCodec.parsePart(rawTag) }
    val special = remember(parsed.text) { PromptPartWeightCodec.classifyPart(parsed.text) }
    val zh = if (special is PromptPartSpecialKind.Normal) PromptTagCatalog.zhFor(parsed.text) else null
    val removeDesc = stringResource(R.string.prompt_lexicon_custom_delete, rawTag)
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = parsed.text,
                        style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (parsed.hasCustomWeight) {
                        PromptWeightMicroBadge(weight = parsed.weight)
                    }
                }
                if (!zh.isNullOrBlank()) {
                    Text(
                        text = zh,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onRemove)
                    .semantics { contentDescription = removeDesc },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

/**
 * 供「设置 → 提示词词库」调用的全局标签组创建/编辑弹窗，复用同一套多行联想与预览逻辑。
 */
@Composable
internal fun PromptTagGroupEditorDialog(
    groups: List<PromptTagGroup>,
    editingGroup: PromptTagGroup?,
    onSave: (editingId: String?, name: String, tags: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                PromptTagGroupFormContent(
                    groups = groups,
                    currentPromptParts = emptyList(),
                    editingGroup = editingGroup,
                    onSave = { editingId, name, tags, _, _ ->
                        onSave(editingId, name, tags)
                        onDismiss()
                    },
                    onCancel = onDismiss,
                )
            }
        }
    }
}

internal fun Modifier.scrollStateVerticalScrollbar(
    state: ScrollState,
    color: Color,
): Modifier = drawWithContent {
    drawContent()
    if (state.maxValue <= 0) return@drawWithContent
    val viewportHeight = size.height
    if (viewportHeight <= 0f) return@drawWithContent

    val barWidthPx = 3.dp.toPx()
    val endPaddingPx = 1.dp.toPx()
    val verticalPaddingPx = 4.dp.toPx()
    val trackHeight = (viewportHeight - verticalPaddingPx * 2f).coerceAtLeast(1f)
    val totalHeight = viewportHeight + state.maxValue.toFloat()
    val minThumb = minOf(18.dp.toPx(), trackHeight)
    val thumbHeight = (trackHeight * (viewportHeight / totalHeight))
        .coerceIn(minThumb, trackHeight)
    val scrolledFraction = (state.value.toFloat() / state.maxValue.toFloat()).coerceIn(0f, 1f)
    val thumbTop = verticalPaddingPx + (trackHeight - thumbHeight) * scrolledFraction

    drawRoundRect(
        color = color,
        topLeft = Offset(size.width - barWidthPx - endPaddingPx, thumbTop),
        size = Size(barWidthPx, thumbHeight),
        cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f),
    )
}

@Preview(showBackground = true)
@Composable
private fun PromptTagGroupCardPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        Box(modifier = Modifier.padding(12.dp)) {
            PromptTagGroupCard(
                group = PromptTagGroup(
                    id = "preview",
                    name = "test",
                    tags = listOf(
                        "neck bell",
                        "blonde hair",
                        "(lying:1.2)",
                        "motion blur",
                        "hair between eyes",
                        "puffy sleeves",
                        "silver hair",
                        "fox ears",
                    ),
                ),
                onInsert = {},
                onEdit = {},
                onDeleteRequest = {},
            )
        }
    }
}
