package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.OutpaintBinding
import io.github.xiaowu20245.nekopaint.core.workflow.OutpaintLayoutPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.OutpaintMargins
import io.github.xiaowu20245.nekopaint.core.workflow.OutpaintTargetPreset
import io.github.xiaowu20245.nekopaint.data.repository.ImageDimensionReader

/**
 * 四周扩图（ImagePadForOutpaint）的可视化预览与快捷调整卡片。
 */
@Composable
internal fun OutpaintVisualCard(
    binding: OutpaintBinding,
    candidates: List<ParameterCandidate>,
    sourcePreviewUrl: String?,
    dimensionReader: ImageDimensionReader?,
    onBatchValueChange: (Map<String, String>) -> Unit,
) {
    val margins = remember(binding, candidates) {
        OutpaintLayoutPolicy.readMargins(binding, candidates)
    }
    var sourceSize by remember(sourcePreviewUrl) { mutableStateOf<IntSize?>(null) }

    LaunchedEffect(sourcePreviewUrl, dimensionReader) {
        sourceSize = null
        val url = sourcePreviewUrl ?: return@LaunchedEffect
        if (dimensionReader != null) {
            dimensionReader.read(url.toUri()).getOrNull()?.let { dim ->
                sourceSize = IntSize(dim.width, dim.height)
            }
        }
    }

    val srcW = sourceSize?.width ?: OutpaintLayoutPolicy.DEFAULT_FALLBACK_SIZE
    val srcH = sourceSize?.height ?: OutpaintLayoutPolicy.DEFAULT_FALLBACK_SIZE
    val totalW = srcW + margins.left + margins.right
    val totalH = srcH + margins.top + margins.bottom

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.outpaint_visual_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "#${binding.nodeId}",
                    style = NekoMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 可视化扩图画布比例预览
            Surface(
                shape = RoundedCornerShape(NekoRadius.md),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val totalRatio = (totalW.toFloat() / totalH.toFloat()).coerceIn(0.35f, 3.0f)
                        val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 2f
                        val outerModifier = if (boxRatio > totalRatio) {
                            Modifier
                                .height(148.dp)
                                .aspectRatio(totalRatio)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(totalRatio)
                        }

                        BoxWithConstraints(
                            modifier = outerModifier
                                .clip(RoundedCornerShape(NekoRadius.smPlus))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                                .border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(NekoRadius.smPlus),
                                )
                                .clipToBounds(),
                        ) {
                            val leftDp = maxWidth * (margins.left.toFloat() / totalW.toFloat())
                            val topDp = maxHeight * (margins.top.toFloat() / totalH.toFloat())
                            val rightDp = maxWidth * (margins.right.toFloat() / totalW.toFloat())
                            val bottomDp = maxHeight * (margins.bottom.toFloat() / totalH.toFloat())
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        start = leftDp,
                                        top = topDp,
                                        end = rightDp,
                                        bottom = bottomDp,
                                    )
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(4.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!sourcePreviewUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = sourcePreviewUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.outpaint_visual_placeholder_src),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.outpaint_visual_summary,
                            srcW,
                            srcH,
                            totalW,
                            totalH,
                        ),
                        style = NekoMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 目标比例与等距扩边快捷预设条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OUTPAINT_PRESETS.forEach { (preset, labelRes) ->
                    Surface(
                        shape = NekoShape.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(NekoShape.pill)
                            .clickable(role = Role.Button) {
                                onBatchValueChange(
                                    OutpaintLayoutPolicy.applyPreset(
                                        binding = binding,
                                        preset = preset,
                                        sourceWidth = srcW,
                                        sourceHeight = srcH,
                                    ),
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 四方向独立像素步进器（按 64px 对齐，手动/微调都清晰）
            OutpaintSideStepperGrid(
                binding = binding,
                margins = margins,
                onStep = { candidateId, currentValue, delta ->
                    val next = OutpaintLayoutPolicy.stepMargin(currentValue, delta)
                    onBatchValueChange(mapOf(candidateId to next.toString()))
                },
            )

            binding.featheringId?.let { featherId ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.outpaint_feathering_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(24, 40, 64).forEach { value ->
                        FilterChip(
                            selected = margins.feathering == value,
                            onClick = { onBatchValueChange(mapOf(featherId to value.toString())) },
                            label = { Text("${value}px") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutpaintSideStepperGrid(
    binding: OutpaintBinding,
    margins: OutpaintMargins,
    onStep: (candidateId: String, current: Int, delta: Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutpaintSideCell(
                label = stringResource(R.string.outpaint_side_left),
                value = margins.left,
                modifier = Modifier.weight(1f),
                onStep = { delta -> onStep(binding.leftId, margins.left, delta) },
            )
            OutpaintSideCell(
                label = stringResource(R.string.outpaint_side_right),
                value = margins.right,
                modifier = Modifier.weight(1f),
                onStep = { delta -> onStep(binding.rightId, margins.right, delta) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutpaintSideCell(
                label = stringResource(R.string.outpaint_side_top),
                value = margins.top,
                modifier = Modifier.weight(1f),
                onStep = { delta -> onStep(binding.topId, margins.top, delta) },
            )
            OutpaintSideCell(
                label = stringResource(R.string.outpaint_side_bottom),
                value = margins.bottom,
                modifier = Modifier.weight(1f),
                onStep = { delta -> onStep(binding.bottomId, margins.bottom, delta) },
            )
        }
    }
}

@Composable
private fun OutpaintSideCell(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    onStep: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.smPlus),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StepChipButton(text = "−", enabled = value > 0) { onStep(-64) }
                Text(
                    text = "${value}",
                    style = NekoMonoSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                StepChipButton(
                    text = "+",
                    enabled = value < OutpaintLayoutPolicy.MAX_SIDE_MARGIN,
                ) { onStep(64) }
            }
        }
    }
}

@Composable
private fun StepChipButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.xs),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        modifier = Modifier
            .size(width = 28.dp, height = 28.dp)
            .clip(RoundedCornerShape(NekoRadius.xs))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private val OUTPAINT_PRESETS = listOf(
    OutpaintTargetPreset.RATIO_16_9 to R.string.outpaint_preset_16_9,
    OutpaintTargetPreset.RATIO_9_16 to R.string.outpaint_preset_9_16,
    OutpaintTargetPreset.RATIO_1_1 to R.string.outpaint_preset_1_1,
    OutpaintTargetPreset.PAD_128 to R.string.outpaint_preset_pad_128,
    OutpaintTargetPreset.PAD_256 to R.string.outpaint_preset_pad_256,
    OutpaintTargetPreset.RESET to R.string.outpaint_preset_reset,
)

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun OutpaintVisualCardPreview() {
    val binding = OutpaintBinding(
        nodeId = "11",
        leftId = "11:left",
        topId = "11:top",
        rightId = "11:right",
        bottomId = "11:bottom",
        featheringId = "11:feathering",
        sourceImageCandidateId = "10:image",
    )
    val candidates = listOf(
        ParameterCandidate(id = "11:left", nodeId = "11", inputName = "left", label = "左", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "256", classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:top", nodeId = "11", inputName = "top", label = "上", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "0", classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:right", nodeId = "11", inputName = "right", label = "右", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "256", classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:bottom", nodeId = "11", inputName = "bottom", label = "下", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "0", classType = "ImagePadForOutpaint"),
        ParameterCandidate(id = "11:feathering", nodeId = "11", inputName = "feathering", label = "羽化", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "40", classType = "ImagePadForOutpaint"),
    )
    NekoPaintTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            OutpaintVisualCard(
                binding = binding,
                candidates = candidates,
                sourcePreviewUrl = null,
                dimensionReader = null,
                onBatchValueChange = {},
            )
        }
    }
}
