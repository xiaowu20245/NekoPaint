package io.github.xiaowu20245.nekopaint.feature.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.feature.history.HistoryMetadataExtractor

@Composable
internal fun LastTaskQuickActionCard(
    task: TaskRecord,
    regenerating: Boolean,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val promptSubtitle = HistoryMetadataExtractor.extractPrompt(task, null)
    val subtitleText = if (!promptSubtitle.isNullOrBlank()) {
        stringResource(R.string.queue_last_task_subtitle, promptSubtitle)
    } else {
        stringResource(R.string.queue_last_task_label)
    }
    val editDesc = stringResource(R.string.queue_edit_last_desc)
    val regenerateDesc = stringResource(R.string.queue_regenerate_last)

    val buttonShape = RoundedCornerShape(NekoRadius.smPlus)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = task.templateName.ifBlank { task.templateId },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 外层 48dp 热区，内层 38dp 圆角方形（10dp），与上方队列切换条形成同心圆角。
            val editInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = editDesc }
                    .clickable(
                        interactionSource = editInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onEdit,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(buttonShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .indication(
                            interactionSource = editInteraction,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            val regenInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .semantics { contentDescription = regenerateDesc }
                    .clickable(
                        enabled = !regenerating,
                        interactionSource = regenInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onRegenerate,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(buttonShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .indication(
                            interactionSource = regenInteraction,
                            indication = ripple(color = MaterialTheme.colorScheme.onPrimaryContainer),
                        )
                        .alpha(if (regenerating) 0.7f else 1f)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (regenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = stringResource(
                            if (regenerating) {
                                R.string.queue_regenerating
                            } else {
                                R.string.queue_regenerate_short
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun LastTaskQuickActionCardPreview() {
    NekoPaintTheme {
        LastTaskQuickActionCard(
            task = TaskRecord(
                promptId = "abc12345",
                templateId = "tpl-1",
                templateName = "IL_Controlnet_V2.6N",
                clientId = "client-1",
                submittedAt = 1_700_000_000_000L,
                values = mapOf("6:text" to "masterpiece, best quality, 1girl, soft lighting"),
            ),
            regenerating = false,
            onRegenerate = {},
            onEdit = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
