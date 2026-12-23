package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowIssueSeverity
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
internal fun WorkflowCard(
    template: WorkflowTemplate,
    busy: Boolean,
    running: Boolean,
    quickRunBlocked: Boolean,
    onClick: () -> Unit,
    onQuickRun: (Int) -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var batchDrawerExpanded by rememberSaveable(template.id) { mutableStateOf(false) }
    var quickBatchCount by rememberSaveable(template.id) { mutableIntStateOf(1) }
    val mode = template.compatibility?.mode ?: WorkflowMode.UNKNOWN
    val imageCount = template.compatibility?.imageSlots?.size ?: 0
    val maskCount = template.compatibility?.maskSlots?.size ?: 0
    val issueCount = template.compatibility?.issues?.count {
        it.severity == WorkflowIssueSeverity.ERROR || it.severity == WorkflowIssueSeverity.WARNING
    } ?: 0
    val hasMissingNodes = template.missingNodeTypes.isNotEmpty()
    val statusPillLabel = when {
        template.repairRequired -> stringResource(R.string.workflow_repair_short)
        hasMissingNodes -> stringResource(
            R.string.workflow_missing_nodes,
            template.missingNodeTypes.size,
        )
        issueCount > 0 -> stringResource(R.string.workflow_compat_warn_short, issueCount)
        else -> null
    }
    val modePillColor = when {
        hasMissingNodes -> NekoTheme.colors.dangerContainer
        issueCount > 0 -> NekoTheme.colors.warningContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val modePillContentColor = when {
        hasMissingNodes -> NekoTheme.colors.onDangerContainer
        issueCount > 0 -> NekoTheme.colors.onWarningContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val promptPreview = template.primaryPromptPreview

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = NekoShape.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (template.pinned) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 第一层：左 48dp 模式图标锚点 + 中间标题与正向提示词/文件名摘要 + 右上角更多菜单
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(NekoRadius.mdPlus),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = workflowModeIcon(mode),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (template.pinned) {
                            Icon(
                                imageVector = NekoIcons.StarFilled,
                                contentDescription = stringResource(R.string.workflow_pinned_badge),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = template.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = NekoFontSize.titleLarge,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!promptPreview.isNullOrBlank()) {
                        Text(
                            text = "\"$promptPreview\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "${template.sourceFileName} · ${formatWorkflowTime(template.effectiveLastUsedAt)}",
                            style = NekoMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 4.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Box {
                        NekoIconButton(
                            icon = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.workflow_more_actions),
                            onClick = { menuExpanded = true },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (template.pinned) R.string.workflow_unpin else R.string.workflow_pin,
                                        ),
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (template.pinned) {
                                            NekoIcons.StarFilled
                                        } else {
                                            NekoIcons.StarOutline
                                        },
                                        contentDescription = null,
                                        tint = if (template.pinned) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workflow_rename)) },
                                onClick = {
                                    menuExpanded = false
                                    onRename()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.workflow_duplicate)) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.workflow_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            )

            // 第二层：左侧模式胶囊与精简指标 + 右侧分体式【▶ 运行 | ▾】按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FlowRow(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.xs),
                        color = modePillColor,
                        contentColor = modePillContentColor,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (statusPillLabel != null) {
                                Icon(
                                    imageVector = Icons.Outlined.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = workflowModeLabel(mode),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                            if (statusPillLabel != null) {
                                Text(
                                    text = "· $statusPillLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Text(
                        text = "${stringResource(R.string.workflow_meta_selected_short, template.selectedCount)} · ${
                            stringResource(R.string.workflow_meta_nodes_short, template.nodeCount)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val slotText = when {
                        imageCount > 0 && maskCount > 0 -> stringResource(
                            R.string.workflow_meta_image_mask_short,
                            imageCount,
                            maskCount,
                        )
                        imageCount > 0 -> stringResource(R.string.workflow_meta_image_only_short, imageCount)
                        maskCount > 0 -> stringResource(R.string.workflow_meta_mask_only_short, maskCount)
                        else -> null
                    }
                    if (slotText != null) {
                        Text(
                            text = "· $slotText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // 分体式【▶ 运行 | ▾】胶囊按钮
                SplitQuickRunButton(
                    running = running,
                    enabled = !running && !quickRunBlocked && !busy && template.selectedCount > 0,
                    batchCount = quickBatchCount,
                    drawerExpanded = batchDrawerExpanded,
                    onRun = { onQuickRun(quickBatchCount) },
                    onToggleDrawer = { batchDrawerExpanded = !batchDrawerExpanded },
                )
            }

            // 卡片内联快捷连发抽屉（仅连发次数与随机种子说明，不放预设切换，保持清爽）
            AnimatedVisibility(visible = batchDrawerExpanded) {
                Surface(
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.workflow_quick_run_batch_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            listOf(1, 2, 4).forEach { count ->
                                val selected = quickBatchCount == count
                                Surface(
                                    shape = RoundedCornerShape(NekoRadius.xs),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    contentColor = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(NekoRadius.xs))
                                        .clickable { quickBatchCount = count },
                                ) {
                                    Text(
                                        text = "×$count",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        if (template.hasSeedCandidate) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = NekoIcons.Dice,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.workflow_quick_run_auto_seed),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitQuickRunButton(
    running: Boolean,
    enabled: Boolean,
    batchCount: Int,
    drawerExpanded: Boolean,
    onRun: () -> Unit,
    onToggleDrawer: () -> Unit,
) {
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clickable(enabled = enabled, onClick = onRun)
                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                } else {
                    Icon(
                        imageVector = NekoIcons.PlayFilled,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = if (batchCount > 1) {
                        stringResource(R.string.workflow_quick_run_count, batchCount)
                    } else {
                        stringResource(R.string.workflow_quick_run)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(contentColor.copy(alpha = 0.25f)),
            )

            Box(
                modifier = Modifier
                    .clickable(onClick = onToggleDrawer)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (drawerExpanded) {
                        Icons.Outlined.KeyboardArrowUp
                    } else {
                        Icons.Outlined.KeyboardArrowDown
                    },
                    contentDescription = stringResource(R.string.workflow_quick_run_expand),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

internal fun formatWorkflowTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
