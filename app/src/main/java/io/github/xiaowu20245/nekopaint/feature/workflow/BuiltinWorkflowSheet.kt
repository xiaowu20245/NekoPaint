package io.github.xiaowu20245.nekopaint.feature.workflow

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitecture
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitectureSupport
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowCategory
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowDifficulty
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkflowAddChoiceSheet(
    onSelectBuiltin: () -> Unit,
    onSelectImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.workflow_add_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            WorkflowAddOptionCard(
                icon = NekoIcons.Sparkles,
                title = stringResource(R.string.workflow_add_builtin_title),
                subtitle = stringResource(R.string.workflow_add_builtin_desc),
                highlighted = true,
                onClick = onSelectBuiltin,
            )
            WorkflowAddOptionCard(
                icon = NekoIcons.WorkflowNodes,
                title = stringResource(R.string.workflow_add_import_title),
                subtitle = stringResource(R.string.workflow_add_import_desc),
                highlighted = false,
                onClick = onSelectImport,
            )
        }
    }
}

@Composable
private fun WorkflowAddOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(NekoRadius.smPlus),
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BuiltinWorkflowSheet(
    existingSourceFileNames: Set<String>,
    busy: Boolean,
    onConfirm: (List<BuiltinWorkflowSelection>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        BuiltinWorkflowSheetContent(
            existingSourceFileNames = existingSourceFileNames,
            busy = busy,
            onConfirm = onConfirm,
        )
    }
}

internal enum class BuiltinTabQuickAction {
    SELECT_UNADDED,
    SELECT_ALL_TAB,
    CLEAR_TAB,
}

internal fun resolveBuiltinTabQuickAction(
    tabSourceFileNames: List<String>,
    existingSourceFileNames: Set<String>,
    selectedKeys: Collection<String>,
): BuiltinTabQuickAction {
    val selectedSet = selectedKeys.toSet()
    val unaddedKeys = tabSourceFileNames.filter { it !in existingSourceFileNames }
    return if (unaddedKeys.isNotEmpty()) {
        if (unaddedKeys.all { it in selectedSet }) {
            BuiltinTabQuickAction.CLEAR_TAB
        } else {
            BuiltinTabQuickAction.SELECT_UNADDED
        }
    } else if (tabSourceFileNames.isNotEmpty() && tabSourceFileNames.all { it in selectedSet }) {
        BuiltinTabQuickAction.CLEAR_TAB
    } else {
        BuiltinTabQuickAction.SELECT_ALL_TAB
    }
}

internal fun applyBuiltinTabQuickAction(
    selectedKeys: List<String>,
    tabSourceFileNames: List<String>,
    existingSourceFileNames: Set<String>,
): List<String> {
    return when (
        resolveBuiltinTabQuickAction(
            tabSourceFileNames = tabSourceFileNames,
            existingSourceFileNames = existingSourceFileNames,
            selectedKeys = selectedKeys,
        )
    ) {
        BuiltinTabQuickAction.SELECT_UNADDED ->
            (selectedKeys + tabSourceFileNames.filter { it !in existingSourceFileNames }).distinct()

        BuiltinTabQuickAction.SELECT_ALL_TAB ->
            (selectedKeys + tabSourceFileNames).distinct()

        BuiltinTabQuickAction.CLEAR_TAB -> {
            val tabSet = tabSourceFileNames.toSet()
            selectedKeys.filterNot { it in tabSet }
        }
    }
}

internal fun toggleBuiltinSelectionKey(
    selectedKeys: List<String>,
    key: String,
): List<String> = if (key in selectedKeys) {
    selectedKeys - key
} else {
    selectedKeys + key
}

internal fun resolveBuiltinSelections(
    selectedKeys: List<String>,
    catalog: List<BuiltinWorkflowSpec> = BuiltinWorkflowCatalog.all,
    titleLookup: (BuiltinWorkflowSpec, BuiltinWorkflowArchitecture) -> String,
): List<BuiltinWorkflowSelection> {
    if (selectedKeys.isEmpty()) return emptyList()
    val byKey = buildMap {
        catalog.forEach { spec ->
            BuiltinWorkflowArchitecture.entries.forEach { architecture ->
                put(
                    BuiltinWorkflowArchitectureSupport.sourceFileNameFor(spec, architecture),
                    spec to architecture,
                )
            }
        }
    }
    return selectedKeys.mapNotNull { key ->
        val (spec, architecture) = byKey[key] ?: return@mapNotNull null
        BuiltinWorkflowSelection(
            spec = spec,
            displayName = titleLookup(spec, architecture),
            architecture = architecture,
        )
    }
}

private fun builtinSelectionTitle(
    context: Context,
    spec: BuiltinWorkflowSpec,
    architecture: BuiltinWorkflowArchitecture,
): String {
    val baseTitle = context.getString(builtinWorkflowTitleRes(spec.id))
    return if (architecture == BuiltinWorkflowArchitecture.SPLIT_DIFFUSION) {
        context.getString(R.string.workflow_builtin_split_title_suffix, baseTitle)
    } else {
        baseTitle
    }
}

