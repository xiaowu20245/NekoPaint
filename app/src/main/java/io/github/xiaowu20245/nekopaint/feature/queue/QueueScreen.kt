package io.github.xiaowu20245.nekopaint.feature.queue

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueItem
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.data.repository.TaskStatus
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoEmptyState
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoIconButton
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusBadge
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusMapper
import io.github.xiaowu20245.nekopaint.core.ui.component.icon
import io.github.xiaowu20245.nekopaint.core.ui.component.label
import io.github.xiaowu20245.nekopaint.core.ui.component.tone
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
fun QueueScreen(
    onOpenHistory: () -> Unit = {},
    onOpenWorkflows: () -> Unit = {},
    onOpenWorkflow: (String) -> Unit = {},
    onOpenServer: () -> Unit = {},
    onTopBarIconActionsChange: (List<NekoTopBarIconAction>) -> Unit = {},
    embeddedInTasks: Boolean = false,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: QueueViewModel = viewModel(
        factory = QueueViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var interruptTarget by remember { mutableStateOf<QueueItem?>(null) }
    var deleteTarget by remember { mutableStateOf<QueueItem?>(null) }
    val queueErrorMessage = state.error?.asString()

    if (embeddedInTasks) {
        val refreshDescription = stringResource(R.string.queue_refresh)
        DisposableEffect(state.refreshing, refreshDescription) {
            onTopBarIconActionsChange(
                listOf(
                    NekoTopBarIconAction(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = refreshDescription,
                        enabled = !state.refreshing,
                        onClick = viewModel::refresh,
                    ),
                ),
            )
            onDispose {
                onTopBarIconActionsChange(emptyList())
            }
        }
    }

    LaunchedEffect(viewModel) {
        snapshotFlow { state.actionError }
            .filterNotNull()
            .collect { error ->
                viewModel.clearActionError()
                snackbarHostState.showSnackbar(
                    resources.getString(R.string.queue_action_error, error.asString(context)),
                )
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.localNotice }
            .filterNotNull()
            .collect { notice ->
                viewModel.clearLocalNotice()
                snackbarHostState.showSnackbar(queueNoticeMessage(notice, context))
            }
    }

    val currentConnection by rememberUpdatedState(state.connection)
    LaunchedEffect(lifecycleOwner, state.configured) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!state.configured) {
                return@repeatOnLifecycle
            }
            delay(250)
            var offlineAttempt = 0
            while (isActive) {
                viewModel.refreshSilently()
                val connection = currentConnection
                delay(QueueOfflineBackoffPolicy.delayMs(connection, offlineAttempt))
                offlineAttempt = QueueOfflineBackoffPolicy.nextAttempt(connection, offlineAttempt)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nekoVerticalScrollbar(
                    state = listState,
                    topPadding = 8.dp,
                    bottomPadding = 16.dp,
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = if (embeddedInTasks) 8.dp else 16.dp,
                bottom = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (embeddedInTasks) {
                if (state.connection != ComfyConnectionState.Unconfigured &&
                    (state.connection != ComfyConnectionState.Online || state.error != null)
                ) {
                    item {
                        CompactQueueNoticeStrip(
                            connection = state.connection,
                            errorText = queueErrorMessage,
                        )
                    }
                }
            } else {
                item {
                    QueueStatusHeader(
                        connection = state.connection,
                        queueRemaining = state.queueRemaining,
                        error = state.error,
                        refreshing = state.refreshing,
                        onRefresh = viewModel::refresh,
                        onOpenHistory = onOpenHistory,
                    )
                }
            }

            state.recordWriteError?.let { writeError ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.queue_record_write_error,
                                writeError,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            if (state.configured) {
                state.latestTask?.let { lastTask ->
                    item(key = "last_task_quick_action") {
                        LastTaskQuickActionCard(
                            task = lastTask,
                            regenerating = state.regenerating,
                            onRegenerate = viewModel::regenerateLast,
                            onEdit = { viewModel.editLastTask(onOpenWorkflow) },
                        )
                    }
                }
            }

            val localPending = state.tasks.filter { TaskStatus.isLocalPending(it.status) }
            if (localPending.isNotEmpty()) {
                item {
                    Text(
                        text = "${stringResource(R.string.queue_local_pending)} " +
                            "(${localPending.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                }
                items(localPending, key = { it.promptId }) { task ->
                    val migratedTo = QueueMigrationPolicy.migratedTo(task, state.tasks)
                    LocalPendingCard(
                        task = task,
                        migratedTo = migratedTo,
                        retrying = state.retryingPromptId == task.promptId,
                        onRecheck = { viewModel.recheckUnknown(task) },
                        onRetry = { viewModel.retryUnknown(task) },
                    )
                }
            }

            when (state.loadState) {
                QueueLoadState.Unconfigured -> {
                    if (localPending.isEmpty()) {
                        item {
                            NekoEmptyState(
                                icon = NekoIcons.ServerRack,
                                title = stringResource(R.string.queue_unconfigured_title),
                                subtitle = stringResource(R.string.queue_unconfigured_desc),
                                actionLabel = stringResource(R.string.queue_go_server),
                                onAction = onOpenServer,
                            )
                        }
                    }
                }

                QueueLoadState.Loading -> {
                    if (localPending.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp)
                            }
                        }
                    }
                }

                QueueLoadState.Error -> {
                    if (localPending.isEmpty()) {
                        item {
                            NekoEmptyState(
                                icon = Icons.Outlined.Warning,
                                title = stringResource(R.string.queue_load_failed_title),
                                subtitle = queueErrorMessage
                                    ?: stringResource(R.string.queue_load_failed_desc),
                                actionLabel = stringResource(R.string.queue_refresh),
                                onAction = viewModel::refresh,
                            )
                        }
                    }
                }

                QueueLoadState.Refreshing,
                QueueLoadState.LoadedWithError,
                QueueLoadState.Empty,
                QueueLoadState.Loaded,
                -> {
                    val running = state.queue?.running.orEmpty()
                    val pending = state.queue?.pending.orEmpty()

                    if (running.isEmpty() && pending.isEmpty() && localPending.isEmpty()) {
                        item {
                            QueueEmptyState(
                                onPrimaryAction = if (embeddedInTasks) onOpenWorkflows else onOpenHistory,
                                actionLabel = stringResource(
                                    if (embeddedInTasks) {
                                        R.string.queue_go_workflows
                                    } else {
                                        R.string.queue_open_history
                                    },
                                ),
                            )
                        }
                    }

                    if (running.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.queue_running),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                        itemsIndexed(running, key = { _, item -> item.promptId }) { _, item ->
                            val task = state.tasks.firstOrNull { it.promptId == item.promptId }
                            val progress = state.progress[item.promptId]
                            RunningCard(
                                item = item,
                                task = task,
                                progress = progress,
                                preview = state.preview?.takeIf {
                                    state.showLivePreview && it.promptId == item.promptId
                                },
                                connection = state.connection,
                                isOwn = item.clientId != null && item.clientId == state.localClientId,
                                onInterrupt = { interruptTarget = item },
                            )
                        }
                    }

                    if (pending.isNotEmpty()) {
                        item {
                            Text(
                                text = "${stringResource(R.string.queue_pending)} (${pending.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        itemsIndexed(pending, key = { _, item -> item.promptId }) { index, item ->
                            val task = state.tasks.firstOrNull { it.promptId == item.promptId }
                            PendingCard(
                                index = index + 1,
                                item = item,
                                task = task,
                                isOwn = item.clientId != null && item.clientId == state.localClientId,
                                onDelete = { deleteTarget = item },
                            )
                        }
                    }
                }
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    interruptTarget?.let { item ->
        val isOwn = item.clientId != null && item.clientId == state.localClientId
        val targetTask = state.tasks.firstOrNull { it.promptId == item.promptId }
        val canRegenerate = QueueQuickActionPolicy.canRegenerate(targetTask)
        NekoConfirmDialog(
            title = stringResource(R.string.queue_interrupt),
            message = stringResource(
                if (isOwn) {
                    R.string.queue_interrupt_confirm
                } else {
                    R.string.queue_interrupt_other_confirm
                },
            ),
            confirmLabel = stringResource(R.string.queue_interrupt),
            onConfirm = {
                viewModel.interrupt(item.promptId)
                interruptTarget = null
            },
            secondaryLabel = if (canRegenerate) {
                stringResource(R.string.queue_interrupt_regenerate)
            } else {
                null
            },
            onSecondary = if (canRegenerate && targetTask != null) {
                {
                    viewModel.interruptAndRegenerate(item.promptId, targetTask)
                    interruptTarget = null
                }
            } else {
                null
            },
            secondaryDestructive = false,
            onDismiss = { interruptTarget = null },
        )
    }

    deleteTarget?.let { item ->
        val isOwn = item.clientId != null && item.clientId == state.localClientId
        NekoConfirmDialog(
            title = stringResource(R.string.queue_delete),
            message = stringResource(
                if (isOwn) {
                    R.string.queue_delete_confirm
                } else {
                    R.string.queue_delete_other_confirm
                },
            ),
            confirmLabel = stringResource(R.string.queue_delete),
            onConfirm = {
                viewModel.deletePending(item.promptId)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

private fun queueNoticeMessage(
    notice: QueueNotice,
    context: android.content.Context,
): String = when (notice) {
    is QueueNotice.Text -> notice.value
    is QueueNotice.Message -> notice.value.asString(context)
    is QueueNotice.Submitted -> buildString {
        append(
            context.getString(
                R.string.queue_retry_submitted,
                notice.promptId.take(8),
            ),
        )
        notice.warning?.let { warning ->
            append("；").append(warning.asString(context))
        }
    }
    is QueueNotice.Regenerated -> buildString {
        append(
            context.getString(
                R.string.queue_regenerated_submitted,
                notice.promptId.take(8),
            ),
        )
        notice.warning?.let { warning ->
            append("；").append(warning.asString(context))
        }
    }
    is QueueNotice.InterruptRegenerated -> buildString {
        append(
            context.getString(
                R.string.queue_interrupt_regenerated,
                notice.promptId.take(8),
            ),
        )
        notice.warning?.let { warning ->
            append("；").append(warning.asString(context))
        }
    }
    is QueueNotice.InterruptFailed -> context.getString(
        R.string.queue_interrupt_regenerate_failed,
        notice.message.asString(context),
    )
    is QueueNotice.Unknown -> context.getString(
        R.string.queue_retry_unknown,
        notice.message.asString(context),
        notice.promptId.take(8),
    )
}

@Composable
private fun CompactQueueNoticeStrip(
    connection: ComfyConnectionState,
    errorText: String?,
) {
    val status = NekoStatusMapper.connection(connection, hasError = errorText != null)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.md),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NekoStatusBadge(
                text = status.label(),
                tone = status.tone(),
                icon = status.icon(),
            )
            Text(
                text = errorText ?: stringResource(R.string.queue_realtime_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = if (errorText != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QueueStatusHeader(
    connection: ComfyConnectionState,
    queueRemaining: Int,
    error: NekoMessage?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val errorText = error?.asString()
    val status = NekoStatusMapper.connection(connection, hasError = error != null)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 连接状态胶囊：可压缩、单行省略，优先保证右侧按钮不换行
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NekoStatusBadge(
                        text = status.label(),
                        tone = status.tone(),
                        icon = status.icon(),
                    )
                }

                if (refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                }

                NekoIconButton(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.queue_refresh),
                    onClick = onRefresh,
                )

                FilledTonalButton(
                    onClick = onOpenHistory,
                    shape = NekoShape.pill,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(
                        imageVector = NekoIcons.Timeline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.queue_open_history),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.queue_remaining, queueRemaining),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.queue_description),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (connection != ComfyConnectionState.Online &&
                connection != ComfyConnectionState.Unconfigured
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.queue_realtime_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            if (connection != ComfyConnectionState.Unconfigured) {
                errorText?.let { message ->
                    Text(
                        text = stringResource(R.string.queue_error, message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}


@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun QueueScreenPreview() {
    NekoPaintTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            QueueStatusHeader(
                connection = ComfyConnectionState.Offline,
                queueRemaining = 0,
                error = null,
                refreshing = false,
                onRefresh = {},
                onOpenHistory = {},
            )
            QueueEmptyState(onPrimaryAction = {})
        }
    }
}
