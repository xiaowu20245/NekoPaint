package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.AreaCompositionBinding
import io.github.xiaowu20245.nekopaint.core.workflow.AreaCompositionPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.AreaNodeBinding
import io.github.xiaowu20245.nekopaint.core.workflow.AreaSplitOrientation
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 双区构图（两个 ConditioningSetArea）的可视化布局卡片，屏蔽复杂像素坐标并随画布尺寸联动。
 */
@Composable
internal fun AreaCompositionCard(
    binding: AreaCompositionBinding,
    candidates: List<ParameterCandidate>,
    onBatchValueChange: (Map<String, String>) -> Unit,
) {
    val areaState = remember(binding, candidates) {
        AreaCompositionPolicy.readState(binding, candidates)
    }

    fun applyLayout(
        orientation: AreaSplitOrientation = areaState.orientation,
        splitFraction: Float = areaState.splitFraction,
        overlap: Boolean = areaState.overlap,
        strength: Double? = null,
    ) {
        onBatchValueChange(
            AreaCompositionPolicy.computeUpdates(
                binding = binding,
                canvasWidth = areaState.canvasWidth,
                canvasHeight = areaState.canvasHeight,
                orientation = orientation,
                splitFraction = splitFraction,
                overlap = overlap,
                strength = strength,
            ),
        )
    }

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
                    text = stringResource(R.string.area_visual_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "#${binding.areaA.nodeId}, #${binding.areaB.nodeId}",
                    style = NekoMonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 比例预览画布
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
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ratio = (areaState.canvasWidth.toFloat() / areaState.canvasHeight.toFloat())
                            .coerceIn(0.4f, 2.5f)
                        val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 2f
                        val canvasMod = if (boxRatio > ratio) {
                            Modifier
                                .height(136.dp)
                                .aspectRatio(ratio)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                        }

                        val colorA = MaterialTheme.colorScheme.primary
                        val colorB = MaterialTheme.colorScheme.tertiary
                        Box(
                            modifier = canvasMod
                                .clip(RoundedCornerShape(NekoRadius.smPlus))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(NekoRadius.smPlus),
                                ),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cw = areaState.canvasWidth.toFloat().coerceAtLeast(1f)
                                val ch = areaState.canvasHeight.toFloat().coerceAtLeast(1f)
                                val aTopLeft = Offset(
                                    x = (areaState.rectA.x / cw) * size.width,
                                    y = (areaState.rectA.y / ch) * size.height,
                                )
                                val aSize = Size(
                                    width = (areaState.rectA.width / cw) * size.width,
                                    height = (areaState.rectA.height / ch) * size.height,
                                )
                                drawRect(
                                    color = colorA.copy(alpha = 0.24f),
                                    topLeft = aTopLeft,
                                    size = aSize,
                                )
                                drawRect(
                                    color = colorA.copy(alpha = 0.7f),
                                    topLeft = aTopLeft,
                                    size = aSize,
                                    style = Stroke(width = 2f),
                                )

                                val bTopLeft = Offset(
                                    x = (areaState.rectB.x / cw) * size.width,
                                    y = (areaState.rectB.y / ch) * size.height,
                                )
                                val bSize = Size(
                                    width = (areaState.rectB.width / cw) * size.width,
                                    height = (areaState.rectB.height / ch) * size.height,
                                )
                                drawRect(
                                    color = colorB.copy(alpha = 0.24f),
                                    topLeft = bTopLeft,
                                    size = bSize,
                                )
                                drawRect(
                                    color = colorB.copy(alpha = 0.7f),
                                    topLeft = bTopLeft,
                                    size = bSize,
                                    style = Stroke(width = 2f),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AreaTagBadge(
                                    text = stringResource(R.string.area_label_a),
                                    containerColor = colorA.copy(alpha = 0.85f),
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                )
                                AreaTagBadge(
                                    text = stringResource(R.string.area_label_b),
                                    containerColor = colorB.copy(alpha = 0.85f),
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(
                            R.string.area_visual_canvas_summary,
                            areaState.canvasWidth,
                            areaState.canvasHeight,
                        ),
                        style = NekoMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 方向 + 过渡开关
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = areaState.orientation == AreaSplitOrientation.HORIZONTAL,
                    onClick = { applyLayout(orientation = AreaSplitOrientation.HORIZONTAL) },
                    label = { Text(stringResource(R.string.area_orient_horizontal)) },
                )
                FilterChip(
                    selected = areaState.orientation == AreaSplitOrientation.VERTICAL,
                    onClick = { applyLayout(orientation = AreaSplitOrientation.VERTICAL) },
                    label = { Text(stringResource(R.string.area_orient_vertical)) },
                )
                FilterChip(
                    selected = areaState.overlap,
                    onClick = { applyLayout(overlap = !areaState.overlap) },
                    label = { Text(stringResource(R.string.area_overlap_toggle)) },
                )
            }

            // 分割比例滑块 + 快捷比例
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val leftPct = (areaState.splitFraction * 100f).roundToInt()
                    val rightPct = 100 - leftPct
                    Text(
                        text = "${stringResource(R.string.area_split_label)} $leftPct% / $rightPct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0.35f to "35:65",
                            0.5f to stringResource(R.string.area_split_even),
                            0.65f to "65:35",
                        ).forEach { (ratioVal, ratioText) ->
                            val selected = abs(areaState.splitFraction - ratioVal) < 0.03f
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
                                    .clip(NekoShape.pill)
                                    .clickable(role = Role.Button) {
                                        applyLayout(splitFraction = ratioVal)
                                    },
                            ) {
                                Text(
                                    text = ratioText,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                Slider(
                    value = areaState.splitFraction,
                    onValueChange = { next -> applyLayout(splitFraction = next) },
                    valueRange = 0.25f..0.75f,
                )
            }

            // 区域权重强度
            if (binding.areaA.strengthId != null || binding.areaB.strengthId != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.area_strength_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(0.8, 1.0, 1.2).forEach { s ->
                        FilterChip(
                            selected = abs(areaState.strength - s) < 0.02,
                            onClick = { applyLayout(strength = s) },
                            label = { Text("$s") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaTagBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = NekoShape.pill,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun AreaCompositionCardPreview() {
    val binding = AreaCompositionBinding(
        areaA = AreaNodeBinding("12", "12:x", "12:y", "12:width", "12:height", "12:strength"),
        areaB = AreaNodeBinding("13", "13:x", "13:y", "13:width", "13:height", "13:strength"),
        canvasWidthId = "5:width",
        canvasHeightId = "5:height",
    )
    val candidates = listOf(
        ParameterCandidate(id = "5:width", nodeId = "5", inputName = "width", label = "宽度", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "1152", classType = "EmptyLatentImage"),
        ParameterCandidate(id = "5:height", nodeId = "5", inputName = "height", label = "高度", type = ParameterType.INT, group = ParameterGroup.IMAGE, value = "896", classType = "EmptyLatentImage"),
        ParameterCandidate(id = "12:x", nodeId = "12", inputName = "x", label = "X", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:y", nodeId = "12", inputName = "y", label = "Y", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:width", nodeId = "12", inputName = "width", label = "W", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "640", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:height", nodeId = "12", inputName = "height", label = "H", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "896", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "12:strength", nodeId = "12", inputName = "strength", label = "S", type = ParameterType.FLOAT, group = ParameterGroup.ADVANCED, value = "1.0", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:x", nodeId = "13", inputName = "x", label = "X", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "512", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:y", nodeId = "13", inputName = "y", label = "Y", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "0", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:width", nodeId = "13", inputName = "width", label = "W", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "640", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:height", nodeId = "13", inputName = "height", label = "H", type = ParameterType.INT, group = ParameterGroup.ADVANCED, value = "896", classType = "ConditioningSetArea"),
        ParameterCandidate(id = "13:strength", nodeId = "13", inputName = "strength", label = "S", type = ParameterType.FLOAT, group = ParameterGroup.ADVANCED, value = "1.0", classType = "ConditioningSetArea"),
    )
    NekoPaintTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AreaCompositionCard(
                binding = binding,
                candidates = candidates,
                onBatchValueChange = {},
            )
        }
    }
}
