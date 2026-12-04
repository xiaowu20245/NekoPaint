package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraAction
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraEditor
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraEditorNote
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraEntry
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraSection

@Composable
internal fun LoraEditorCard(
    editor: LoraEditor,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onAction: (String, LoraAction) -> Unit,
) {
    if (editor.sections.isEmpty()) return
    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }

    val singleSection = editor.sections.singleOrNull()
    // 只要整个工作流里恰好只有 1 个支持添加的 LoRA 堆，就统一在顶栏合并成 [↻ | +] 胶囊。
    val singleAddableSection = editor.sections.singleOrNull { it.canAdd }
    val hasStandardChain = editor.sections.any { it.note == LoraEditorNote.STANDARD_CHAIN }
    val openPicker: (PickerTarget) -> Unit = { target ->
        // 打开选择器时顺手刷新一次，避免停留在详情页期间新增的 LoRA 看不到。
        onRefresh()
        pickerTarget = target
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        // 顶栏刷新/添加按钮自带上下 8dp 透明热区，这里收敛纵向留白，使单/多段落视觉间距都保持紧凑对称。
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = singleSection?.title
                                ?: stringResource(R.string.workflow_lora_title),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        singleSection?.let { section ->
                            LoraNodeBadge(nodeId = section.nodeId)
                        }
                        val total = editor.sections.sumOf { it.entries.size }
                        Surface(
                            shape = NekoShape.pill,
                            color = if (total > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (total > 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.workflow_lora_count, total),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (singleAddableSection != null) {
                        LoraHeaderActionPill(
                            refreshing = refreshing,
                            onRefresh = onRefresh,
                            onAdd = { openPicker(PickerTarget.Add(singleAddableSection.id)) },
                        )
                    } else {
                        LoraRefreshButton(
                            refreshing = refreshing,
                            onClick = onRefresh,
                        )
                    }
                }
                // 正常在线状态不占额头高度（弹窗内仍可见）；仅在刷新中、缓存或异常时提示。
                if (refreshing || (editor.optionsSource != null && editor.optionsSource != "NETWORK")) {
                    Box(modifier = Modifier.padding(bottom = 6.dp)) {
                        LoraSourceIndicator(
                            optionsSource = editor.optionsSource,
                            refreshing = refreshing,
                        )
                    }
                }
            }
            editor.sections.forEachIndexed { index, section ->
                if (singleSection == null) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = if (index > 0) {
                            Modifier.padding(top = 10.dp)
                        } else {
                            Modifier
                        },
                    )
                }
                LoraSectionEditor(
                    editor = editor,
                    section = section,
                    showHeader = singleSection == null,
                    showAddInHeader = singleAddableSection == null && section.canAdd,
                    onAction = onAction,
                    onPick = openPicker,
                )
            }
            if (hasStandardChain) {
                Text(
                    text = stringResource(R.string.workflow_lora_standard_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
    }

    pickerTarget?.let { target ->
        val selectedFiles = remember(editor.sections, target.sectionId) {
            editor.sections
                .firstOrNull { it.id == target.sectionId }
                ?.entries
                ?.mapTo(mutableSetOf()) { it.file }
                .orEmpty()
        }
        LoraPickerDialog(
            title = stringResource(R.string.workflow_lora_pick_title),
            options = editor.options,
            selectedFiles = selectedFiles,
            optionsSource = editor.optionsSource,
            refreshing = refreshing,
            onRefresh = onRefresh,
            initialQuery = "",
            onDismiss = { pickerTarget = null },
            onPick = { file ->
                when (target) {
                    is PickerTarget.Add -> onAction(target.sectionId, LoraAction.Add(file))
                    is PickerTarget.Rename ->
                        onAction(target.sectionId, LoraAction.Rename(target.rowId, file))
                }
                pickerTarget = null
            },
        )
    }
}

@Composable
internal fun LoraRefreshButton(
    refreshing: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = !refreshing,
    ) {
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = stringResource(R.string.workflow_lora_refresh),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LoraNodeBadge(nodeId: String) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.xs),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = "#$nodeId",
            style = NekoMonoSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun LoraHeaderActionPill(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
) {
    val refreshInteraction = remember { MutableInteractionSource() }
    val addInteraction = remember { MutableInteractionSource() }
    val refreshDesc = stringResource(R.string.workflow_lora_refresh)
    val addDesc = stringResource(R.string.workflow_lora_add)

    // 刷新与添加合并为一个一体式双按钮胶囊；外层保证 48dp 高度热区，内层 32dp 视觉胶囊。
    Box(
        modifier = Modifier.height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.height(32.dp),
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(40.dp)
                        .indication(
                            interactionSource = refreshInteraction,
                            indication = ripple(bounded = true),
                        )
                        .clickable(
                            enabled = !refreshing,
                            interactionSource = refreshInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = refreshDesc,
                            onClick = onRefresh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = refreshDesc,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(40.dp)
                        .indication(
                            interactionSource = addInteraction,
                            indication = ripple(bounded = true),
                        )
                        .clickable(
                            interactionSource = addInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = addDesc,
                            onClick = onAdd,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = addDesc,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoraAddHeaderButton(
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val addDesc = stringResource(R.string.workflow_lora_add)
    // 外层保持 48dp 无障碍触控热区，内层为 32dp 柔和雾蓝圆形 `+` 图标按钮，与刷新图标节奏一致。
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = addDesc,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(32.dp)
                .clip(NekoShape.pill)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                ),
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = addDesc,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LoraSectionEditor(
    editor: LoraEditor,
    section: LoraSection,
    showHeader: Boolean,
    showAddInHeader: Boolean,
    onAction: (String, LoraAction) -> Unit,
    onPick: (PickerTarget) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 2.dp,
                        vertical = if (showAddInHeader) 0.dp else 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LoraNodeBadge(nodeId = section.nodeId)
                }
                if (showAddInHeader) {
                    LoraAddHeaderButton(
                        onClick = { onPick(PickerTarget.Add(section.id)) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (section.entries.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(NekoRadius.md))
                        .then(
                            if (section.canAdd) {
                                Modifier.clickable { onPick(PickerTarget.Add(section.id)) }
                            } else {
                                Modifier
                            },
                        ),
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Text(
                        text = stringResource(R.string.workflow_lora_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    )
                }
            }

            section.entries.forEachIndexed { index, entry ->
                key(entry.rowId) {
                    LoraEntryRow(
                        section = section,
                        entry = entry,
                        knownOptions = editor.options,
                        canMoveUp = section.canReorder && index > 0,
                        canMoveDown = section.canReorder && index < section.entries.lastIndex,
                        onRename = {
                            onPick(PickerTarget.Rename(section.id, entry.rowId))
                        },
                        onRemove = {
                            onAction(section.id, LoraAction.Remove(entry.rowId))
                        },
                        onMove = { delta ->
                            onAction(section.id, LoraAction.Move(entry.rowId, delta))
                        },
                        onModelStrength = { value ->
                            onAction(section.id, LoraAction.ModelStrength(entry.rowId, value))
                        },
                        onClipStrength = { value ->
                            onAction(section.id, LoraAction.ClipStrength(entry.rowId, value))
                        },
                    )
                }
            }

            if (section.note == LoraEditorNote.NO_EMPTY_SLOT) {
                Text(
                    text = stringResource(R.string.workflow_lora_no_empty_slot),
                    style = MaterialTheme.typography.labelSmall,
                    color = NekoTheme.colors.warning,
                )
            }
        }
    }
}

@Composable
private fun LoraEntryRow(
    section: LoraSection,
    entry: LoraEntry,
    knownOptions: List<String>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
    onModelStrength: (String) -> Unit,
    onClipStrength: (String) -> Unit,
) {
    val missing = knownOptions.isNotEmpty() && entry.file !in knownOptions
    val displayName = entry.file.displayName()
    val stem = displayName.substringBeforeLast('.', displayName)
    val folder = entry.file.folderName()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (missing) {
            BorderStroke(1.dp, NekoTheme.colors.warning.copy(alpha = 0.6f))
        } else {
            null
        },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val renameInteraction = remember { MutableInteractionSource() }
                // 外层保持 48dp 触控热区，内层按内容紧凑高度垂直居中，避免单行名称底部留白。
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = renameInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onRename,
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(NekoRadius.smPlus))
                            .indication(
                                interactionSource = renameInteraction,
                                indication = ripple(bounded = true),
                            ),
                        shape = RoundedCornerShape(NekoRadius.smPlus),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stem,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (folder.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.xs),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ) {
                                    Text(
                                        text = folder,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (section.canReorder) {
                    IconButton(
                        onClick = { onMove(-1) },
                        enabled = canMoveUp,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.workflow_lora_move_up),
                        )
                    }
                    IconButton(
                        onClick = { onMove(1) },
                        enabled = canMoveDown,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.workflow_lora_move_down),
                        )
                    }
                }
                if (section.canRemove) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.workflow_lora_remove),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (missing) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(NekoRadius.sm),
                    color = NekoTheme.colors.warningContainer,
                    contentColor = NekoTheme.colors.onWarningContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = NekoTheme.colors.warning,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.workflow_lora_missing),
                            style = MaterialTheme.typography.labelSmall,
                            color = NekoTheme.colors.onWarningContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoraStrengthField(
                    value = entry.modelStrength,
                    label = stringResource(R.string.workflow_lora_model_strength),
                    onValueChange = onModelStrength,
                    modifier = Modifier.weight(1f),
                )
                if (section.supportsClipStrength && entry.clipStrength != null) {
                    LoraStrengthField(
                        value = entry.clipStrength,
                        label = stringResource(R.string.workflow_lora_clip_strength),
                        onValueChange = onClipStrength,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoraStrengthField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        val current = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        val target = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        if (current == null || target == null || current != target) {
            text = value
        }
    }
    val parsed = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val isInvalid = parsed == null
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            val trimmed = next.trim()
            if (trimmed.toDoubleOrNull()?.isFinite() == true) {
                onValueChange(trimmed)
            }
        },
        modifier = modifier,
        singleLine = true,
        shape = workflowFieldShape(),
        colors = workflowFieldColors(),
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = workflowNumericTextStyle(),
        isError = isInvalid,
        supportingText = if (isInvalid) {
            { Text(stringResource(R.string.workflow_invalid_float)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingIcon = {
            NumericPresetDropdown(
                presets = LORA_STRENGTH_PRESETS,
                onSelect = { preset ->
                    text = preset
                    onValueChange(preset)
                },
            )
        },
    )
}

private val LORA_STRENGTH_PRESETS = listOf("0.4", "0.6", "0.8", "1.0", "1.2")

private sealed interface PickerTarget {
    val sectionId: String
    data class Add(override val sectionId: String) : PickerTarget
    data class Rename(override val sectionId: String, val rowId: String) : PickerTarget
}

internal fun loraSourceRes(source: String): Int = when (source) {
    "NETWORK" -> R.string.workflow_lora_source_network
    "CACHE" -> R.string.workflow_lora_source_cache
    "UNSUPPORTED" -> R.string.workflow_lora_source_unsupported
    else -> R.string.workflow_lora_source_error
}

internal fun String.displayName(): String =
    replace('\\', '/').substringAfterLast('/').ifBlank { this }

internal fun String.folderName(): String {
    val normalized = replace('\\', '/')
    val index = normalized.lastIndexOf('/')
    return if (index > 0) normalized.substring(0, index) else ""
}

@Preview(showBackground = true)
@Composable
private fun LoraEditorCardPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        LoraEditorCard(
            editor = LoraEditor(
                sections = listOf(
                    LoraSection(
                        id = "weilin:10",
                        nodeId = "10",
                        title = "LoRA 堆",
                        adapterId = "weilin-stack",
                        entries = listOf(
                            LoraEntry("0", "Anima\\anima-highres-aesthetic-boost.safetensors", "0.8", "0.8"),
                        ),
                        canAdd = true,
                        canRemove = true,
                        canReorder = true,
                        supportsClipStrength = true,
                    ),
                ),
                options = listOf("Anima\\anima-highres-aesthetic-boost.safetensors"),
                optionsSource = "NETWORK",
            ),
            onAction = { _, _ -> },
        )
    }
}
