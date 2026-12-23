package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
            }

            null -> Unit
        }
    }
}

@Composable
internal fun MaskStudioBottomDock(
    visible: Boolean,
    eraser: Boolean,
    inverted: Boolean,
    canClear: Boolean,
    canUpload: Boolean,
    uploading: Boolean,
    activePopover: MaskStudioPopover?,
    onSelectBrush: () -> Unit,
    onSelectEraser: () -> Unit,
    onToggleFeatherPopover: () -> Unit,
    onToggleInverted: () -> Unit,
    onClear: () -> Unit,
    onUpload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CanvasFloatingToolbarWithFab(
        visible = visible,
        primaryEnabled = canUpload,
        uploading = uploading,
        primaryContentDescription = stringResource(R.string.canvas_studio_done),
        onPrimaryAction = onUpload,
        modifier = modifier,
    ) {
        CanvasToolbarToggleButton(
            checked = !eraser,
            onCheckedChange = { onSelectBrush() },
            contentDescription = stringResource(R.string.mask_editor_brush),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Brush,
                contentDescription = stringResource(R.string.mask_editor_brush),
            )
        }
        CanvasToolbarToggleButton(
            checked = eraser,
            onCheckedChange = { onSelectEraser() },
            contentDescription = stringResource(R.string.mask_editor_eraser),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Eraser,
                contentDescription = stringResource(R.string.mask_editor_eraser),
            )
        }
        CanvasToolbarToggleButton(
            checked = activePopover == MaskStudioPopover.FEATHER,
            onCheckedChange = { onToggleFeatherPopover() },
            contentDescription = stringResource(R.string.mask_editor_feather_label),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Feather,
                contentDescription = stringResource(R.string.mask_editor_feather_label),
            )
        }
        CanvasToolbarToggleButton(
            checked = inverted,
            onCheckedChange = { onToggleInverted() },
            contentDescription = stringResource(
                if (inverted) R.string.mask_editor_invert_on else R.string.mask_editor_invert,
            ),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Invert,
                contentDescription = stringResource(
                    if (inverted) R.string.mask_editor_invert_on else R.string.mask_editor_invert,
                ),
            )
        }
        IconButton(
            onClick = onClear,
            enabled = canClear && !uploading,
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.mask_editor_clear),
            )
        }
    }
}
