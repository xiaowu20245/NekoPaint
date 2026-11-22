package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.pluralStringResource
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
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagExpander
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

/**
 * 弹窗式提示词编辑器：本地联想、标签组展开、标签组管理。
 *
 * AI 翻译/润色入口在未配置服务时回退到本地词库或提示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptEditorDialog(
    candidate: ParameterCandidate,
    groups: List<PromptTagGroup>,
    onValueChange: (String) -> Unit,
    onSaveTagGroup: (String, List<String>) -> Unit,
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
    var managerOpen by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var newGroupValues by remember { mutableStateOf("") }
    var assistInput by remember { mutableStateOf("") }
    var assistResult by remember { mutableStateOf<String?>(null) }
    var assistFallback by remember { mutableStateOf(false) }
    var assistLoading by remember { mutableStateOf(false) }
    var assistError by remember { mutableStateOf<String?>(null) }
    var assistIsPolish by remember { mutableStateOf(false) }
    val emptyInputMessage = stringResource(R.string.prompt_editor_ai_empty_input)
    val loadingMessage = stringResource(R.string.prompt_editor_ai_loading)

    val parts = remember(value) {
        value.split(',').map { it.trim() }.filter { it.isNotBlank() }
    }
    val query = remember(value) {
        value.substringAfterLast(',', "").trim()
    }
    val groupQuery = query.removePrefix("#").trim()
    val tagSuggestions = remember(query) {
        if (query.startsWith("#")) {
            emptyList()
        } else {
            PromptTagCatalog.search(query, limit = 6)
        }
    }
    val groupSuggestions = remember(groupQuery, groups) {
        if (groupQuery.isBlank()) {
            emptyList()
        } else {
            groups.filter { it.name.contains(groupQuery, ignoreCase = true) }.take(4)
        }
    }
    val tokenCount = PromptTagExpander.estimateTokenCount(
        PromptTagExpander.expand(value, groups),
    )

    fun applyValue(next: String) {
        val normalized = normalizePromptCommas(next)
        textFieldValue = TextFieldValue(
            text = normalized,
            selection = TextRange(normalized.length),
        )
        onValueChange(normalized)
    }

    fun appendSuggestion(insert: String) {
        val lastComma = value.lastIndexOf(',')
        val prefix = if (lastComma >= 0) {
            value.substring(0, lastComma + 1) + " "
        } else {
            ""
        }
        applyValue(prefix + insert + ", ")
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
        val cleaned = normalizePromptCommas(value).trim().trimEnd(',').trim()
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
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.mdPlus),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { newValue ->
                                    val normalized = normalizePromptTextFieldValue(newValue)
                                    textFieldValue = normalized
                                    suggestionsVisible = true
                                    onValueChange(normalized.text)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .heightIn(min = 52.dp),
                                textStyle = NekoMonoSmall.copy(
                                    fontSize = NekoFontSize.label,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                maxLines = 6,
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.TopStart) {
                                        if (value.isBlank()) {
                                            Text(
                                                text = stringResource(R.string.prompt_editor_empty),
                                                style = NekoMonoSmall.copy(fontSize = NekoFontSize.label),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.xs),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.prompt_editor_token_count,
                                            tokenCount,
                                            tokenCount,
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        modifier = Modifier.padding(
                                            horizontal = 6.dp,
                                            vertical = 2.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    if (suggestionsVisible && query.isNotBlank() &&
                        (groupSuggestions.isNotEmpty() || tagSuggestions.isNotEmpty())
                    ) {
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
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.prompt_editor_suggestion_title,
                                            query,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable { suggestionsVisible = false },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "×",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                var suggestionIndex = 0
                                groupSuggestions.forEach { group ->
                                    if (suggestionIndex > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        )
                                    }
                                    SuggestionRow(
                                        primary = "#${group.name}",
                                        secondary = group.tags.joinToString(", "),
                                        highlighted = suggestionIndex == 0,
                                        onClick = { appendSuggestion("#${group.name}") },
                                    )
                                    suggestionIndex++
                                }
                                tagSuggestions.forEach { suggestion ->
                                    if (suggestionIndex > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        )
                                    }
                                    SuggestionRow(
                                        primary = suggestion.tag,
                                        secondary = suggestion.zh,
                                        highlighted = suggestionIndex == 0,
                                        onClick = { appendSuggestion(suggestion.tag) },
                                    )
                                    suggestionIndex++
                                }
                            }
                        }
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
                                            value = assistInput,
                                            onValueChange = {
                                                assistInput = it
                                                assistResult = null
                                                assistFallback = false
                                                assistError = null
                                                assistIsPolish = false
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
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
                                                label = stringResource(
                                                    R.string.prompt_editor_replace_all,
                                                ),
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
                                                label = stringResource(
                                                    R.string.prompt_editor_append,
                                                ),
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
                                    text = stringResource(
                                        R.string.prompt_editor_ai_error,
                                        message,
                                    ),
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
                                            label = stringResource(
                                                R.string.prompt_editor_ai_config,
                                            ),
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
                                    val group = groups.firstOrNull {
                                        part == "#${it.name}"
                                    }
                                    PromptPartChip(
                                        part = part,
                                        group = group,
                                        onRemove = {
                                            val next = parts.toMutableList().apply {
                                                removeAt(index)
                                            }
                                            applyValue(next.joinToString(", "))
                                            suggestionsVisible = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    PromptTagManager(
                        groups = groups,
                        newGroupName = newGroupName,
                        newGroupValues = newGroupValues,
                        onNewGroupNameChange = { newGroupName = it },
                        onNewGroupValuesChange = { newGroupValues = it },
                        onSave = { name, values ->
                            onSaveTagGroup(
                                name,
                                values.split(',').map { it.trim() }.filter { it.isNotBlank() },
                            )
                            newGroupName = ""
                            newGroupValues = ""
                        },
                        onDelete = onDeleteTagGroup,
                    )
                }
            }
        }
    }
}
