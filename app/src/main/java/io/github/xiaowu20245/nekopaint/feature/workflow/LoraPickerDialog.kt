package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme

private const val FOLDER_FILTER_ALL = "__ALL__"
private const val FOLDER_FILTER_ROOT = "__ROOT__"

@Composable
internal fun LoraPickerDialog(
    title: String,
    options: List<String>,
    selectedFiles: Set<String> = emptySet(),
    optionsSource: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    initialQuery: String = "",
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var selectedFolder by remember { mutableStateOf(FOLDER_FILTER_ALL) }
    var manual by remember { mutableStateOf(options.isEmpty()) }
    var manualText by remember { mutableStateOf("") }

    // 打开弹窗时列表可能仍在加载；一旦加载到候选且用户未开始手动输入，自动切回列表。
    LaunchedEffect(options.isNotEmpty()) {
        if (options.isNotEmpty() && manual && manualText.isBlank()) {
            manual = false
        }
    }

    val folders = remember(options) {
        options.map { it.folderName() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val hasRootItems = remember(options) {
        options.any { it.folderName().isBlank() }
    }
    LaunchedEffect(folders) {
        if (selectedFolder != FOLDER_FILTER_ALL &&
            selectedFolder != FOLDER_FILTER_ROOT &&
            selectedFolder !in folders
        ) {
            selectedFolder = FOLDER_FILTER_ALL
        }
    }

    val filtered = remember(options, query, selectedFolder) {
        val term = query.trim()
        options.filter { file ->
            val folderMatched = when (selectedFolder) {
                FOLDER_FILTER_ALL -> true
                FOLDER_FILTER_ROOT -> file.folderName().isBlank()
                else -> file.folderName() == selectedFolder
            }
            val queryMatched = term.isEmpty() || file.contains(term, ignoreCase = true)
            folderMatched && queryMatched
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LoraPickerHeader(
                    title = title,
                    totalCount = options.size,
                    optionsSource = optionsSource,
                    refreshing = refreshing,
                    onRefresh = onRefresh,
                )

                if (!manual) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(NekoRadius.md),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        placeholder = { Text(stringResource(R.string.workflow_lora_search_hint)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(
                                            R.string.workflow_lora_clear_search,
                                        ),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )

                    if (folders.isNotEmpty()) {
                        LoraFolderFilterRow(
                            folders = folders,
                            hasRootItems = hasRootItems,
                            selectedFolder = selectedFolder,
                            onSelect = { selectedFolder = it },
                        )
                    }

                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .nekoVerticalScrollbar(
                                state = listState,
                                topPadding = 4.dp,
                                bottomPadding = 4.dp,
                            ),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it }) { file ->
                            LoraPickerItem(
                                file = file,
                                alreadyAdded = file in selectedFiles,
                                onClick = { onPick(file) },
                            )
                        }
                        if (filtered.isEmpty()) {
                            item("empty") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(NekoRadius.md),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                ) {
                                    Text(
                                        text = stringResource(R.string.workflow_lora_pick_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(NekoRadius.md),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.workflow_lora_manual_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = manualText,
                                onValueChange = { manualText = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(NekoRadius.md),
                                label = { Text(stringResource(R.string.workflow_lora_file)) },
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (options.isNotEmpty()) {
                        TextButton(onClick = { manual = !manual }) {
                            Text(
                                stringResource(
                                    if (manual) {
                                        R.string.workflow_lora_back_to_list
                                    } else {
                                        R.string.workflow_lora_manual
                                    },
                                ),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        if (manual) {
                            Button(
                                onClick = { onPick(manualText.trim()) },
                                enabled = manualText.isNotBlank(),
                            ) {
                                Text(stringResource(R.string.workflow_lora_use))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoraPickerHeader(
    title: String,
    totalCount: Int,
    optionsSource: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (totalCount > 0) {
                    Surface(
                        shape = NekoShape.pill,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.workflow_lora_options_count, totalCount),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            LoraRefreshButton(
                refreshing = refreshing,
                onClick = onRefresh,
            )
        }
        LoraSourceIndicator(
            optionsSource = optionsSource,
            refreshing = refreshing,
        )
    }
}

@Composable
internal fun LoraSourceIndicator(
    optionsSource: String?,
    refreshing: Boolean,
) {
    val text = when {
        refreshing -> stringResource(R.string.workflow_lora_refreshing)
        optionsSource != null -> stringResource(loraSourceRes(optionsSource))
        else -> null
    } ?: return
    val dotColor = when {
        refreshing -> MaterialTheme.colorScheme.primary
        optionsSource == "NETWORK" -> NekoTheme.colors.success
        optionsSource == "CACHE" -> MaterialTheme.colorScheme.secondary
        else -> NekoTheme.colors.warning
    }
    val textColor = when {
        refreshing || optionsSource == "NETWORK" || optionsSource == "CACHE" ->
            MaterialTheme.colorScheme.onSurfaceVariant

        else -> NekoTheme.colors.warning
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
        )
    }
}

@Composable
private fun LoraFolderFilterRow(
    folders: List<String>,
    hasRootItems: Boolean,
    selectedFolder: String,
    onSelect: (String) -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(
            selected = selectedFolder == FOLDER_FILTER_ALL,
            onClick = { onSelect(FOLDER_FILTER_ALL) },
            colors = chipColors,
            border = null,
            label = { Text(stringResource(R.string.workflow_lora_folder_all)) },
        )
        if (hasRootItems) {
            FilterChip(
                selected = selectedFolder == FOLDER_FILTER_ROOT,
                onClick = { onSelect(FOLDER_FILTER_ROOT) },
                colors = chipColors,
                border = null,
                label = { Text(stringResource(R.string.workflow_lora_folder_root)) },
            )
        }
        folders.forEach { folder ->
            FilterChip(
                selected = selectedFolder == folder,
                onClick = { onSelect(folder) },
                colors = chipColors,
                border = null,
                label = {
                    Text(
                        text = folder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
private fun LoraPickerItem(
    file: String,
    alreadyAdded: Boolean,
    onClick: () -> Unit,
) {
    val name = file.displayName()
    val stem = name.substringBeforeLast('.', name)
    val ext = name.substringAfterLast('.', "").takeIf { it != name && it.isNotBlank() }
    val folder = file.folderName()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NekoRadius.md))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(NekoRadius.md),
        color = if (alreadyAdded) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (alreadyAdded) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stem,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (alreadyAdded) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (folder.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(NekoRadius.xs),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = folder,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    ext?.let { suffix ->
                        Text(
                            text = ".$suffix",
                            style = NekoMonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (alreadyAdded) {
                Surface(
                    shape = NekoShape.pill,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.workflow_lora_added_badge),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoraPickerDialogPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        LoraPickerDialog(
            title = "选择 LoRA",
            options = listOf(
                "Anima\\anima-highres-aesthetic-boost.safetensors",
                "Anima\\加速lora\\anima-turbo-lora-v0.1.safetensors",
                "Nachoneko_IL.safetensors",
            ),
            selectedFiles = setOf("Anima\\anima-highres-aesthetic-boost.safetensors"),
            optionsSource = "NETWORK",
            refreshing = false,
            onRefresh = {},
            onDismiss = {},
            onPick = {},
        )
    }
}
