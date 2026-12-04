package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.window.Dialog
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartSpecialKind
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartWeightCodec
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import kotlin.math.abs

/**
 * 长按已选提示词/标签组芯片弹出的快捷调整弹窗：
 * 支持权重调节（步进与常用档位）、单条文本编辑、位置前后移动、删除与标签组就地展开。
 */
@Composable
internal fun PromptPartActionDialog(
    part: String,
    group: PromptTagGroup?,
    index: Int,
    totalCount: Int,
    onApplyPart: (String) -> Unit,
    onMove: (Int) -> Unit,
    onExpandGroup: (PromptTagGroup) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            if (group != null) {
                PromptGroupPartActionContent(
                    group = group,
                    index = index,
                    totalCount = totalCount,
                    onMove = onMove,
                    onExpandGroup = { onExpandGroup(group) },
                    onDelete = onDelete,
                    onDismiss = onDismiss,
                )
            } else {
                val parsed = remember(part) { PromptPartWeightCodec.parsePart(part) }
                val special = remember(parsed.text) { PromptPartWeightCodec.classifyPart(parsed.text) }
                if (special is PromptPartSpecialKind.InlineLora) {
                    PromptInlineLoraActionContent(
                        part = part,
                        lora = special,
                        index = index,
                        totalCount = totalCount,
                        onApplyPart = onApplyPart,
                        onMove = onMove,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                    )
                } else {
                    PromptTagPartActionContent(
                        part = part,
                        parsedText = parsed.text,
                        parsedWeight = parsed.weight,
                        index = index,
                        totalCount = totalCount,
                        onApplyPart = onApplyPart,
                        onMove = onMove,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun PromptTagPartActionContent(
    part: String,
    parsedText: String,
    parsedWeight: Float,
    index: Int,
    totalCount: Int,
    onApplyPart: (String) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editText by remember(part) { mutableStateOf(parsedText) }
    var weight by remember(part) {
        mutableFloatStateOf(
            parsedWeight.coerceIn(
                PromptPartWeightCodec.MIN_WEIGHT,
                PromptPartWeightCodec.MAX_WEIGHT,
            ),
        )
    }

    val liveSpecial = remember(editText) { PromptPartWeightCodec.classifyPart(editText) }
    val subtitle = when (liveSpecial) {
        is PromptPartSpecialKind.Embedding -> stringResource(R.string.prompt_editor_special_embedding)
        is PromptPartSpecialKind.Artist -> stringResource(R.string.prompt_editor_special_artist)
        is PromptPartSpecialKind.Character -> stringResource(R.string.prompt_editor_special_character)
        is PromptPartSpecialKind.DynamicChoice ->
            stringResource(R.string.prompt_editor_special_dynamic_choice, liveSpecial.optionCount)
        PromptPartSpecialKind.BreakToken -> stringResource(R.string.prompt_editor_special_break)
        is PromptPartSpecialKind.InlineLora -> stringResource(R.string.prompt_editor_special_inline_lora)
        PromptPartSpecialKind.Normal -> PromptTagCatalog.zhFor(editText)
    }
    val preview = PromptPartWeightCodec.formatPart(editText, weight)

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActionDialogHeader(
            title = stringResource(R.string.prompt_editor_part_action_title),
            subtitle = subtitle,
            preview = preview,
        )

        WeightAdjustSection(
            weight = weight,
            onWeightChange = { weight = it },
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.prompt_editor_part_text_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = editText,
                onValueChange = { editText = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.prompt_editor_part_text_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                textStyle = NekoMonoSmall.copy(fontSize = NekoFontSize.label),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        PartOrderSection(index = index, totalCount = totalCount, onMove = onMove)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.prompt_editor_part_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.prompt_editor_part_cancel))
            }
            Button(
                enabled = editText.isNotBlank(),
                onClick = {
                    val formatted = PromptPartWeightCodec.formatPart(editText, weight)
                    if (formatted.isNotEmpty()) {
                        onApplyPart(formatted)
                    }
                },
            ) {
                Text(text = stringResource(R.string.prompt_editor_part_apply))
            }
        }
    }
}

@Composable
private fun PromptInlineLoraActionContent(
    part: String,
    lora: PromptPartSpecialKind.InlineLora,
    index: Int,
    totalCount: Int,
    onApplyPart: (String) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editName by remember(part) { mutableStateOf(lora.name) }
    var weight by remember(part) {
        mutableFloatStateOf(
            lora.modelWeight.coerceIn(
                PromptPartWeightCodec.MIN_WEIGHT,
                PromptPartWeightCodec.MAX_WEIGHT,
            ),
        )
    }
    val preview = PromptPartWeightCodec.formatInlineLora(editName, weight, lora.clipWeight)

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActionDialogHeader(
            title = stringResource(R.string.prompt_editor_part_lora_title),
            subtitle = stringResource(R.string.prompt_editor_special_inline_lora),
            preview = preview,
        )

        Surface(
            shape = RoundedCornerShape(NekoRadius.smPlus),
            color = NekoTheme.colors.warningContainer,
            contentColor = NekoTheme.colors.onWarningContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.prompt_editor_part_lora_hint),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        WeightAdjustSection(
            weight = weight,
            onWeightChange = { weight = it },
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.prompt_editor_part_lora_name_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = editName,
                onValueChange = { editName = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.prompt_editor_part_lora_name_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                textStyle = NekoMonoSmall.copy(fontSize = NekoFontSize.label),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        PartOrderSection(index = index, totalCount = totalCount, onMove = onMove)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.prompt_editor_part_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.prompt_editor_part_cancel))
            }
            Button(
                enabled = editName.isNotBlank(),
                onClick = {
                    val formatted = PromptPartWeightCodec.formatInlineLora(
                        editName,
                        weight,
                        lora.clipWeight,
                    )
                    if (formatted.isNotEmpty()) {
                        onApplyPart(formatted)
                    }
                },
            ) {
                Text(text = stringResource(R.string.prompt_editor_part_apply))
            }
        }
    }
}

