package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.icon.CanvasIcons
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoIconSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import kotlin.math.roundToInt

internal enum class MaskStudioPopover {
    BRUSH,
    FEATHER,
}

@Composable
internal fun MaskStudioPopoverCard(
    visible: Boolean,
    activePopover: MaskStudioPopover?,
    brushSize: Float,
    onBrushSizeChange: (Float) -> Unit,
    onBrushSizeDragEnd: () -> Unit,
    eraser: Boolean,
    featherPreset: MaskFeatherPreset,
    onFeatherPresetChange: (MaskFeatherPreset) -> Unit,
    uploading: Boolean,
) {
    CanvasPopoverCard(visible = visible && activePopover != null) {
        when (activePopover) {
            MaskStudioPopover.BRUSH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (eraser) R.string.mask_editor_eraser else R.string.mask_editor_brush_size,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "${brushSize.roundToInt()} dp",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = brushSize,
                    onValueChange = onBrushSizeChange,
                    onValueChangeFinished = onBrushSizeDragEnd,
                    valueRange = 4f..80f,
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            MaskStudioPopover.FEATHER -> {
                Text(
                    text = stringResource(R.string.mask_editor_feather_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MaskFeatherPreset.entries.forEach { preset ->
                        val labelRes = when (preset) {
                            MaskFeatherPreset.NONE -> R.string.mask_editor_feather_none
                            MaskFeatherPreset.SOFT -> R.string.mask_editor_feather_soft
                            MaskFeatherPreset.STRONG -> R.string.mask_editor_feather_strong
                        }
                        FilterChip(
                            selected = featherPreset == preset,
                            onClick = { onFeatherPresetChange(preset) },
                            enabled = !uploading,
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val descRes = when (featherPreset) {
                    MaskFeatherPreset.NONE -> R.string.mask_editor_feather_desc_none
                    MaskFeatherPreset.SOFT -> R.string.mask_editor_feather_desc_soft
                    MaskFeatherPreset.STRONG -> R.string.mask_editor_feather_desc_strong
                }
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            null -> Unit
        }
    }
}

@Composable
internal fun MaskStudioBottomDock(
    visible: Boolean,
    brushSize: Float,
    eraser: Boolean,
    featherPreset: MaskFeatherPreset,
    inverted: Boolean,
    canClear: Boolean,
    uploading: Boolean,
    activePopover: MaskStudioPopover?,
    onSelectBrush: () -> Unit,
    onSelectEraser: () -> Unit,
    onToggleFeatherPopover: () -> Unit,
    onToggleInverted: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val featherShortRes = when (featherPreset) {
        MaskFeatherPreset.NONE -> R.string.mask_editor_feather_none
        MaskFeatherPreset.SOFT -> R.string.mask_editor_feather_soft
        MaskFeatherPreset.STRONG -> R.string.mask_editor_feather_short_strong
    }
    val brushLabel = if (!eraser) {
        "${stringResource(R.string.mask_editor_brush)} ${brushSize.roundToInt()}"
    } else {
        stringResource(R.string.mask_editor_brush)
    }
    val eraserLabel = if (eraser) {
        "${stringResource(R.string.mask_editor_eraser)} ${brushSize.roundToInt()}"
    } else {
        stringResource(R.string.mask_editor_eraser)
    }
    CanvasFloatingBottomDock(
        visible = visible,
        modifier = modifier,
    ) {
        CanvasDockToolButton(
            label = brushLabel,
            selected = !eraser,
            enabled = !uploading,
            onClick = onSelectBrush,
        ) {
            Icon(
                imageVector = NekoIcons.BrushMask,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.md),
            )
        }
        CanvasDockToolButton(
            label = eraserLabel,
            selected = eraser,
            enabled = !uploading,
            onClick = onSelectEraser,
        ) {
            Icon(
                imageVector = CanvasIcons.Eraser,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.md),
            )
        }
        CanvasDockToolButton(
            label = stringResource(featherShortRes),
            selected = activePopover == MaskStudioPopover.FEATHER,
            enabled = !uploading,
            onClick = onToggleFeatherPopover,
        ) {
            Icon(
                imageVector = CanvasIcons.Feather,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.md),
            )
        }
        CanvasDockToolButton(
            label = stringResource(
                if (inverted) R.string.mask_editor_invert_on else R.string.mask_editor_invert,
            ),
            selected = inverted,
            enabled = !uploading,
            onClick = onToggleInverted,
        ) {
            Icon(
                imageVector = CanvasIcons.Invert,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.md),
            )
        }
        CanvasDockToolButton(
            label = stringResource(R.string.mask_editor_clear),
            selected = false,
            enabled = canClear && !uploading,
            onClick = onClear,
        ) {
            Icon(
                imageVector = CanvasIcons.ClearTrash,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.md),
            )
        }
    }
}
