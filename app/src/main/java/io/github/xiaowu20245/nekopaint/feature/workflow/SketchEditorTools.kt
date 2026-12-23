package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.icon.CanvasIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import kotlin.math.roundToInt

internal enum class SketchStudioPopover {
    COLOR,
    BRUSH,
    CANVAS,
}

@Composable
internal fun SketchStudioBottomDock(
    visible: Boolean,
    brushColorArgb: Int,
    eraser: Boolean,
    canClear: Boolean,
    canUpload: Boolean,
    uploading: Boolean,
    activePopover: SketchStudioPopover?,
    onSelectBrush: () -> Unit,
    onSelectEraser: () -> Unit,
    onToggleColorPopover: () -> Unit,
    onToggleBrushPopover: () -> Unit,
    onClear: () -> Unit,
    onUpload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorDesc = stringResource(R.string.canvas_studio_color_picker)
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
            contentDescription = stringResource(R.string.sketch_editor_brush),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Brush,
                contentDescription = stringResource(R.string.sketch_editor_brush),
            )
        }
        CanvasToolbarToggleButton(
            checked = eraser,
            onCheckedChange = { onSelectEraser() },
            contentDescription = stringResource(R.string.sketch_editor_eraser),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Eraser,
                contentDescription = stringResource(R.string.sketch_editor_eraser),
            )
        }
        CanvasToolbarToggleButton(
            checked = activePopover == SketchStudioPopover.COLOR,
            onCheckedChange = { onToggleColorPopover() },
            contentDescription = colorDesc,
            enabled = !uploading,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .semantics { contentDescription = colorDesc }
                    .clip(CircleShape)
                    .background(Color(brushColorArgb))
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        shape = CircleShape,
                    ),
            )
        }
        CanvasToolbarToggleButton(
            checked = activePopover == SketchStudioPopover.BRUSH,
            onCheckedChange = { onToggleBrushPopover() },
            contentDescription = stringResource(R.string.canvas_studio_brush_settings),
            enabled = !uploading,
        ) {
            Icon(
                imageVector = CanvasIcons.Tune,
                contentDescription = stringResource(R.string.canvas_studio_brush_settings),
            )
        }
        IconButton(
            onClick = onClear,
            enabled = canClear && !uploading,
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.sketch_editor_clear),
            )
        }
    }
}

@Composable
internal fun SketchStudioPopoverCard(
    visible: Boolean,
    activePopover: SketchStudioPopover?,
    canvasOptions: List<SketchCanvasPreset>,
    canvasPreset: SketchCanvasPreset,
    backgroundArgb: Int,
    hasInitialBaseImage: Boolean,
    activeBaseImageUrl: String?,
    brushColorArgb: Int,
    brushFraction: Float,
    brushAlpha: Float,
    customColors: List<Int>,
    eraser: Boolean,
    softBlur: Boolean,
    uploading: Boolean,
    onSelectPreset: (SketchCanvasPreset) -> Unit,
    onSelectOriginalBase: () -> Unit,
    onSelectBackground: (Int) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onOpenColorPicker: () -> Unit,
    onBrushFractionChange: (Float) -> Unit,
    onBrushSizeDragEnd: () -> Unit,
    onBrushAlphaChange: (Float) -> Unit,
    onSoftBlurChange: (Boolean) -> Unit,
) {
    CanvasPopoverCard(visible = visible && activePopover != null) {
        when (activePopover) {
            SketchStudioPopover.COLOR -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaletteTriggerChip(
                        currentColorArgb = brushColorArgb,
                        onClick = onOpenColorPicker,
                    )
                    customColors.forEach { argb ->
                        ColorDot(
                            argb = argb,
                            selected = !eraser && argb == brushColorArgb,
                            sizeDp = 28,
                            contentDescription = stringResource(
                                R.string.sketch_editor_color_swatch_desc,
                                SketchColorMath.toHexRgb(argb),
                            ),
                            onClick = { onSelectBrushColor(argb) },
                        )
                    }
                    SketchEditorPolicy.BRUSH_PALETTE_ARGB.forEach { argb ->
                        ColorDot(
                            argb = argb,
                            selected = !eraser && argb == brushColorArgb,
                            sizeDp = 28,
                            contentDescription = stringResource(
                                R.string.sketch_editor_color_swatch_desc,
                                SketchColorMath.toHexRgb(argb),
                            ),
                            onClick = { onSelectBrushColor(argb) },
                        )
                    }
                }
                val (currentHue, currentSat, currentVal) = remember(brushColorArgb) {
                    SketchColorMath.argbToHsv(brushColorArgb)
                }
                InteractiveGradientSlider(
                    fraction = (currentHue / 360f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        val nextSat = if (currentSat < 0.15f) 0.85f else currentSat
                        val nextVal = if (currentVal < 0.2f) 0.92f else currentVal
                        onSelectBrushColor(SketchColorMath.hsvToArgb(f * 360f, nextSat, nextVal))
                    },
                    gradientColors = SketchColorMath.HUE_SPECTRUM_COLORS,
                    thumbColor = Color(brushColorArgb),
                )
            }

            SketchStudioPopover.BRUSH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.sketch_editor_size_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = brushFraction,
                        onValueChange = onBrushFractionChange,
                        onValueChangeFinished = onBrushSizeDragEnd,
                        valueRange = SketchEditorPolicy.MIN_BRUSH_FRACTION..SketchEditorPolicy.MAX_BRUSH_FRACTION,
                        enabled = !uploading,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(brushFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.width(38.dp),
                    )
                }
                if (!eraser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.sketch_editor_opacity_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = brushAlpha,
                            onValueChange = onBrushAlphaChange,
                            valueRange = 0.15f..1f,
                            enabled = !uploading,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${(brushAlpha * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.width(38.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = CanvasIcons.Feather,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.sketch_editor_soft_blur),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Switch(
                        checked = softBlur,
                        onCheckedChange = onSoftBlurChange,
                        enabled = !uploading,
                    )
                }
            }

            SketchStudioPopover.CANVAS -> {
                Text(
                    text = stringResource(R.string.sketch_editor_canvas_ratio),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    canvasOptions.forEach { preset ->
                        val selected = preset.id == canvasPreset.id
                        val presetLabel = if (preset.id == SketchEditorPolicy.BASE_IMAGE_PRESET_ID) {
                            stringResource(R.string.sketch_editor_canvas_original, preset.width, preset.height)
                        } else {
                            preset.label
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            enabled = !uploading,
                            label = { Text(presetLabel) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.sketch_editor_bg_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasInitialBaseImage) {
                        val selectedOriginal = activeBaseImageUrl != null
                        Surface(
                            shape = NekoShape.pill,
                            color = if (selectedOriginal) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (selectedOriginal) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(NekoShape.pill)
                                .clickable(role = Role.Button, onClick = onSelectOriginalBase),
                        ) {
                            Text(
                                text = stringResource(R.string.sketch_editor_bg_original),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selectedOriginal) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    SketchEditorPolicy.BACKGROUND_PALETTE_ARGB.forEach { bgArgb ->
                        ColorDot(
                            argb = bgArgb,
                            selected = activeBaseImageUrl == null && bgArgb == backgroundArgb,
                            sizeDp = 26,
                            contentDescription = stringResource(
                                R.string.sketch_editor_bg_swatch_desc,
                                SketchColorMath.toHexRgb(bgArgb),
                            ),
                            onClick = { onSelectBackground(bgArgb) },
                        )
                    }
                }
            }

            null -> Unit
        }
    }
}
