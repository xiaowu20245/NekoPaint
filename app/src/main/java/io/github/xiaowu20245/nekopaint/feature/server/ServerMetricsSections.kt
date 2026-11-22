package io.github.xiaowu20245.nekopaint.feature.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.ConnectionSnapshot
import io.github.xiaowu20245.nekopaint.core.model.GpuInfo
import io.github.xiaowu20245.nekopaint.core.model.ServerStats
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoIconSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import kotlin.math.roundToInt
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize

@Composable
internal fun ConnectionTestSuccessBanner(snapshot: ConnectionSnapshot) {
    val colors = NekoTheme.colors
    val version = snapshot.stats.comfyUiVersion ?: stringResource(R.string.server_unknown)
    val gpu = snapshot.stats.devices.firstOrNull()?.let { parseGpuName(it.name).model }
    val versionText = stringResource(R.string.server_test_success_version, version)
    val detail = if (gpu != null) {
        stringResource(R.string.server_test_success_detail, versionText, gpu)
    } else {
        versionText
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = colors.successContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = colors.success,
                modifier = Modifier.size(NekoIconSize.sm),
            )
            Column(verticalArrangement = Arrangement.spacedBy(NekoSpacing.xxs)) {
                Text(
                    text = stringResource(R.string.server_test_success, snapshot.latencyMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.onSuccessContainer,
                )
                Text(
                    text = detail,
                    style = NekoMonoSmall,
                    color = colors.onSuccessContainer,
                )
            }
        }
    }
}

