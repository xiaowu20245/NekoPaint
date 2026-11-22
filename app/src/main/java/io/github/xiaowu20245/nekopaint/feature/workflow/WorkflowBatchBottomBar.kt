package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

@Composable
internal fun StickyBatchBottomBar(
    template: WorkflowTemplate,
    dirty: Boolean,
    saving: Boolean,
    submitting: Boolean,
    batchCount: Int,
    seedStrategy: SeedStrategy,
    onSave: () -> Unit,
    onCycleSeedStrategy: () -> Unit,
    onStepBatch: (Int) -> Unit,
    onSubmit: () -> Unit,
) {
    val submitEnabled = !submitting && !saving &&
    !template.repairRequired && template.selectedCount > 0
    val hasActiveCustomPreset = template.activePresetId != null
    val batchDecLabel = stringResource(R.string.workflow_batch_dec)
    val batchIncLabel = stringResource(R.string.workflow_batch_inc)
    val largeFont = useStackedWorkflowBottomBar(LocalDensity.current.fontScale)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (largeFont) {
            // 2.0x 等大字号下左右并排会挤压主按钮；改为上下两行，避免“提交生成”竖排。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BottomBarAuxControls(
                    dirty = dirty,
                    saving = saving,
                    submitting = submitting,
                    hasActiveCustomPreset = hasActiveCustomPreset,
                    showSeedStrategy = template.hasSeedCandidate,
                    seedStrategy = seedStrategy,
                    onSave = onSave,
                    onCycleSeedStrategy = onCycleSeedStrategy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    BatchSubmitCapsule(
                        submitEnabled = submitEnabled,
                        submitting = submitting,
                        batchCount = batchCount,
                        batchDecLabel = batchDecLabel,
                        batchIncLabel = batchIncLabel,
                        onStepBatch = onStepBatch,
                        onSubmit = onSubmit,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BottomBarAuxControls(
                    dirty = dirty,
                    saving = saving,
                    submitting = submitting,
                    hasActiveCustomPreset = hasActiveCustomPreset,
                    showSeedStrategy = template.hasSeedCandidate,
                    seedStrategy = seedStrategy,
                    onSave = onSave,
                    onCycleSeedStrategy = onCycleSeedStrategy,
                )
                BatchSubmitCapsule(
                    submitEnabled = submitEnabled,
                    submitting = submitting,
                    batchCount = batchCount,
                    batchDecLabel = batchDecLabel,
                    batchIncLabel = batchIncLabel,
                    onStepBatch = onStepBatch,
                    onSubmit = onSubmit,
                )
            }
        }
    }
}

@Composable
private fun BottomBarAuxControls(
    dirty: Boolean,
    saving: Boolean,
    submitting: Boolean,
    hasActiveCustomPreset: Boolean,
    showSeedStrategy: Boolean,
    seedStrategy: SeedStrategy,
    onSave: () -> Unit,
    onCycleSeedStrategy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(NekoRadius.smPlus),
            color = if (dirty) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (dirty) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(NekoRadius.smPlus))
                .clickable(enabled = !saving && !submitting, onClick = onSave),
        ) {
            Text(
                text = stringResource(
                    if (hasActiveCustomPreset && dirty) {
                        R.string.workflow_update_preset_short
                    } else {
                        R.string.workflow_save_short
                    },
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        if (showSeedStrategy) {
            val strategyLabel = when (seedStrategy) {
                SeedStrategy.RANDOM -> stringResource(R.string.workflow_seed_random)
                SeedStrategy.INCREMENT -> stringResource(R.string.workflow_seed_increment)
                SeedStrategy.FIXED -> stringResource(R.string.workflow_seed_fixed)
            }
            Surface(
                shape = RoundedCornerShape(NekoRadius.smPlus),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(NekoRadius.smPlus))
                    .clickable(onClick = onCycleSeedStrategy),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = NekoIcons.Dice,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = strategyLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchSubmitCapsule(
    submitEnabled: Boolean,
    submitting: Boolean,
    batchCount: Int,
    batchDecLabel: String,
    batchIncLabel: String,
    onStepBatch: (Int) -> Unit,
    onSubmit: () -> Unit,
) {
    val mainBg = if (submitEnabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val mainContent = if (submitEnabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = mainBg,
        contentColor = mainContent,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        enabled = !submitting && batchCount > 1,
                        onClick = { onStepBatch(-1) },
                    )
                    .semantics { contentDescription = batchDecLabel }
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }

            Text(
                text = stringResource(R.string.workflow_batch_count_format, batchCount),
                style = NekoMonoSmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = mainContent,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        enabled = !submitting && batchCount < 16,
                        onClick = { onStepBatch(1) },
                    )
                    .semantics { contentDescription = batchIncLabel }
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "＋",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(mainContent.copy(alpha = 0.25f)),
            )

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = submitEnabled, onClick = onSubmit)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = mainContent,
                    )
                } else {
                    Icon(
                        imageVector = NekoIcons.PlayFilled,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = stringResource(
                        if (submitting) {
                            R.string.workflow_submitting
                        } else {
                            R.string.workflow_submit
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
