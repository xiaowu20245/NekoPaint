package io.github.xiaowu20245.nekopaint.feature.history

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
internal fun DetailHeaderCard(
    entry: HistoryEntry,
    task: TaskRecord?,
    resubmitting: Boolean,
    deleting: Boolean,
    readOnly: Boolean,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onResubmit: () -> Unit,
    onRefillWorkflow: () -> Unit,
    onDelete: () -> Unit,
    onAskNekoI: () -> Unit,
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = task?.templateName ?: shortId(entry.promptId),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.timestamp?.let { timestamp ->
                            Text(
                                text = stringResource(R.string.history_time, formatTime(timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        durationText(
                            start = entry.startedAt ?: task?.startedAt,
                            end = entry.finishedAt ?: entry.timestamp ?: task?.finishedAt,
                        )?.let { duration ->
                            Text(
                                text = stringResource(R.string.history_duration_compact, duration),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (onToggleFavorite != null) {
                    androidx.compose.material3.IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) NekoIcons.StarFilled else NekoIcons.StarOutline,
                            contentDescription = stringResource(
                                if (isFavorite) {
                                    R.string.history_action_unfavorite
                                } else {
                                    R.string.history_action_favorite
                                },
                            ),
                            tint = if (isFavorite) {
                                Color(0xFFF5B400)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                StatusBadge(status = entry.status)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onResubmit,
                    enabled = !readOnly && !resubmitting && !task?.values.isNullOrEmpty(),
                    shape = NekoShape.pill,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (resubmitting) {
                                R.string.history_resubmitting
                            } else {
                                R.string.history_resubmit
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }

                Button(
                    onClick = onRefillWorkflow,
                    enabled = !readOnly && task?.values?.isNotEmpty() == true,
                    shape = NekoShape.pill,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(38.dp),
                ) {
                    Icon(
                        imageVector = NekoIcons.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.history_refill_workflow),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            OutlinedButton(
                onClick = onAskNekoI,
                enabled = !readOnly,
                shape = NekoShape.pill,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                Icon(
                    imageVector = NekoIcons.Sparkles,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.history_ask_neko_i),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            if (task?.values.isNullOrEmpty()) {
                Text(
                    text = stringResource(R.string.history_resubmit_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_id_label, shortId(entry.promptId)),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onDelete,
                    enabled = !readOnly && !deleting,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    if (deleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(R.string.history_delete),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (deleting) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailErrorCard(message: String, errorNodeId: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.history_detail_error),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
            )
            errorNodeId?.let { nodeId ->
                Text(
                    text = stringResource(R.string.history_detail_error_node, nodeId),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(NekoRadius.md),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun DetailOutputsCard(
    entry: HistoryEntry,
    images: List<HistoryImage>,
    savingImageUrl: String?,
    sharingImageUrl: String?,
    onOpenImage: (Int) -> Unit,
    onSaveImage: (HistoryImage) -> Unit,
    onShareImage: (HistoryImage) -> Unit,
    onSendToWorkflow: ((HistoryImage) -> Unit)? = null,
) {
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
            Text(
                text = stringResource(R.string.history_detail_outputs),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (images.size < entry.images.size) {
                Text(
                    text = stringResource(
                        R.string.history_detail_hidden_temp,
                        entry.images.size - images.size,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (images.isEmpty()) {
                if (entry.otherOutputs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        entry.otherOutputs.forEach { output ->
                            Text(
                                text = "[${historyOutputKindLabel(output.kind)}] ${output.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = stringResource(R.string.history_non_image_pc_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.history_no_images),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                images.chunked(2).forEachIndexed { rowIndex, rowImages ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowImages.forEachIndexed { columnIndex, image ->
                            val imageIndex = rowIndex * 2 + columnIndex
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(NekoRadius.smPlus))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .clickable { onOpenImage(imageIndex) },
                                ) {
                                    HistorySubcomposeImage(
                                        url = image.url,
                                        modifier = Modifier.fillMaxSize(),
                                        imageDescription = stringResource(
                                            R.string.history_image_description,
                                            image.filename,
                                        ),
                                    )
                                    DetailImageTag(
                                        type = image.type,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp),
                                    )
                                }
                                Text(
                                    text = image.filename,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = { onSaveImage(image) },
                                        enabled = savingImageUrl == null &&
                                            sharingImageUrl == null,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (savingImageUrl == image.url) {
                                                    R.string.image_saving
                                                } else {
                                                    R.string.image_save
                                                },
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    TextButton(
                                        onClick = { onShareImage(image) },
                                        enabled = sharingImageUrl == null &&
                                            savingImageUrl == null,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (sharingImageUrl == image.url) {
                                                    R.string.image_sharing
                                                } else {
                                                    R.string.image_share
                                                },
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                                if (onSendToWorkflow != null) {
                                    OutlinedButton(
                                        onClick = { onSendToWorkflow(image) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(32.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.history_action_send_to_workflow),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (rowImages.size == 1) {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailImageTag(type: String?, modifier: Modifier = Modifier) {
    val isOutput = type == "output"
    Surface(
        shape = RoundedCornerShape(NekoRadius.xxs),
        color = if (isOutput) {
            Color.Black.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
        },
        modifier = modifier,
    ) {
        Text(
            text = stringResource(
                if (isOutput) R.string.history_tag_output else R.string.history_tag_temp,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = if (isOutput) Color.White else MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}
