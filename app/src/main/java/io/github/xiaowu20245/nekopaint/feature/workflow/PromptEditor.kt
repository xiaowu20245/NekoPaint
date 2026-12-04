package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartWeightCodec
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagExpander
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

/**
 * 弹窗式提示词编辑器：本地联想、标签组展开、标签组管理。
 *
 * AI 翻译/润色入口在未配置服务时回退到本地词库或提示。
 */
@Composable
internal fun PromptEditorDialog(
    candidate: ParameterCandidate,
    groups: List<PromptTagGroup>,
    onValueChange: (String) -> Unit,
    onSaveTagGroup: (editingId: String?, name: String, tags: List<String>) -> Unit,
    onDeleteTagGroup: (String) -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as NekoPaintApplication
    val assistantViewModel: PromptAssistantViewModel = viewModel(
        factory = PromptAssistantViewModel.factory(app.container),
    )
    val assistantConfig by assistantViewModel.config.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var textFieldValue by remember(candidate.id) {
        mutableStateOf(
            TextFieldValue(
                text = candidate.value,
                selection = TextRange(candidate.value.length),
            ),
        )
    }
    val value = textFieldValue.text
    var suggestionsVisible by remember { mutableStateOf(false) }
    var assistSuggestionsVisible by remember { mutableStateOf(false) }
    var managerOpen by remember { mutableStateOf(false) }
    var editingPartIndex by remember { mutableStateOf<Int?>(null) }
    var assistInputValue by remember { mutableStateOf(TextFieldValue("")) }
    val assistInput = assistInputValue.text
    var assistResult by remember { mutableStateOf<String?>(null) }
    var assistFallback by remember { mutableStateOf(false) }
    var assistLoading by remember { mutableStateOf(false) }
    var assistError by remember { mutableStateOf<String?>(null) }
    var assistIsPolish by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var clearConfirmOpen by remember { mutableStateOf(false) }
    val emptyInputMessage = stringResource(R.string.prompt_editor_ai_empty_input)
    val loadingMessage = stringResource(R.string.prompt_editor_ai_loading)

    val parts = remember(value) {
        PromptPartWeightCodec.splitPromptParts(value)
    }
    val cursorSegment = remember(textFieldValue.text, textFieldValue.selection) {
        extractCursorSegment(textFieldValue.text, textFieldValue.selection)
    }
    val query = cursorSegment?.query.orEmpty()
    val groupQuery = query.removePrefix("#").trim()
    val externalLexiconCount = PromptTagCatalog.externalCount
    val tagSuggestions = remember(query, externalLexiconCount) {
        if (query.startsWith("#")) {
            emptyList()
        } else {
            PromptTagCatalog.searchAll(query)
        }
    }
    val groupSuggestions = remember(groupQuery, groups) {
        if (groupQuery.isBlank()) {
            emptyList()
        } else {
            val matched = groups.filter { it.name.contains(groupQuery, ignoreCase = true) }
            val (exact, rest) = matched.partition { it.name.equals(groupQuery, ignoreCase = true) }
            val (prefix, contains) = rest.partition { it.name.startsWith(groupQuery, ignoreCase = true) }
            exact + prefix + contains
        }
    }
    val suggestionItems = remember(groupSuggestions, tagSuggestions, query) {
        buildList(groupSuggestions.size + tagSuggestions.size) {
            groupSuggestions.forEach { group ->
                add(
                    PromptSuggestionItem(
                        key = "group:${group.id}",
                        primary = "#${group.name}",
                        secondary = group.tags.joinToString(", "),
                        insertValue = "#${group.name}",
                    ),
                )
            }
            tagSuggestions.forEach { suggestion ->
                add(
                    PromptSuggestionItem(
                        key = "tag:${suggestion.tag}",
                        primary = suggestion.tag,
                        secondary = formatSuggestionSecondary(suggestion, query),
                        insertValue = suggestion.tag,
                    ),
                )
            }
        }
    }
    val assistCursorSegment = remember(assistInputValue.text, assistInputValue.selection) {
        extractCursorSegment(assistInputValue.text, assistInputValue.selection)
    }
    val assistQuery = assistCursorSegment?.query.orEmpty()
    val assistSuggestionItems = remember(assistQuery, externalLexiconCount) {
        PromptTagCatalog.searchAll(assistQuery).map { suggestion ->
            PromptSuggestionItem(
                key = "assist:${suggestion.tag}",
                primary = suggestion.tag,
                secondary = formatSuggestionSecondary(suggestion, assistQuery),
                insertValue = suggestion.tag,
            )
        }
    }
    val tokenCount = PromptTagExpander.estimateTokenCount(
        PromptTagExpander.expand(value, groups),
    )

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1600)
            copiedFeedback = false
        }
    }

    fun applyValue(next: String) {
        val normalized = normalizePromptCommas(next)
        textFieldValue = TextFieldValue(
            text = normalized,
            selection = TextRange(normalized.length),
        )
        copiedFeedback = false
        onValueChange(normalized)
    }

    fun appendSuggestion(insert: String) {
        val segment = cursorSegment
        if (segment != null) {
            val replaced = replaceCursorSegment(value, segment, insert)
            textFieldValue = replaced
            onValueChange(replaced.text)
        } else {
            val lastComma = value.lastIndexOf(',')
            val prefix = if (lastComma >= 0) {
                value.substring(0, lastComma + 1) + " "
            } else {
                ""
            }
            applyValue(prefix + insert + ", ")
        }
        suggestionsVisible = false
    }

    fun appendWhole(insert: String) {
        val base = value.trim().trimEnd(',')
        applyValue(if (base.isBlank()) insert else "$base, $insert")
        suggestionsVisible = false
    }

    fun handleAssistResult(result: PromptAssistResult, polish: Boolean) {
        when (result) {
            is PromptAssistResult.Success -> {
                assistResult = result.text
                assistIsPolish = polish
                assistFallback = false
                assistError = null
            }
            PromptAssistResult.NotConfigured -> {
                assistResult = null
                assistFallback = true
                assistIsPolish = false
            }
            is PromptAssistResult.Failed -> {
                assistResult = null
                assistFallback = false
                assistIsPolish = false
                assistError = result.message
            }
        }
    }

    fun requestTranslate() {
        assistSuggestionsVisible = false
        val input = assistInput.trim()
        if (input.isBlank()) {
            assistError = emptyInputMessage
            return
        }
        assistError = null
        val local = PromptTagCatalog.translateChinese(input)
        if (local != null) {
            assistResult = local
            assistFallback = false
            assistIsPolish = false
            return
        }
        if (!assistantConfig.isConfigured) {
            assistResult = null
            assistFallback = true
            assistIsPolish = false
            return
        }
        scope.launch {
            assistLoading = true
            val result = assistantViewModel.translate(input)
            assistLoading = false
            handleAssistResult(result, polish = false)
        }
    }

    fun requestPolish() {
        assistSuggestionsVisible = false
        val input = assistInput.trim().ifBlank { value.trim() }
        if (input.isBlank()) {
            assistError = emptyInputMessage
            return
        }
        assistError = null
        if (!assistantConfig.isConfigured) {
            assistResult = null
            assistFallback = true
            assistIsPolish = false
            return
        }
        scope.launch {
            assistLoading = true
            val result = assistantViewModel.polish(input)
            assistLoading = false
            handleAssistResult(result, polish = true)
        }
    }

    fun finish() {
        val cleaned = cleanPromptForOutput(value)
        if (cleaned != candidate.value) {
            onValueChange(cleaned)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = { finish() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = candidate.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = "#${candidate.nodeId} · ${candidate.classType}",
                                style = NekoMonoSmall.copy(fontSize = NekoFontSize.micro),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(NekoRadius.smPlus))
                            .clickable { managerOpen = !managerOpen },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.smPlus),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (managerOpen) {
                                            R.string.prompt_editor_back_to_edit
                                        } else {
                                            R.string.prompt_editor_groups
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(NekoRadius.smPlus))
                            .clickable { finish() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.smPlus),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.prompt_editor_done),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (!managerOpen) {
                    PromptEditorInputCard(
                        textFieldValue = textFieldValue,
                        tokenCount = tokenCount,
                        copied = copiedFeedback,
                        onTextFieldValueChange = { newValue ->
                            val normalized = normalizePromptTextFieldValue(newValue)
                            val textChanged = normalized.text != value
                            textFieldValue = normalized
                            if (textChanged) {
                                suggestionsVisible = true
                                assistSuggestionsVisible = false
                                copiedFeedback = false
                                onValueChange(normalized.text)
                            }
                        },
                        onCopyClick = {
                            val cleaned = cleanPromptForOutput(value)
                            if (cleaned.isNotEmpty() && copyPromptTextToClipboard(context, cleaned)) {
                                copiedFeedback = true
                            }
                        },
                        onClearClick = {
                            if (value.isNotBlank()) {
                                clearConfirmOpen = true
                            }
                        },
                    )

                    if (suggestionsVisible && query.isNotBlank() && suggestionItems.isNotEmpty()) {
                        PromptSuggestionPanel(
                            query = query,
                            items = suggestionItems,
                            onSelect = { item -> appendSuggestion(item.insertValue) },
                            onDismiss = { suggestionsVisible = false },
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(NekoRadius.md),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.smPlus),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (assistInput.isBlank()) {
                                            Text(
                                                text = stringResource(
                                                    R.string.prompt_editor_translate_placeholder,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        BasicTextField(
                                            value = assistInputValue,
                                            onValueChange = { newValue ->
                                                val textChanged = newValue.text != assistInput
                                                assistInputValue = newValue
                                                if (textChanged) {
                                                    assistSuggestionsVisible = true
                                                    suggestionsVisible = false
                                                    assistResult = null
                                                    assistFallback = false
                                                    assistError = null
                                                    assistIsPolish = false
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                            ),
                                        )
                                    }
                                }
                                CompactActionButton(
                                    label = stringResource(R.string.prompt_editor_translate),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    enabled = !assistLoading,
                                    onClick = { requestTranslate() },
                                )
                                CompactActionButton(
                                    label = stringResource(R.string.prompt_editor_polish),
                                    icon = NekoIcons.Sparkles,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    enabled = !assistLoading,
                                    onClick = { requestPolish() },
                                )
                            }
                            if (assistSuggestionsVisible &&
                                assistQuery.isNotBlank() &&
                                assistSuggestionItems.isNotEmpty()
                            ) {
                                PromptSuggestionPanel(
                                    query = assistQuery,
                                    items = assistSuggestionItems,
                                    titleRes = R.string.prompt_editor_assist_suggestion_title,
                                    onSelect = { item ->
                                        appendWhole(item.insertValue)
                                        assistInputValue = assistCursorSegment?.let { seg ->
                                            removeCursorSegment(assistInput, seg)
                                        } ?: TextFieldValue("")
                                        assistSuggestionsVisible = false
                                        assistFallback = false
                                        assistError = null
                                    },
                                    onDismiss = { assistSuggestionsVisible = false },
                                )
                            }
                            if (assistLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Text(
                                        text = loadingMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            assistResult?.let { result ->
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.sm),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (assistIsPolish) {
                                                stringResource(
                                                    R.string.prompt_editor_ai_result,
                                                    result,
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.prompt_editor_translate_result,
                                                    result,
                                                )
                                            },
                                            style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (assistIsPolish) {
                                            CompactActionButton(
                                                label = stringResource(R.string.prompt_editor_replace_all),
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                                height = 30.dp,
                                                onClick = {
                                                    applyValue(result)
                                                    assistResult = null
                                                    assistIsPolish = false
                                                },
                                            )
                                            CompactActionButton(
                                                label = stringResource(R.string.prompt_editor_append),
                                                icon = Icons.Outlined.Add,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                height = 30.dp,
                                                onClick = {
                                                    appendWhole(result)
                                                    assistResult = null
                                                    assistIsPolish = false
                                                },
                                            )
                                        } else {
                                            CompactActionButton(
                                                label = stringResource(R.string.prompt_editor_add),
                                                icon = Icons.Outlined.Add,
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                                height = 30.dp,
                                                onClick = {
                                                    appendSuggestion(result)
                                                    assistResult = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            assistError?.let { message ->
                                Text(
                                    text = stringResource(R.string.prompt_editor_ai_error, message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (assistFallback) {
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.smPlus),
                                    color = NekoTheme.colors.warningContainer,
                                    contentColor = NekoTheme.colors.onWarningContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.prompt_editor_ai_fallback),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        CompactActionButton(
                                            label = stringResource(R.string.prompt_editor_ai_config),
                                            containerColor = NekoTheme.colors.warningContainer,
                                            contentColor = NekoTheme.colors.onWarningContainer,
                                            height = 28.dp,
                                            onClick = {
                                                finish()
                                                onOpenAiSettings()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PromptSelectedPartsCard(
                        parts = parts,
                        groups = groups,
                        onLongClickPart = { index -> editingPartIndex = index },
                        onRemovePart = { index ->
                            val next = parts.toMutableList().apply { removeAt(index) }
                            applyValue(next.joinToString(", "))
                            suggestionsVisible = false
                            if (editingPartIndex == index) {
                                editingPartIndex = null
                            } else if ((editingPartIndex ?: -1) > index) {
                                editingPartIndex = editingPartIndex?.minus(1)
                            }
                        },
                    )
                } else {
                    PromptTagManager(
                        groups = groups,
                        currentPromptParts = parts,
                        onSave = { editingId, name, tags, replacePicked, renamedFrom ->
                            onSaveTagGroup(editingId, name, tags)
                            if (renamedFrom != null && !renamedFrom.equals(name, ignoreCase = false)) {
                                applyValue(renameGroupReferenceInPrompt(value, renamedFrom, name))
                            } else if (!replacePicked.isNullOrEmpty()) {
                                applyValue(replacePromptPartsWithGroup(parts, replacePicked, name))
                            }
                        },
                        onInsertGroup = { group ->
                            appendWhole("#${group.name}")
                            managerOpen = false
                        },
                        onDelete = onDeleteTagGroup,
                    )
                }
            }
        }
    }

    val activeEditIndex = editingPartIndex
    val editingPart = activeEditIndex?.let { parts.getOrNull(it) }
    if (activeEditIndex != null && editingPart != null) {
        val editingGroup = groups.firstOrNull { editingPart == "#${it.name}" }
        PromptPartActionDialog(
            part = editingPart,
            group = editingGroup,
            index = activeEditIndex,
            totalCount = parts.size,
            onApplyPart = { updated ->
                val next = parts.toMutableList().apply { this[activeEditIndex] = updated }
                applyValue(next.joinToString(", "))
                suggestionsVisible = false
                editingPartIndex = null
            },
            onMove = { delta ->
                val target = activeEditIndex + delta
                if (target in parts.indices) {
                    val moved = PromptPartWeightCodec.movePart(parts, activeEditIndex, delta)
                    applyValue(moved.joinToString(", "))
                    suggestionsVisible = false
                    editingPartIndex = target
                }
            },
            onExpandGroup = { group ->
                val expanded = PromptPartWeightCodec.expandGroupPart(parts, activeEditIndex, group)
                applyValue(expanded.joinToString(", "))
                suggestionsVisible = false
                editingPartIndex = null
            },
            onDelete = {
                val next = parts.toMutableList().apply { removeAt(activeEditIndex) }
                applyValue(next.joinToString(", "))
                suggestionsVisible = false
                editingPartIndex = null
            },
            onDismiss = { editingPartIndex = null },
        )
    }

    if (clearConfirmOpen) {
        NekoConfirmDialog(
            title = stringResource(R.string.prompt_editor_clear_confirm_title),
            message = stringResource(R.string.prompt_editor_clear_confirm_message),
            confirmLabel = stringResource(R.string.prompt_editor_clear_confirm_action),
            onConfirm = {
                clearConfirmOpen = false
                applyValue("")
                suggestionsVisible = false
                editingPartIndex = null
            },
            onDismiss = { clearConfirmOpen = false },
        )
    }
}
