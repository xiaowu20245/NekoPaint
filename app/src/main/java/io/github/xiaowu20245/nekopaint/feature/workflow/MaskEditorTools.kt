package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.feature.common.asString

@Composable
internal fun MaskTools(
    brushSize: Float,
    onBrushSizeChange: (Float) -> Unit,
    eraser: Boolean,
    onEraserChange: (Boolean) -> Unit,
    featherPreset: MaskFeatherPreset,
    onFeatherPresetChange: (MaskFeatherPreset) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    canRedo: Boolean,
    onRedo: () -> Unit,
    inverted: Boolean,
    onToggleInverted: () -> Unit,
    onClear: () -> Unit,
    uploading: Boolean,
    canUpload: Boolean,
    uploadError: NekoMessage?,
    onUpload: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !eraser,
                onClick = { onEraserChange(false) },
                label = { Text(stringResource(R.string.mask_editor_brush)) },
            )
            FilterChip(
                selected = eraser,
                onClick = { onEraserChange(true) },
                label = { Text(stringResource(R.string.mask_editor_eraser)) },
            )
            Text(
                text = stringResource(R.string.mask_editor_brush_size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = brushSize,
                onValueChange = onBrushSizeChange,
                valueRange = 4f..80f,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.mask_editor_feather_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onUndo,
                enabled = canUndo && !uploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.mask_editor_undo))
            }
            OutlinedButton(
                onClick = onRedo,
                enabled = canRedo && !uploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.mask_editor_redo))
            }
            OutlinedButton(
                onClick = onToggleInverted,
                enabled = !uploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(
                        if (inverted) {
                            R.string.mask_editor_invert_on
                        } else {
                            R.string.mask_editor_invert
                        },
                    ),
                )
            }
            OutlinedButton(
                onClick = onClear,
                enabled = (canUndo || inverted) && !uploading,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.mask_editor_clear))
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onUpload, enabled = canUpload && !uploading) {
                if (uploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(
                        if (uploading) {
                            R.string.mask_editor_uploading
                        } else {
                            R.string.mask_editor_upload
                        },
                    ),
                )
            }
        }
        if (uploadError != null) {
            Text(
                text = uploadError.asString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
