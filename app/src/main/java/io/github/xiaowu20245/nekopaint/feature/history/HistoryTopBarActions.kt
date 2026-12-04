package io.github.xiaowu20245.nekopaint.feature.history

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarMenuItem

/**
 * 构建历史页顶栏操作按钮集合（普通模式 / 多选模式）。
 */
internal fun buildHistoryTopBarActions(
    selectionMode: Boolean,
    allSelected: Boolean,
    selectedIds: Set<String>,
    exporting: Boolean,
    deleting: Boolean,
    refreshing: Boolean,
    searchActive: Boolean,
    selectableNotEmpty: Boolean,
    canClearHistory: Boolean,
    viewSwitchIcon: ImageVector,
    viewSwitchDescription: String,
    searchDescription: String,
    refreshDescription: String,
    moreDescription: String,
    batchSelectLabel: String,
    clearAllLabel: String,
    selectAllDescription: String,
    exportDescription: String,
    deleteDescription: String,
    deleteTint: Color,
    searchActiveTint: Color,
    doneLabel: String,
    doneDescription: String,
    onToggleAll: () -> Unit,
    onExport: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDoneSelection: () -> Unit,
    onSwitchView: () -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onStartSelection: () -> Unit,
    onRequestClear: () -> Unit,
): List<NekoTopBarIconAction> = if (selectionMode) {
    historySelectionActions(
        allSelected = allSelected,
        selectedIds = selectedIds,
        exporting = exporting,
        deleting = deleting,
        selectAllDescription = selectAllDescription,
        exportDescription = exportDescription,
        deleteDescription = deleteDescription,
        deleteTint = deleteTint,
        doneLabel = doneLabel,
        doneDescription = doneDescription,
        onToggleAll = onToggleAll,
        onExport = onExport,
        onDelete = onDeleteSelected,
        onDone = onDoneSelection,
    )
} else {
    buildList {
        add(
            NekoTopBarIconAction(
                icon = Icons.Outlined.Search,
                contentDescription = searchDescription,
                tint = if (searchActive) searchActiveTint else Color.Unspecified,
                onClick = onToggleSearch,
            ),
        )
        add(
            NekoTopBarIconAction(
                icon = viewSwitchIcon,
                contentDescription = viewSwitchDescription,
                onClick = onSwitchView,
            ),
        )
        add(
            NekoTopBarIconAction(
                icon = Icons.Outlined.Refresh,
                contentDescription = refreshDescription,
                enabled = !refreshing,
                onClick = onRefresh,
            ),
        )
        add(
            NekoTopBarIconAction(
                icon = Icons.Outlined.MoreVert,
                contentDescription = moreDescription,
                menuItems = buildList {
                    add(
                        NekoTopBarMenuItem(
                            label = batchSelectLabel,
                            enabled = selectableNotEmpty,
                            icon = Icons.Outlined.Check,
                            onClick = onStartSelection,
                        ),
                    )
                    if (canClearHistory) {
                        add(
                            NekoTopBarMenuItem(
                                label = clearAllLabel,
                                destructive = true,
                                icon = Icons.Outlined.Delete,
                                onClick = onRequestClear,
                            ),
                        )
                    }
                },
            ),
        )
    }
}
