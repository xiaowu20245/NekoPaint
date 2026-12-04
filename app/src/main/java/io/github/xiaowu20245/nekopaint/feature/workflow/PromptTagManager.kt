package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog

private enum class TagManagerTab {
    LIST,
    FORM,
}

@Composable
internal fun PromptTagManager(
    groups: List<PromptTagGroup>,
    currentPromptParts: List<String>,
    onSave: (
        editingId: String?,
        name: String,
        tags: List<String>,
        replacePickedTags: List<String>?,
        renamedFrom: String?,
    ) -> Unit,
    onInsertGroup: (PromptTagGroup) -> Unit,
    onDelete: (String) -> Unit,
) {
    var activeTab by rememberSaveable {
        mutableStateOf(if (groups.isNotEmpty()) TagManagerTab.LIST else TagManagerTab.FORM)
    }
    var editingGroup by remember { mutableStateOf<PromptTagGroup?>(null) }
    var formResetNonce by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var deletingGroup by remember { mutableStateOf<PromptTagGroup?>(null) }

    val filteredGroups = remember(groups, searchQuery) {
        filterTagGroups(groups, searchQuery)
    }

    TagManagerTabBar(
        activeTab = activeTab,
        groupCount = groups.size,
        isEditing = editingGroup != null,
        onSelectTab = { next ->
            if (next == TagManagerTab.LIST) {
                editingGroup = null
            }
            activeTab = next
        },
    )

    if (activeTab == TagManagerTab.LIST) {
        if (groups.size >= 6) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.prompt_editor_group_search_hint)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.prompt_editor_group_search_clear),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }

        if (groups.isEmpty()) {
            Text(
                text = stringResource(R.string.prompt_editor_group_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (filteredGroups.isEmpty()) {
            Text(
                text = stringResource(R.string.prompt_editor_group_search_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredGroups.forEach { group ->
                    PromptTagGroupCard(
                        group = group,
                        onInsert = { onInsertGroup(group) },
                        onEdit = {
                            editingGroup = group
                            formResetNonce++
                            activeTab = TagManagerTab.FORM
                        },
                        onDeleteRequest = { deletingGroup = group },
                    )
                }
            }
        }

        FilledTonalButton(
            onClick = {
                editingGroup = null
                formResetNonce++
                activeTab = TagManagerTab.FORM
            },
            shape = NekoShape.pill,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.prompt_editor_group_tab_create),
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    } else {
        PromptTagGroupFormContent(
            groups = groups,
            currentPromptParts = currentPromptParts,
            editingGroup = editingGroup,
            resetNonce = formResetNonce,
            onSave = { editingId, name, tags, replacePicked, renamedFrom ->
                onSave(editingId, name, tags, replacePicked, renamedFrom)
                editingGroup = null
                formResetNonce++
                activeTab = TagManagerTab.LIST
            },
            onCancel = if (editingGroup != null || groups.isNotEmpty()) {
                {
                    editingGroup = null
                    formResetNonce++
                    activeTab = TagManagerTab.LIST
                }
            } else {
                null
            },
        )
    }

    deletingGroup?.let { target ->
        NekoConfirmDialog(
            title = stringResource(R.string.prompt_editor_group_delete_title),
            message = stringResource(R.string.prompt_editor_group_delete_message, target.name),
            confirmLabel = stringResource(R.string.prompt_editor_group_delete),
            onConfirm = {
                if (editingGroup?.id == target.id) {
                    editingGroup = null
                    formResetNonce++
                }
                onDelete(target.id)
                deletingGroup = null
            },
            onDismiss = { deletingGroup = null },
        )
    }
}

@Composable
private fun TagManagerTabBar(
    activeTab: TagManagerTab,
    groupCount: Int,
    isEditing: Boolean,
    onSelectTab: (TagManagerTab) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TagManagerTabChip(
                label = stringResource(R.string.prompt_editor_group_tab_list, groupCount),
                selected = activeTab == TagManagerTab.LIST,
                onClick = { onSelectTab(TagManagerTab.LIST) },
                modifier = Modifier.weight(1f),
            )
            TagManagerTabChip(
                label = stringResource(
                    if (isEditing) {
                        R.string.prompt_editor_group_tab_edit
                    } else {
                        R.string.prompt_editor_group_tab_create
                    },
                ),
                selected = activeTab == TagManagerTab.FORM,
                onClick = { onSelectTab(TagManagerTab.FORM) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TagManagerTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.sm),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(NekoRadius.sm))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptTagGroupFormContent(
    groups: List<PromptTagGroup>,
    currentPromptParts: List<String>,
    editingGroup: PromptTagGroup?,
    resetNonce: Int = 0,
    onSave: (
        editingId: String?,
        name: String,
        tags: List<String>,
        replacePickedTags: List<String>?,
        renamedFrom: String?,
    ) -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val editingId = editingGroup?.id
    val originalName = editingGroup?.name
    var groupName by remember(editingId, resetNonce) {
        mutableStateOf(editingGroup?.name.orEmpty())
    }
    var valuesField by remember(editingId, resetNonce) {
        val initial = editingGroup?.tags?.joinToString(", ").orEmpty()
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    var suggestionsVisible by remember(editingId, resetNonce) { mutableStateOf(false) }
    var pickedFromPrompt by remember(editingId, resetNonce) { mutableStateOf<List<String>>(emptyList()) }
    var replaceInPrompt by remember(editingId, resetNonce) { mutableStateOf(false) }

    val cleanName = normalizeTagGroupName(groupName)
    val nameValidation = remember(groupName, groups, editingId) {
        validateTagGroupName(groupName, groups, editingId)
    }
    val parsedTags = remember(valuesField.text) {
        parseTagGroupTags(valuesField.text)
    }
    val selectableParts = remember(currentPromptParts, groups) {
        extractSelectablePromptTags(currentPromptParts, groups)
    }
    val cursorSegment = remember(valuesField.text, valuesField.selection) {
        extractCursorSegment(valuesField.text, valuesField.selection)
    }
    val query = cursorSegment?.query.orEmpty()
    val externalLexiconCount = PromptTagCatalog.externalCount
    val suggestionItems = remember(query, externalLexiconCount) {
        if (query.isBlank() || query.startsWith("#")) {
            emptyList()
        } else {
            PromptTagCatalog.searchAll(query).map { suggestion ->
                PromptSuggestionItem(
                    key = "group-tag:${suggestion.tag}",
                    primary = suggestion.tag,
                    secondary = formatSuggestionSecondary(suggestion, query),
                    insertValue = suggestion.tag,
                )
            }
        }
    }

    fun updateValuesFromList(tags: List<String>) {
        val text = tags.joinToString(", ")
        valuesField = TextFieldValue(text = text, selection = TextRange(text.length))
        suggestionsVisible = false
    }

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (editingId != null) Icons.Outlined.Edit else Icons.Outlined.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(
                        if (editingId != null) {
                            R.string.prompt_editor_group_edit_title
                        } else {
                            R.string.prompt_editor_create_group
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    shape = RoundedCornerShape(NekoRadius.xs),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.prompt_editor_group_global_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (onCancel != null) {
                    TextButton(onClick = onCancel) {
                        Text(
                            text = stringResource(
                                if (editingId != null) {
                                    R.string.prompt_editor_group_cancel_edit
                                } else {
                                    R.string.action_cancel
                                },
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it.removePrefix("#") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                prefix = { Text(text = "#") },
                isError = nameValidation == TagGroupNameValidation.CONTAINS_COMMA ||
                    nameValidation == TagGroupNameValidation.DUPLICATE_CONFLICT,
                placeholder = { Text(stringResource(R.string.prompt_editor_group_name_hint)) },
                supportingText = when (nameValidation) {
                    TagGroupNameValidation.CONTAINS_COMMA -> {
                        { Text(stringResource(R.string.prompt_editor_group_name_comma_error)) }
                    }
                    TagGroupNameValidation.DUPLICATE_CONFLICT -> {
                        { Text(stringResource(R.string.prompt_editor_group_name_duplicate_error)) }
                    }
                    TagGroupNameValidation.WILL_OVERWRITE -> {
                        {
                            Text(
                                text = stringResource(R.string.prompt_editor_group_name_overwrite_hint),
                                color = NekoTheme.colors.warning,
                            )
                        }
                    }
                    else -> null
                },
            )

            if (editingId == null && selectableParts.isNotEmpty()) {
                QuickPickPromptSection(
                    selectableParts = selectableParts,
                    pickedTags = pickedFromPrompt,
                    groupName = cleanName,
                    replaceInPrompt = replaceInPrompt,
                    onToggleTag = { tag ->
                        val nextPicked = if (tag in pickedFromPrompt) {
                            pickedFromPrompt - tag
                        } else {
                            pickedFromPrompt + tag
                        }
                        val nextValues = if (tag in pickedFromPrompt) {
                            parsedTags.filterNot { it == tag }
                        } else if (tag in parsedTags) {
                            parsedTags
                        } else {
                            parsedTags + tag
                        }
                        pickedFromPrompt = nextPicked
                        if (nextPicked.isEmpty()) replaceInPrompt = false
                        updateValuesFromList(nextValues)
                    },
                    onPickAll = {
                        val added = selectableParts.filterNot { it in parsedTags }
                        pickedFromPrompt = selectableParts
                        updateValuesFromList(parsedTags + added)
                    },
                    onClearPicked = {
                        val pickedSet = pickedFromPrompt.toHashSet()
                        pickedFromPrompt = emptyList()
                        replaceInPrompt = false
                        updateValuesFromList(parsedTags.filterNot { it in pickedSet })
                    },
                    onReplaceChange = { replaceInPrompt = it },
                )
            }

            OutlinedTextField(
                value = valuesField,
                onValueChange = { incoming ->
                    val normalized = normalizePromptTextFieldValue(incoming)
                    val changed = normalized.text != valuesField.text
                    valuesField = normalized
                    if (changed) {
                        suggestionsVisible = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 5,
                textStyle = NekoMonoSmall.copy(fontSize = NekoFontSize.label),
                placeholder = { Text(stringResource(R.string.prompt_editor_group_values_hint)) },
            )

            if (suggestionsVisible && query.isNotBlank() && suggestionItems.isNotEmpty()) {
                PromptSuggestionPanel(
                    query = query,
                    items = suggestionItems,
                    onSelect = { item ->
                        val replaced = cursorSegment?.let { seg ->
                            replaceCursorSegment(valuesField.text, seg, item.insertValue)
                        }
                        if (replaced != null) {
                            valuesField = replaced
                        } else {
                            val next = (parsedTags + item.insertValue).joinToString(", ") + ", "
                            valuesField = TextFieldValue(next, TextRange(next.length))
                        }
                        suggestionsVisible = false
                    },
                    onDismiss = { suggestionsVisible = false },
                )
            }

            if (parsedTags.isNotEmpty()) {
                val previewScroll = rememberScrollState()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.prompt_editor_group_preview_count, parsedTags.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 112.dp)
                            .scrollStateVerticalScrollbar(
                                state = previewScroll,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            )
                            .verticalScroll(previewScroll)
                            .padding(end = 6.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            parsedTags.forEachIndexed { index, rawTag ->
                                GroupPreviewChip(
                                    rawTag = rawTag,
                                    onRemove = {
                                        val updated = parsedTags.toMutableList().apply { removeAt(index) }
                                        pickedFromPrompt = pickedFromPrompt.filter { it in updated }
                                        if (pickedFromPrompt.isEmpty()) replaceInPrompt = false
                                        updateValuesFromList(updated)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            val canSave = (nameValidation == TagGroupNameValidation.VALID ||
                nameValidation == TagGroupNameValidation.WILL_OVERWRITE) &&
                parsedTags.isNotEmpty()
            Button(
                onClick = {
                    val toReplace = if (editingId == null && replaceInPrompt && pickedFromPrompt.isNotEmpty()) {
                        pickedFromPrompt
                    } else {
                        null
                    }
                    onSave(editingId, cleanName, parsedTags, toReplace, originalName)
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        when {
                            editingId != null -> R.string.prompt_editor_group_save_changes
                            nameValidation == TagGroupNameValidation.WILL_OVERWRITE ->
                                R.string.prompt_editor_group_save_overwrite
                            else -> R.string.prompt_editor_group_save
                        },
                    ),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptTagManagerPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PromptTagManager(
                groups = listOf(
                    PromptTagGroup(
                        id = "1",
                        name = "起手画质",
                        tags = listOf("masterpiece", "best quality", "very aesthetic", "absurdres", "1girl", "solo", "fox ears"),
                    ),
                ),
                currentPromptParts = listOf("1girl", "silver hair", "(fox ears:1.2)"),
                onSave = { _, _, _, _, _ -> },
                onInsertGroup = {},
                onDelete = {},
            )
        }
    }
}
