package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.network.ComfyImageUrlBuilder
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.DenoisePresetKind
import io.github.xiaowu20245.nekopaint.core.workflow.DenoisePresetPolicy
import kotlin.math.abs

/**
 * 动态参考图（色块 / 底图重绘）控件卡。
 *
 * 在高级模式添加后，会在简单模式与高级模式同步显示；可随时临时暂停或彻底移除，
 * 不改变原始工作流 `api.json`。
 */
@Composable
internal fun DynamicReferenceImageCard(
    config: DynamicReferenceImageConfig,
    serverBaseUrl: String?,
    uploading: Boolean,
    fieldError: FieldError?,
    onToggleEnabled: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onPickAlbum: () -> Unit,
    onPickHistory: () -> Unit,
    onDrawSketch: () -> Unit,
    onClearImage: () -> Unit,
    onDenoiseChange: (Double) -> Unit,
) {
    val denoiseFloat = config.denoise.toFloat().coerceIn(0.10f, 1.0f)
    Surface(
        shape = RoundedCornerShape(NekoRadius.mdPlus),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = NekoIcons.ImageFrame,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.workflow_dynamic_ref_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = NekoShape.pill,
                    color = if (config.enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (config.enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (config.enabled) {
                                R.string.workflow_dynamic_ref_badge_active
                            } else {
                                R.string.workflow_dynamic_ref_badge_paused
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                )
                NekoIconButton(
                    icon = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.workflow_dynamic_ref_remove),
                    onClick = onRemove,
                    tint = MaterialTheme.colorScheme.error,
                )
            }

            if (!config.enabled) {
                Text(
                    text = stringResource(R.string.workflow_dynamic_ref_paused_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (config.image.isNotBlank()) {
                    Text(
                        text = config.image,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                val previewUrl = if (config.image.isNotBlank()) {
                    serverBaseUrl?.let { ComfyImageUrlBuilder.buildInputPreview(it, config.image) }
                } else {
                    null
                }
                if (config.image.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.smPlus),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (previewUrl != null) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(NekoRadius.sm))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SubcomposeAsyncImage(
                                        model = previewUrl,
                                        contentDescription = stringResource(
                                            R.string.workflow_image_preview_desc,
                                            config.image,
                                        ),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        loading = {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            }
                                        },
                                        error = {
                                            Icon(
                                                imageVector = NekoIcons.BrokenImage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        },
                                    )
                                }
                            }
                            Text(
                                text = config.image,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            NekoIconButton(
                                icon = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.workflow_dynamic_ref_clear_image),
                                onClick = onClearImage,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onPickAlbum,
                        enabled = !uploading,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (uploading) {
                                stringResource(R.string.workflow_image_uploading)
                            } else {
                                stringResource(R.string.workflow_image_pick_album)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onPickHistory,
                        enabled = !uploading,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.workflow_image_pick_history),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onDrawSketch,
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.workflow_sketch_draw_short))
                }

                fieldErrorText(fieldError)?.let { errorText ->
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DenoisePresetPolicy.DEFAULT_PRESETS.forEach { preset ->
                        val selected = abs(config.denoise - preset.value) < 0.005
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
                                    onDenoiseChange(preset.value)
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.workflow_dynamic_ref_denoise_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = denoiseFloat,
                        onValueChange = { onDenoiseChange(it.toDouble()) },
                        valueRange = 0.10f..1.0f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "%.2f".format(config.denoise.coerceIn(0.01, 1.0)),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Text(
                    text = stringResource(R.string.workflow_dynamic_ref_scale_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DynamicReferenceImageCardActivePreview() {
    NekoPaintTheme {
        Box(modifier = Modifier.padding(12.dp)) {
            DynamicReferenceImageCard(
                config = DynamicReferenceImageConfig(
                    enabled = true,
                    image = "nekopaint_1796372198048_sketch.png",
                    denoise = 0.85,
                ),
                serverBaseUrl = null,
                uploading = false,
                fieldError = null,
                onToggleEnabled = {},
                onRemove = {},
                onPickAlbum = {},
                onPickHistory = {},
                onDrawSketch = {},
                onClearImage = {},
                onDenoiseChange = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DynamicReferenceImageCardPausedPreview() {
    NekoPaintTheme {
        Box(modifier = Modifier.padding(12.dp)) {
            DynamicReferenceImageCard(
                config = DynamicReferenceImageConfig(
                    enabled = false,
                    image = "nekopaint_1796372198048_sketch.png",
                    denoise = 0.75,
                ),
                serverBaseUrl = null,
                uploading = false,
                fieldError = null,
                onToggleEnabled = {},
                onRemove = {},
                onPickAlbum = {},
                onPickHistory = {},
                onDrawSketch = {},
                onClearImage = {},
                onDenoiseChange = {},
            )
        }
    }
}