@Composable
private fun BuiltinWorkflowSheetContent(
    existingSourceFileNames: Set<String>,
    busy: Boolean,
    onConfirm: (List<BuiltinWorkflowSelection>) -> Unit,
) {
    val context = LocalContext.current
    var selectedArchitecture by rememberSaveable {
        mutableStateOf(BuiltinWorkflowArchitecture.CHECKPOINT)
    }
    var selectedKeys by rememberSaveable {
        mutableStateOf(listOf<String>())
    }
    val selectedKeySet = selectedKeys.toSet()
    val grouped = BuiltinWorkflowCatalog.all.groupBy { it.category }
    val tabKeys = BuiltinWorkflowCatalog.all.map { spec ->
        BuiltinWorkflowArchitectureSupport.sourceFileNameFor(spec, selectedArchitecture)
    }
    val quickAction = resolveBuiltinTabQuickAction(
        tabSourceFileNames = tabKeys,
        existingSourceFileNames = existingSourceFileNames,
        selectedKeys = selectedKeySet,
    )
    val sheetListState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = NekoIcons.Sparkles,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.workflow_builtin_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(
                    onClick = {
                        selectedKeys = applyBuiltinTabQuickAction(
                            selectedKeys = selectedKeys,
                            tabSourceFileNames = tabKeys,
                            existingSourceFileNames = existingSourceFileNames,
                        )
                    },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(
                            when (quickAction) {
                                BuiltinTabQuickAction.SELECT_UNADDED ->
                                    R.string.workflow_builtin_select_unadded
                                BuiltinTabQuickAction.SELECT_ALL_TAB ->
                                    R.string.workflow_builtin_select_all_tab
                                BuiltinTabQuickAction.CLEAR_TAB ->
                                    R.string.workflow_builtin_clear_tab
                            },
                        ),
                    )
                }
            }
            BuiltinArchitectureSelector(
                selected = selectedArchitecture,
                onSelect = { selectedArchitecture = it },
            )
            Text(
                text = stringResource(
                    if (selectedArchitecture == BuiltinWorkflowArchitecture.SPLIT_DIFFUSION) {
                        R.string.workflow_builtin_sheet_subtitle_split
                    } else {
                        R.string.workflow_builtin_sheet_subtitle
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyColumn(
            state = sheetListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 440.dp)
                .nekoVerticalScrollbar(
                    state = sheetListState,
                    topPadding = 6.dp,
                    bottomPadding = 12.dp,
                ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BuiltinWorkflowCategory.entries.forEach { category ->
                val specs = grouped[category].orEmpty()
                if (specs.isNotEmpty()) {
                    item(key = "cat-${category.name}") {
                        Text(
                            text = stringResource(categoryLabelRes(category)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(specs, key = { "${selectedArchitecture.name}:${it.id}" }) { spec ->
                        val sourceFileName = BuiltinWorkflowArchitectureSupport.sourceFileNameFor(
                            spec = spec,
                            architecture = selectedArchitecture,
                        )
                        BuiltinWorkflowCard(
                            spec = spec,
                            alreadyAdded = sourceFileName in existingSourceFileNames,
                            selected = sourceFileName in selectedKeySet,
                            busy = busy,
                            onToggle = {
                                selectedKeys = toggleBuiltinSelectionKey(selectedKeys, sourceFileName)
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (selectedKeys.isNotEmpty()) {
                    stringResource(R.string.workflow_builtin_selected_count, selectedKeys.size)
                } else {
                    stringResource(R.string.workflow_builtin_multi_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (selectedKeys.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selectedKeys.isNotEmpty()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            )
            Button(
                onClick = {
                    val selections = resolveBuiltinSelections(selectedKeys) { spec, arch ->
                        builtinSelectionTitle(context, spec, arch)
                    }
                    if (selections.isNotEmpty()) {
                        onConfirm(selections)
                    }
                },
                enabled = selectedKeys.isNotEmpty() && !busy,
            ) {
                Text(
                    text = if (selectedKeys.isNotEmpty()) {
                        stringResource(
                            R.string.workflow_builtin_add_selected_action,
                            selectedKeys.size,
                        )
                    } else {
                        stringResource(R.string.workflow_builtin_add_action)
                    },
                )
            }
        }
    }
}

@Composable
private fun BuiltinArchitectureSelector(
    selected: BuiltinWorkflowArchitecture,
    onSelect: (BuiltinWorkflowArchitecture) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BuiltinArchitectureTab(
                title = stringResource(R.string.workflow_builtin_arch_checkpoint),
                hint = stringResource(R.string.workflow_builtin_arch_checkpoint_hint),
                selected = selected == BuiltinWorkflowArchitecture.CHECKPOINT,
                onClick = { onSelect(BuiltinWorkflowArchitecture.CHECKPOINT) },
                modifier = Modifier.weight(1f),
            )
            BuiltinArchitectureTab(
                title = stringResource(R.string.workflow_builtin_arch_split_diffusion),
                hint = stringResource(R.string.workflow_builtin_arch_split_hint),
                selected = selected == BuiltinWorkflowArchitecture.SPLIT_DIFFUSION,
                onClick = { onSelect(BuiltinWorkflowArchitecture.SPLIT_DIFFUSION) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BuiltinArchitectureTab(
    title: String,
    hint: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(NekoRadius.smPlus)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        },
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltinWorkflowCard(
    spec: BuiltinWorkflowSpec,
    alreadyAdded: Boolean,
    selected: Boolean,
    busy: Boolean,
    onToggle: () -> Unit,
) {
    val title = stringResource(builtinWorkflowTitleRes(spec.id))
    val description = stringResource(builtinWorkflowDescRes(spec.id))
    val difficultyText = stringResource(
        when (spec.difficulty) {
            BuiltinWorkflowDifficulty.BEGINNER -> R.string.workflow_builtin_diff_beginner
            BuiltinWorkflowDifficulty.INTERMEDIATE -> R.string.workflow_builtin_diff_intermediate
        },
    )
    val cardShape = RoundedCornerShape(NekoRadius.md)

    Surface(
        shape = cardShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(enabled = !busy, onClick = onToggle),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(NekoRadius.smPlus),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Icon(
                            imageVector = workflowModeIcon(spec.mode),
                            contentDescription = null,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BuiltinBadge(
                                text = difficultyText,
                                highlighted = spec.difficulty == BuiltinWorkflowDifficulty.BEGINNER,
                            )
                            BuiltinBadge(
                                text = stringResource(R.string.workflow_builtin_native_badge),
                                highlighted = false,
                            )
                            if (spec.recommendedSketch) {
                                BuiltinBadge(
                                    text = stringResource(R.string.workflow_builtin_sketch_badge),
                                    highlighted = false,
                                )
                            }
                            if (spec.recommendedMask) {
                                BuiltinBadge(
                                    text = stringResource(R.string.workflow_builtin_mask_badge),
                                    highlighted = false,
                                )
                            }
                            if (spec.recommendedOutpaint) {
                                BuiltinBadge(
                                    text = stringResource(R.string.workflow_builtin_outpaint_badge),
                                    highlighted = false,
                                )
                            }
                            if (spec.recommendedArea) {
                                BuiltinBadge(
                                    text = stringResource(R.string.workflow_builtin_area_badge),
                                    highlighted = false,
                                )
                            }
                            if (alreadyAdded) {
                                BuiltinBadge(
                                    text = stringResource(R.string.workflow_builtin_added_badge),
                                    highlighted = false,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                    enabled = !busy,
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BuiltinBadge(
    text: String,
    highlighted: Boolean,
) {
    Surface(
        shape = NekoShape.pill,
        color = if (highlighted) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (highlighted) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@StringRes
private fun categoryLabelRes(category: BuiltinWorkflowCategory): Int = when (category) {
    BuiltinWorkflowCategory.FROM_SCRATCH -> R.string.workflow_builtin_cat_scratch
    BuiltinWorkflowCategory.EDIT_REWORK -> R.string.workflow_builtin_cat_edit
    BuiltinWorkflowCategory.ENHANCE -> R.string.workflow_builtin_cat_enhance
}

@StringRes
internal fun builtinWorkflowTitleRes(id: String): Int = when (id) {
    "builtin_txt2img" -> R.string.workflow_builtin_txt2img_title
    "builtin_txt2img_hires" -> R.string.workflow_builtin_txt2img_hires_title
    "builtin_area_composition" -> R.string.workflow_builtin_area_title
    "builtin_img2img_sketch" -> R.string.workflow_builtin_img2img_title
    "builtin_inpaint" -> R.string.workflow_builtin_inpaint_title
    "builtin_outpaint" -> R.string.workflow_builtin_outpaint_title
    "builtin_upscale" -> R.string.workflow_builtin_upscale_title
    else -> R.string.workflow_builtin_txt2img_title
}

@StringRes
internal fun builtinWorkflowDescRes(id: String): Int = when (id) {
    "builtin_txt2img" -> R.string.workflow_builtin_txt2img_desc
    "builtin_txt2img_hires" -> R.string.workflow_builtin_txt2img_hires_desc
    "builtin_area_composition" -> R.string.workflow_builtin_area_desc
    "builtin_img2img_sketch" -> R.string.workflow_builtin_img2img_desc
    "builtin_inpaint" -> R.string.workflow_builtin_inpaint_desc
    "builtin_outpaint" -> R.string.workflow_builtin_outpaint_desc
    "builtin_upscale" -> R.string.workflow_builtin_upscale_desc
    else -> R.string.workflow_builtin_txt2img_desc
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun BuiltinWorkflowSheetPreview() {
    NekoPaintTheme {
        Surface {
            BuiltinWorkflowSheetContent(
                existingSourceFileNames = setOf("builtin_txt2img.api.json"),
                busy = false,
                onConfirm = { _ -> },
            )
        }
    }
}