@Composable
private fun ActionDialogHeader(
    title: String,
    subtitle: String?,
    preview: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (preview.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(NekoRadius.xs),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = preview,
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun WeightAdjustSection(
    weight: Float,
    onWeightChange: (Float) -> Unit,
) {
    val isCustomWeight = abs(weight - PromptPartWeightCodec.DEFAULT_WEIGHT) >= PromptPartWeightCodec.WEIGHT_EPSILON
    val decreaseDesc = stringResource(R.string.prompt_editor_part_weight_decrease)
    val increaseDesc = stringResource(R.string.prompt_editor_part_weight_increase)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.prompt_editor_part_weight_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (isCustomWeight) {
                TextButton(
                    onClick = { onWeightChange(PromptPartWeightCodec.DEFAULT_WEIGHT) },
                ) {
                    Text(text = stringResource(R.string.prompt_editor_part_weight_reset))
                }
            } else {
                Text(
                    text = stringResource(R.string.prompt_editor_part_weight_default),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WeightStepButton(
                symbol = "−",
                contentDesc = decreaseDesc,
                enabled = weight > PromptPartWeightCodec.MIN_WEIGHT + PromptPartWeightCodec.WEIGHT_EPSILON,
                onClick = {
                    onWeightChange(
                        PromptPartWeightCodec.stepWeight(weight, -PromptPartWeightCodec.WEIGHT_STEP),
                    )
                },
            )
            Surface(
                shape = RoundedCornerShape(NekoRadius.md),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = PromptPartWeightCodec.formatWeightLabel(weight),
                        style = NekoMonoSmall.copy(
                            fontSize = NekoFontSize.label,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            WeightStepButton(
                symbol = "+",
                contentDesc = increaseDesc,
                enabled = weight < PromptPartWeightCodec.MAX_WEIGHT - PromptPartWeightCodec.WEIGHT_EPSILON,
                onClick = {
                    onWeightChange(
                        PromptPartWeightCodec.stepWeight(weight, PromptPartWeightCodec.WEIGHT_STEP),
                    )
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PromptPartWeightCodec.WEIGHT_PRESETS.forEach { preset ->
                val selected = abs(weight - preset) < PromptPartWeightCodec.WEIGHT_EPSILON
                Surface(
                    shape = RoundedCornerShape(NekoRadius.smPlus),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 40.dp)
                        .clip(RoundedCornerShape(NekoRadius.smPlus))
                        .clickable(role = Role.Button) { onWeightChange(preset) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = PromptPartWeightCodec.formatWeightLabel(preset),
                            style = NekoMonoSmall.copy(
                                fontSize = NekoFontSize.caption,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptGroupPartActionContent(
    group: PromptTagGroup,
    index: Int,
    totalCount: Int,
    onMove: (Int) -> Unit,
    onExpandGroup: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "#${group.name}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(NekoRadius.xs),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.prompt_editor_tag_group_count, group.tags.size),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.prompt_editor_part_group_preview),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(NekoRadius.smPlus),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = group.tags.joinToString(", "),
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        PartOrderSection(index = index, totalCount = totalCount, onMove = onMove)

        OutlinedButton(
            onClick = onExpandGroup,
            enabled = group.tags.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.prompt_editor_part_group_expand))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.prompt_editor_part_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onDismiss) {
                Text(text = stringResource(R.string.prompt_editor_part_close))
            }
        }
    }
}

@Composable
private fun WeightStepButton(
    symbol: String,
    contentDesc: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        },
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(NekoRadius.md))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun PartOrderSection(
    index: Int,
    totalCount: Int,
    onMove: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.prompt_editor_part_order_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.prompt_editor_part_order_index, index + 1, totalCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { onMove(-1) },
                enabled = index > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(R.string.prompt_editor_part_move_left))
            }
            OutlinedButton(
                onClick = { onMove(1) },
                enabled = index < totalCount - 1,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(R.string.prompt_editor_part_move_right))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptPartActionDialogPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        PromptPartActionDialog(
            part = "(fox ears:1.2)",
            group = null,
            index = 1,
            totalCount = 4,
            onApplyPart = {},
            onMove = {},
            onExpandGroup = {},
            onDelete = {},
            onDismiss = {},
        )
    }
}
