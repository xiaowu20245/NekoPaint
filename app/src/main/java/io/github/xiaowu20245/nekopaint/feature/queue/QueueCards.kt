package io.github.xiaowu20245.nekopaint.feature.queue

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskPreview
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskProgress
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.data.repository.TaskStatus
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoEmptyState
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusBadge
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusMapper
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusTone
import io.github.xiaowu20245.nekopaint.core.ui.component.icon
import io.github.xiaowu20245.nekopaint.core.ui.component.label
import io.github.xiaowu20245.nekopaint.core.ui.component.tone
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMotion
import io.github.xiaowu20245.nekopaint.feature.history.HistoryMetadataExtractor
import io.github.xiaowu20245.nekopaint.feature.history.durationText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
internal fun RunningCard(
    item: QueueItem,
    task: TaskRecord?,
    progress: TaskProgress?,
    preview: TaskPreview?,
    connection: ComfyConnectionState,
    isOwn: Boolean,
    onInterrupt: () -> Unit,
) {
    val isLive = connection == ComfyConnectionState.Online
    val promptSubtitle = HistoryMetadataExtractor.extractPrompt(task, item)
    // 用本地秒表心跳驱动耗时，避免长时间模型加载时界面像冻结。
    val currentTick by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = task?.startedAt,
        key2 = isLive,
    ) {
        if (task?.startedAt != null) {
            while (true) {
                delay(1000L)
                value = System.currentTimeMillis()
            }
        }
    }
    val metrics = QueueMetricsPolicy.forTask(task, progress, currentTick)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header Row: 44dp Icon Square + Title/Subtitle + Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(NekoRadius.md))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NekoIcons.PlayFilled,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task?.templateName ?: shortId(item.promptId),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!promptSubtitle.isNullOrBlank()) {
                        Text(
                            text = promptSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                val source = NekoStatusMapper.source(isOwn)
                NekoStatusBadge(
                    text = source.label(),
                    tone = source.tone(),
                    icon = null,
                )
            }

            preview?.let { frame ->
                val previewBitmap by produceState<ImageBitmap?>(
                    initialValue = null,
                    key1 = frame.receivedAt,
                ) {
                    value = withContext(Dispatchers.Default) {
                        runCatching {
                            BitmapFactory.decodeByteArray(
                                frame.bytes,
                                0,
                                frame.bytes.size,
                            )?.asImageBitmap()
                        }.getOrNull()
                    }
                }
                previewBitmap?.let { image ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.queue_live_preview),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Image(
                            bitmap = image,
                            contentDescription = stringResource(R.string.queue_live_preview_desc),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(NekoShape.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        )
                    }
                }
            }

            // Core Data Panel: Pure White Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(NekoRadius.md),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 工作流总进度（宏观）
                    val completedNodes = progress?.completedNodes ?: 0
                    val totalNodes = progress?.totalNodes ?: 0
                    val overallPercent = progress?.overallPercent ?: if (totalNodes > 0) {
                        (completedNodes.toFloat() / totalNodes).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    val animatedOverallProgress by animateFloatAsState(
                        targetValue = (overallPercent ?: 0f).coerceIn(0f, 1f),
                        animationSpec = tween(NekoMotion.FastMs),
                        label = "overallProgress",
                    )
                    if (metrics.showOverall) {
                        val pct = ((overallPercent ?: 0f) * 100).roundToInt()
                        val overallDescription = stringResource(
                            R.string.queue_overall_nodes_with_pct,
                            completedNodes,
                            totalNodes,
                            pct,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (totalNodes > 0) {
                                    stringResource(
                                        R.string.queue_overall_nodes,
                                        completedNodes,
                                        totalNodes,
                                    )
                                } else {
                                    stringResource(R.string.queue_overall_progress)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.queue_overall_percent, pct),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { animatedOverallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(NekoRadius.xxs))
                                .alpha(if (isLive) 1f else 0.45f)
                                .semantics { contentDescription = overallDescription },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        Spacer(Modifier.height(4.dp))
                    }

                    // 当前节点与步数进度（微观）
                    val nodeLabel = progress?.currentNodeLabel ?: progress?.currentNode
                    val value = progress?.value
                    val max = progress?.max

                    if (nodeLabel != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.queue_current_node, nodeLabel),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (metrics.showNodeProgress && value != null && max != null) {
                            val percent = ((value / max) * 100).roundToInt()
                            Text(
                                text = stringResource(
                                    R.string.queue_progress_steps,
                                    value.roundToInt(),
                                    max.roundToInt(),
                                    percent,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        } else {
                            Text(
                                text = metrics.status.label(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    // 当前节点细进度条（次级色）
                    if (metrics.showNodeProgress && value != null && max != null) {
                        val animatedNodeProgress by animateFloatAsState(
                            targetValue = (value / max).toFloat().coerceIn(0f, 1f),
                            animationSpec = tween(NekoMotion.FastMs),
                            label = "nodeProgress",
                        )
                        LinearProgressIndicator(
                            progress = { animatedNodeProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(NekoRadius.xxs))
                                .alpha(if (isLive) 1f else 0.45f),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(NekoRadius.xxs)),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    }

                    // Performance Metrics / ETA / Rate
                    val startedAt = task?.startedAt
                    val speedText = if (startedAt != null && value != null && value > 0) {
                        val elapsedSeconds = ((currentTick - startedAt) / 1000.0).coerceAtLeast(0.1)
                        stringResource(R.string.queue_rate_label, value / elapsedSeconds)
                    } else null
                    val etaText = metrics.etaMillis?.let { etaMillis ->
                        durationText(0L, etaMillis)?.let {
                            stringResource(R.string.queue_eta_label, it)
                        }
                    }
                    val elapsedText = startedAt?.let { start ->
                        durationText(start, currentTick)?.let {
                            stringResource(R.string.queue_elapsed, it)
                        }
                    }
                    val telemetry = buildAnnotatedString {
                        if (speedText != null) append(speedText)
                        if (etaText != null) {
                            if (length > 0) append(" · ")
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                append(etaText)
                            }
                        }
                        if (elapsedText != null) {
                            if (length > 0) append(" · ")
                            append(elapsedText)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (telemetry.length > 0) {
                            Text(
                                text = telemetry,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Text(
                            text = stringResource(
                                R.string.queue_prompt_label,
                                shortId(item.promptId),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 100.dp)
                                .padding(start = 6.dp),
                        )
                    }
                }
            }

            // Bottom Action Row: Batch Pill & Interrupt Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (metrics.showBatch) {
                    Surface(
                        shape = NekoShape.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.queue_batch_info,
                                (metrics.batchIndex ?: 0) + 1,
                                metrics.batchCount ?: 1,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                // Elegant error pill interrupt button
                Surface(
                    shape = NekoShape.pill,
                    color = MaterialTheme.colorScheme.errorContainer,
                    onClick = onInterrupt,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = NekoIcons.StopSquare,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.queue_interrupt_action),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LocalPendingCard(
    task: TaskRecord,
    migratedTo: String?,
    retrying: Boolean,
    onRecheck: () -> Unit,
    onRetry: () -> Unit,
) {
    val unknown = task.status == TaskStatus.UNKNOWN
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.templateName.ifBlank { task.templateId },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "任务 ID：${task.promptId.take(8)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val (labelRes, tone) = when {
                    migratedTo != null -> R.string.queue_local_migrated to NekoStatusTone.INFO
                    unknown -> R.string.queue_local_unknown to NekoStatusTone.WARNING
                    else -> R.string.queue_local_submitting to NekoStatusTone.NEUTRAL
                }
                NekoStatusBadge(
                    text = stringResource(labelRes),
                    tone = tone,
                    icon = null,
                )
            }
            if (migratedTo != null) {
                Text(
                    text = stringResource(
                        R.string.queue_local_migrated_hint,
                        migratedTo.take(8),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (unknown) {
                Text(
                    text = stringResource(R.string.queue_local_unknown_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRecheck) {
                    Text(stringResource(R.string.queue_local_check))
                }
                if (QueueMigrationPolicy.canRetry(task, migratedTo)) {
                    FilledTonalButton(
                        onClick = onRetry,
                        enabled = !retrying,
                        modifier = Modifier.height(36.dp),
                    ) {
                        if (retrying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            stringResource(
                                if (retrying) {
                                    R.string.queue_local_retrying
                                } else {
                                    R.string.queue_local_retry
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PendingCard(
    index: Int,
    item: QueueItem,
    task: TaskRecord?,
    isOwn: Boolean,
    onDelete: () -> Unit,
) {
    val promptSubtitle = HistoryMetadataExtractor.extractPrompt(task, item)
    val metadata = HistoryMetadataExtractor.extract(task)
    val sizeText = metadata.sizeText
    val stepsText = metadata.steps
    val specText = when {
        sizeText != null && stepsText != null -> stringResource(
            R.string.queue_pending_specs,
            sizeText,
            stepsText,
        )
        sizeText != null -> sizeText
        stepsText != null -> stringResource(R.string.history_steps_value, stepsText)
        else -> null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.mdPlus),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Index block
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(NekoRadius.smPlus))
                    .background(
                        if (isOwn) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "#$index",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isOwn) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = task?.templateName ?: shortId(item.promptId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!promptSubtitle.isNullOrBlank()) {
                    Text(
                        text = promptSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!specText.isNullOrBlank()) {
                    Text(
                        text = specText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val source = NekoStatusMapper.source(isOwn)
                    NekoStatusBadge(
                        text = source.label(),
                        tone = source.tone(),
                        icon = null,
                    )
                    Text(
                        text = "ID: ${shortId(item.promptId)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }

            NekoIconButton(
                icon = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.queue_delete),
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun QueueEmptyState(
    onPrimaryAction: () -> Unit,
    actionLabel: String = stringResource(R.string.queue_go_workflows),
) {
    NekoEmptyState(
        icon = NekoIcons.PlayFilled,
        title = stringResource(R.string.queue_empty_title),
        subtitle = stringResource(R.string.queue_empty_desc),
        actionLabel = actionLabel,
        onAction = onPrimaryAction,
        modifier = Modifier.fillMaxWidth(),
    )
}



private fun shortId(promptId: String): String =
    if (promptId.length <= 8) promptId else promptId.take(8)

private fun durationText(start: Long?, end: Long?): String? {
    if (start == null || end == null || end < start) return null
    val totalSeconds = ((end - start) / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
