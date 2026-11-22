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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(NekoRadius.sm))
                        .clickable(onClick = onOpen),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.sm),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.prompt_editor_smart_edit),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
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

@Composable
internal fun PromptPartChip(
    part: String,
    group: PromptTagGroup?,
    onRemove: () -> Unit,
) {
    val isGroup = group != null
    val zh = if (isGroup) null else PromptTagCatalog.zhFor(part)
    val matched = zh != null
    val removeDescription = stringResource(R.string.prompt_lexicon_custom_delete, part)
    val backgroundColor = when {
        isGroup -> MaterialTheme.colorScheme.primary
        matched -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = when {
        isGroup -> MaterialTheme.colorScheme.onPrimary
        matched -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box {
        Surface(
            shape = RoundedCornerShape(NekoRadius.smPlus),
            color = backgroundColor,
            contentColor = contentColor,
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Column(
                modifier = Modifier.padding(start = 8.dp, end = 34.dp, top = 5.dp, bottom = 5.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = part,
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isGroup) {
                        stringResource(R.string.prompt_editor_tag_group_count, group.tags.size)
                    } else {
                        zh ?: stringResource(R.string.prompt_editor_custom_tag)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = NekoFontSize.micro),
                    color = when {
                        isGroup -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        matched -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(NekoRadius.xs))
                .clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = removeDescription },
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                text = "×",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.75f),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clearAndSetSemantics {},
            )
        }
    }
}