@Composable
internal fun ConnectionTestFailureBanner(error: ServerError) {
    val colors = NekoTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = colors.dangerContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Warning,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(NekoIconSize.sm),
            )
            Column(verticalArrangement = Arrangement.spacedBy(NekoSpacing.xxs)) {
                Text(
                    text = stringResource(R.string.server_test_failure),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.onDangerContainer,
                )
                Text(
                    text = stringResource(error.messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onDangerContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CollapsedMetrics(snapshot: ConnectionSnapshot) {
    val gpu = snapshot.stats.devices.firstOrNull()
    val stacked = LocalDensity.current.fontScale >= 1.5f
    BoxWithConstraints {
        // 列宽不足时缩小字号与图标；1.0x 保持三项单行，大字体允许 FlowRow 换行。
        val compact = maxWidth < 160.dp
        val style = if (compact) {
            MaterialTheme.typography.bodySmall.copy(fontSize = NekoFontSize.micro)
        } else {
            MaterialTheme.typography.bodySmall
        }
        val iconSize = if (compact) 12.dp else NekoIconSize.xs
        val itemGap = if (compact) 1.dp else 2.dp
        val rowSpacing = if (compact) 2.dp else 4.dp
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            horizontalArrangement = Arrangement.spacedBy(rowSpacing),
        ) {
            gpu?.let {
                val parts = parseGpuName(it.name)
                MetricIconText(
                    icon = NekoIcons.Chip,
                    text = parts.model,
                    iconTint = MaterialTheme.colorScheme.primary,
                    style = style,
                    iconSize = iconSize,
                    itemGap = itemGap,
                    maxLines = if (stacked) 2 else 1,
                )
                MetricIconText(
                    icon = NekoIcons.MemoryStick,
                    text = stringResource(
                        R.string.server_vram_percent_short,
                        (it.vramUsedFraction.coerceIn(0f, 1f) * 100).roundToInt(),
                    ),
                    iconTint = NekoTheme.colors.success,
                    style = style,
                    iconSize = iconSize,
                    itemGap = itemGap,
                    maxLines = if (stacked) 2 else 1,
                )
            }
            MetricIconText(
                icon = NekoIcons.Stopwatch,
                text = stringResource(R.string.server_latency, snapshot.latencyMs),
                style = style,
                iconSize = iconSize,
                itemGap = itemGap,
                maxLines = if (stacked) 2 else 1,
            )
        }
    }
}

@Composable
private fun MetricIconText(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: androidx.compose.ui.graphics.Color? = null,
    style: TextStyle,
    iconSize: Dp,
    itemGap: Dp,
    maxLines: Int = 1,
) {
    Row(
        modifier = Modifier.wrapContentWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(itemGap),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(iconSize),
        )
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun GpuSection(snapshot: ConnectionSnapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm)) {
        if (snapshot.stats.devices.isEmpty()) {
            Text(
                text = stringResource(R.string.server_no_gpu),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            snapshot.stats.devices.forEach { gpu ->
                GpuCard(gpu)
            }
        }
    }
}

@Composable
private fun GpuCard(gpu: GpuInfo) {
    val usedFraction = gpu.vramUsedFraction.coerceIn(0f, 1f)
    val percent = (usedFraction * 100).roundToInt()
    val semantic = NekoTheme.colors
    val progressColor = when {
        usedFraction < 0.7f -> semantic.success
        usedFraction <= 0.9f -> semantic.warning
        else -> semantic.danger
    }
    val nameParts = parseGpuName(gpu.name)
    val stacked = LocalDensity.current.fontScale >= 1.5f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(NekoSpacing.cardPaddingCompact),
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = NekoIcons.Chip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(NekoIconSize.sm),
                )
                Spacer(Modifier.width(NekoSpacing.xxs))
                Text(
                    text = stringResource(
                        R.string.server_gpu_header,
                        nameParts.full.removeSuffix(" GPU"),
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = NekoFontSize.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = if (stacked) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                nameParts.cuda?.let { cuda ->
                    Spacer(Modifier.width(NekoSpacing.xs))
                    Text(
                        text = cuda,
                        style = NekoMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = NekoIcons.MemoryStick,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(NekoIconSize.xs),
                )
                Spacer(Modifier.width(NekoSpacing.xxs))
                Text(
                    text = stringResource(
                        R.string.server_vram_detail,
                        formatBytes(gpu.vramUsed),
                        formatBytes(gpu.vramTotal),
                        formatBytes(gpu.vramFree),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (stacked) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(NekoSpacing.xs))
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleSmall,
                    color = progressColor,
                )
            }
            LinearProgressIndicator(
                progress = { usedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(NekoRadius.xs)),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}

private data class GpuNameParts(
    val full: String,
    val model: String,
    val cuda: String?,
)

private fun parseGpuName(raw: String?): GpuNameParts {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) {
        return GpuNameParts(
            full = "GPU",
            model = "GPU",
            cuda = null,
        )
    }
    val prefix = Regex("^(cuda:\\d+)").find(value)?.value
    val full = value
        .replace(Regex("^cuda:\\d+\\s*"), "")
        .replace(Regex("\\s*:\\s*cudaMallocAsync\\s*$", RegexOption.IGNORE_CASE), "")
        .trim()
        .ifBlank { value }
    val short = full
        .removePrefix("NVIDIA GeForce ")
        .removeSuffix(" GPU")
        .trim()
        .ifBlank { full }
    val model = Regex("RTX\\s*\\d{4}").find(full)?.value ?: short
    return GpuNameParts(full = full, model = model, cuda = prefix)
}

@Composable
internal fun SystemSection(
    stats: ServerStats,
    onShowLaunchArgs: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(NekoSpacing.cardPaddingCompact),
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = NekoIcons.Display,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(NekoIconSize.sm),
                )
                Spacer(Modifier.width(NekoSpacing.xxs))
                Text(
                    text = stringResource(R.string.server_system_title),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = NekoFontSize.body,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onShowLaunchArgs,
                    shape = RoundedCornerShape(NekoRadius.sm),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = 0.8f,
                        ),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Icon(
                        imageVector = NekoIcons.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(NekoIconSize.xs),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.server_launch_args),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = NekoFontSize.label,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SystemMetric(
                    icon = NekoIcons.Display,
                    label = "OS",
                    value = stats.os ?: stringResource(R.string.server_unknown),
                    modifier = Modifier.weight(1f),
                )
                SystemMetric(
                    icon = NekoIcons.Terminal,
                    label = "ComfyUI",
                    value = stats.comfyUiVersion ?: stringResource(R.string.server_unknown),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SystemMetric(
                    icon = NekoIcons.Code,
                    label = "Python",
                    value = shortPythonVersion(stats.pythonVersion)
                        ?: stringResource(R.string.server_unknown),
                    modifier = Modifier.weight(1f),
                )
                SystemMetric(
                    icon = NekoIcons.Chip,
                    label = "PyTorch",
                    value = stats.pytorchVersion ?: stringResource(R.string.server_unknown),
                    modifier = Modifier.weight(1f),
                )
            }
            stats.ramTotal?.let { total ->
                val used = (total - (stats.ramFree ?: 0L)).coerceAtLeast(0L)
                Surface(
                    shape = RoundedCornerShape(NekoRadius.sm),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = NekoSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
                        ) {
                            Icon(
                                imageVector = NekoIcons.MemoryStick,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(NekoIconSize.xs),
                            )
                            Text(
                                text = stringResource(R.string.server_system_memory),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${formatBytes(used)} / ${formatBytes(total)}",
                            style = NekoMonoSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val stacked = LocalDensity.current.fontScale >= 1.5f
    Surface(
        shape = RoundedCornerShape(NekoRadius.sm),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        if (stacked) {
            // 大字体下版本号容易超出一行，改为上下排布并允许两行。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SystemMetricLabel(icon = icon, label = label)
                Text(
                    text = value,
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SystemMetricLabel(icon = icon, label = label)
                Text(
                    text = value,
                    style = NekoMonoSmall.copy(fontSize = NekoFontSize.caption),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SystemMetricLabel(
    icon: ImageVector,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(NekoIconSize.xs),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun shortPythonVersion(value: String?): String? = value
    ?.substringBefore(' ')
    ?.substringBefore('(')
    ?.trim()
    ?.takeIf { it.isNotBlank() }

internal fun formatArgv(argv: List<String>): String = argv
    .mapIndexed { index, arg ->
        if (index == 0) {
            arg.substringAfterLast('/').substringAfterLast('\\')
        } else {
            arg
        }
    }
    .joinToString("\n")
