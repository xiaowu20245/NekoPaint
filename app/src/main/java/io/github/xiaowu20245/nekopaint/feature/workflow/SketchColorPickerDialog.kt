package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 纯 Kotlin HSV ↔ ARGB 色彩计算与同色系推荐色生成工具（便于 JVM 单元测试）。
 */
object SketchColorMath {

    private val shadePresets = listOf(
        0.22f to 0.98f,
        0.45f to 0.96f,
        0.75f to 0.95f,
        0.95f to 0.85f,
        0.95f to 0.60f,
        0.85f to 0.35f,
    )

    fun hsvToArgb(
        hue: Float,
        saturation: Float,
        value: Float,
        alpha: Float = 1f,
    ): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)

        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c

        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun argbToHsv(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val maxChannel = max(r, max(g, b))
        val minChannel = min(r, min(g, b))
        val delta = maxChannel - minChannel

        val hue = when {
            delta < 1e-5f -> 0f
            maxChannel == r -> 60f * (((g - b) / delta) % 6f)
            maxChannel == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val saturation = if (maxChannel < 1e-5f) 0f else delta / maxChannel
        return Triple(hue, saturation, maxChannel)
    }

    fun generateShades(hue: Float): List<Int> =
        shadePresets.map { (s, v) -> hsvToArgb(hue = hue, saturation = s, value = v) }

    fun toHexRgb(argb: Int): String =
        "#%06X".format(argb and 0x00FFFFFF)
}

@Composable
internal fun SketchColorPickerDialog(
    initialColorArgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialHsv = remember(initialColorArgb) {
        SketchColorMath.argbToHsv(initialColorArgb)
    }
    var hue by remember(initialColorArgb) { mutableFloatStateOf(initialHsv.first) }
    var saturation by remember(initialColorArgb) { mutableFloatStateOf(initialHsv.second) }
    var brightness by remember(initialColorArgb) { mutableFloatStateOf(initialHsv.third) }

    val selectedArgb = SketchColorMath.hsvToArgb(hue, saturation, brightness)
    val shades = remember(hue) { SketchColorMath.generateShades(hue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(selectedArgb))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Column {
                    Text(
                        text = stringResource(R.string.sketch_color_picker_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = SketchColorMath.toHexRgb(selectedArgb),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HsvChannelSlider(
                    label = stringResource(R.string.sketch_color_picker_hue),
                    valueText = "${hue.roundToInt()}°",
                    value = hue,
                    valueRange = 0f..360f,
                    onValueChange = { hue = it },
                    gradientColors = listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red,
                    ),
                )

                HsvChannelSlider(
                    label = stringResource(R.string.sketch_color_picker_saturation),
                    valueText = "${(saturation * 100f).roundToInt()}%",
                    value = saturation,
                    valueRange = 0f..1f,
                    onValueChange = { saturation = it },
                    gradientColors = listOf(
                        Color(SketchColorMath.hsvToArgb(hue, 0f, brightness)),
                        Color(SketchColorMath.hsvToArgb(hue, 1f, brightness)),
                    ),
                )

                HsvChannelSlider(
                    label = stringResource(R.string.sketch_color_picker_brightness),
                    valueText = "${(brightness * 100f).roundToInt()}%",
                    value = brightness,
                    valueRange = 0f..1f,
                    onValueChange = { brightness = it },
                    gradientColors = listOf(
                        Color.Black,
                        Color(SketchColorMath.hsvToArgb(hue, saturation, 1f)),
                    ),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.sketch_color_picker_shades),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        shades.forEach { shadeArgb ->
                            val isMatch = (shadeArgb and 0x00FFFFFF) == (selectedArgb and 0x00FFFFFF)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(shadeArgb))
                                    .border(
                                        width = if (isMatch) 2.5.dp else 1.dp,
                                        color = if (isMatch) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable(role = Role.Button) {
                                        val (_, s, v) = SketchColorMath.argbToHsv(shadeArgb)
                                        saturation = s
                                        brightness = v
                                    },
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedArgb) }) {
                Text(stringResource(R.string.sketch_color_picker_apply))
            }
        },
    )
}

@Composable
private fun HsvChannelSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    gradientColors: List<Color>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(NekoRadius.xs))
                .background(Brush.horizontalGradient(gradientColors))
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(NekoRadius.xs)),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SketchColorPickerDialogPreview() {
    NekoPaintTheme {
        Surface {
            SketchColorPickerDialog(
                initialColorArgb = 0xFFE53935.toInt(),
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

@Composable
internal fun PaletteTriggerChip(
    currentColorArgb: Int,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.pill),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(NekoRadius.pill))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(currentColorArgb))
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Red,
                                Color.Yellow,
                                Color.Green,
                                Color.Cyan,
                                Color.Blue,
                                Color.Magenta,
                                Color.Red,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
            Text(
                text = stringResource(R.string.sketch_editor_palette_button),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun ColorDot(
    argb: Int,
    selected: Boolean,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = CircleShape,
            )
            .clickable(role = Role.Button, onClick = onClick),
    )
}
