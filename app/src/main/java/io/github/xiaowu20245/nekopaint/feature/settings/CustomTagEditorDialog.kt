package io.github.xiaowu20245.nekopaint.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.CustomPromptTag
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagSuggestion

private const val MAX_CUSTOM_TAG_INPUT_CHARS = 64

@Composable
internal fun CustomTagChip(
    entry: CustomPromptTag,
    baseMatch: PromptTagSuggestion?,
    removing: Boolean,
    onEdit: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val isOverride = baseMatch != null
    val effectiveZh = entry.zh.trim().ifBlank { baseMatch?.zh.orEmpty() }
    val aliasSummary = when {
        entry.aliases.isEmpty() -> ""
        entry.aliases.size == 1 -> entry.aliases.first()
        else -> stringResource(R.string.prompt_lexicon_custom_alias_more, entry.aliases.size)
    }
    val secondaryText = listOf(effectiveZh, aliasSummary)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    val editDesc = stringResource(R.string.prompt_lexicon_custom_edit_cd, entry.tag)
    val deleteDesc = stringResource(R.string.prompt_lexicon_custom_delete, entry.tag)

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier.widthIn(max = 276.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(topStart = NekoRadius.md, bottomStart = NekoRadius.md))
                    .semantics { contentDescription = editDesc }
                    .clickable(
                        enabled = !removing,
                        role = Role.Button,
                        onClick = onEdit,
                    )
                    .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = entry.tag,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOverride) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xxs),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.prompt_lexicon_custom_override_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                if (secondaryText.isNotBlank()) {
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.caption),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = deleteDesc }
                    .clickable(
                        enabled = !removing,
                        role = Role.Button,
                        onClick = onDeleteRequest,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (removing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.5.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CustomTagEditorDialog(
    existingCustomTags: List<CustomPromptTag>,
    editingTag: CustomPromptTag?,
    saving: Boolean,
    onSave: (originalTag: String?, tag: String, zh: String, aliasesRaw: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isEditing = editingTag != null
    var tagText by remember(editingTag) { mutableStateOf(editingTag?.tag.orEmpty()) }
    var zhText by remember(editingTag) { mutableStateOf(editingTag?.zh.orEmpty()) }
    var aliasesText by remember(editingTag) {
        mutableStateOf(editingTag?.aliases?.joinToString("，").orEmpty())
    }
    var tagError by remember(editingTag) { mutableStateOf<String?>(null) }

    val baseMatch = remember(tagText) { PromptTagCatalog.findBaseSuggestion(tagText) }
    val requiredMessage = stringResource(R.string.prompt_lexicon_custom_required)
    val duplicateMessage = stringResource(R.string.prompt_lexicon_custom_duplicate)
    val noZhFallback = stringResource(R.string.prompt_lexicon_custom_override_no_zh)

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (isEditing) {
                        R.string.prompt_lexicon_custom_edit_dialog_title
                    } else {
                        R.string.prompt_lexicon_custom_dialog_title
                    },
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = tagText,
                    onValueChange = { next ->
                        if (next.length <= MAX_CUSTOM_TAG_INPUT_CHARS) {
                            tagText = next
                            tagError = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.prompt_lexicon_custom_tag_label)) },
                    placeholder = { Text(stringResource(R.string.prompt_lexicon_custom_tag_hint)) },
                    isError = tagError != null,
                    supportingText = tagError?.let { message -> { Text(message) } },
                )

                if (baseMatch != null) {
                    val summaryParts = buildList {
                        add(baseMatch.zh.ifBlank { noZhFallback })
                        if (baseMatch.aliases.isNotEmpty()) {
                            add(baseMatch.aliases.joinToString("/"))
                        }
                    }.joinToString(" · ")
                    Surface(
                        shape = NekoShape.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.prompt_lexicon_custom_override_hint,
                                    summaryParts,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    if (baseMatch.zh.isNotBlank()) {
                                        zhText = baseMatch.zh
                                    }
                                    if (baseMatch.aliases.isNotEmpty()) {
                                        aliasesText = baseMatch.aliases.joinToString("，")
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(stringResource(R.string.prompt_lexicon_custom_fill_existing))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = zhText,
                    onValueChange = { zhText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.prompt_lexicon_custom_zh_label)) },
                    placeholder = { Text(stringResource(R.string.prompt_lexicon_custom_zh_hint)) },
                )

                OutlinedTextField(
                    value = aliasesText,
                    onValueChange = { aliasesText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 1,
                    maxLines = 2,
                    label = { Text(stringResource(R.string.prompt_lexicon_custom_aliases_label)) },
                    placeholder = {
                        Text(stringResource(R.string.prompt_lexicon_custom_aliases_hint))
                    },
                    supportingText = {
                        Text(stringResource(R.string.prompt_lexicon_custom_aliases_helper))
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = tagText.trim()
                    val duplicate = existingCustomTags.any { existing ->
                        val isSelf = editingTag?.tag?.equals(existing.tag, ignoreCase = true) == true
                        !isSelf && existing.tag.equals(trimmed, ignoreCase = true)
                    }
                    when {
                        trimmed.isBlank() -> tagError = requiredMessage
                        duplicate -> tagError = duplicateMessage
                        else -> onSave(editingTag?.tag, trimmed, zhText.trim(), aliasesText)
                    }
                },
                enabled = !saving,
            ) {
                Text(
                    stringResource(
                        if (isEditing) {
                            R.string.prompt_lexicon_custom_save_confirm
                        } else {
                            R.string.prompt_lexicon_custom_add_confirm
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !saving,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true)
@Composable
private fun CustomTagChipPreview() {
    NekoPaintTheme {
        FlowRow(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CustomTagChip(
                entry = CustomPromptTag("cat_ears", "猫耳", listOf("喵耳", "猫猫耳")),
                baseMatch = null,
                removing = false,
                onEdit = {},
                onDeleteRequest = {},
            )
            CustomTagChip(
                entry = CustomPromptTag("white thighhighs", "", listOf("长筒白丝")),
                baseMatch = PromptTagSuggestion("white thighhighs", "白色过膝袜", listOf("白丝")),
                removing = false,
                onEdit = {},
                onDeleteRequest = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CustomTagEditorDialogPreview() {
    NekoPaintTheme {
        CustomTagEditorDialog(
            existingCustomTags = emptyList(),
            editingTag = CustomPromptTag("white thighhighs", "纯白过膝袜", listOf("白丝")),
            saving = false,
            onSave = { _, _, _, _ -> },
            onDismiss = {},
        )
    }
}
