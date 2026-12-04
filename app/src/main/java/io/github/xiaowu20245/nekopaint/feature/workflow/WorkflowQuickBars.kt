package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.DenoisePresetKind
import io.github.xiaowu20245.nekopaint.core.workflow.DenoisePresetPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.ResolutionPresetPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WidthHeightPair

@Composable
internal fun DenoiseQuickBar(
    candidate: ParameterCandidate,
    onApply: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DenoisePresetPolicy.DEFAULT_PRESETS.forEach { preset ->
            val selected = DenoisePresetPolicy.matchesPreset(candidate, preset)
            val labelRes = when (preset.kind) {
                DenoisePresetKind.SUBTLE -> R.string.workflow_denoise_subtle
                DenoisePresetKind.LIGHT -> R.string.workflow_denoise_light
                DenoisePresetKind.REWORK -> R.string.workflow_denoise_rework
                DenoisePresetKind.SKETCH -> R.string.workflow_denoise_sketch
                DenoisePresetKind.FULL -> R.string.workflow_denoise_full
            }
            Surface(
                shape = NekoShape.pill,
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .height(30.dp)
                    .clip(NekoShape.pill)
                    .clickable(role = Role.Button) {
                        onApply(preset.valueText)
                    },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ResolutionQuickBar(
    pair: WidthHeightPair,
    onApply: (Map<String, String>) -> Unit,
) {
    val swapUpdates = ResolutionPresetPolicy.swapValues(pair)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(
                alpha = if (swapUpdates.isNotEmpty()) 1f else 0.45f,
            ),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .height(30.dp)
                .clip(NekoShape.pill)
                .clickable(
                    enabled = swapUpdates.isNotEmpty(),
                    role = Role.Button,
                ) { onApply(swapUpdates) },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = NekoIcons.SwapHoriz,
                    contentDescription = stringResource(R.string.workflow_size_swap_desc),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.workflow_size_swap),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        ResolutionPresetPolicy.DEFAULT_PRESETS.forEach { preset ->
            val selected = ResolutionPresetPolicy.matchesPreset(pair, preset)
            Surface(
                shape = NekoShape.pill,
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .height(30.dp)
                    .clip(NekoShape.pill)
                    .clickable(role = Role.Button) {
                        onApply(ResolutionPresetPolicy.applyPreset(pair, preset))
                    },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${preset.label} ${preset.width}×${preset.height}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
