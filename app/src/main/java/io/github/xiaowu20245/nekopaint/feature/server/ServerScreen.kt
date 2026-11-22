package io.github.xiaowu20245.nekopaint.feature.server

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.ServerProfile
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoEmptyState
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusBadge
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusMapper
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusTone
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.component.icon
import io.github.xiaowu20245.nekopaint.core.ui.component.label
import io.github.xiaowu20245.nekopaint.core.ui.component.tone
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoIconSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMonoSmall
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMotion
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoSpacing
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoFontSize
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

@Composable
fun ServerScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: ServerViewModel = viewModel(
        factory = ServerViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var deleteTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var avatarForForm by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var argvDialog by remember { mutableStateOf<List<String>?>(null) }
    var showSecurityNotice by remember { mutableStateOf(false) }
    val launchArgsCopiedMessage = stringResource(R.string.server_launch_args_copied)
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        } else {
            avatarForForm = false
        }
    }

    LaunchedEffect(
        lifecycleOwner,
        state.activeCard?.profile?.id,
        state.activeCard?.profile?.endpointKey,
    ) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(250)
            while (isActive) {
                viewModel.refreshActive()
                delay(5_000)
            }
        }
    }

    val noticeMessage = state.noticeRes?.let { stringResource(it) }
    LaunchedEffect(noticeMessage) {
        if (noticeMessage != null) {
            Toast.makeText(context, noticeMessage, Toast.LENGTH_SHORT).show()
            viewModel.consumeNotice()
        }
    }

    var manualRefreshing by remember { mutableStateOf(false) }
    val anyTesting = state.cards.any { it.isTesting }
    LaunchedEffect(anyTesting) {
        if (!anyTesting) manualRefreshing = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            PullToRefreshBox(
                isRefreshing = manualRefreshing && anyTesting,
                onRefresh = {
                    if (viewModel.refreshActive(silent = false)) {
                        manualRefreshing = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.cards.isEmpty() && !state.isFormOpen) {
                    item {
                        EmptyServers(
                            onAdd = {
                                viewModel.startAdd()
                                showSecurityNotice = true
                            },
                        )
                    }
                } else {
                    items(state.cards, key = { it.profile.id }) { card ->
                        ServerListCard(
                            card = card,
                            expanded = state.expandedId == card.profile.id,
                            isFreeing = state.freeingServerId == card.profile.id,
                            onToggle = { viewModel.toggleExpanded(card.profile.id) },
                            onRefresh = { viewModel.refreshCard(card.profile.id) },
                            onFreeMemory = { viewModel.freeMemory(card.profile.id) },
                            onEdit = { viewModel.startEdit(card.profile) },
                            onSetActive = { viewModel.setActive(card.profile) },
                            onDelete = { deleteTarget = card.profile },
                            onShowLaunchArgs = { argvDialog = it },
                        )
                    }
                }
            }
            }

            if (!state.isFormOpen && state.cards.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    // 安全提示只在首次添加（空列表）时弹出，后续添加不再重复打断。
                    onClick = viewModel::startAdd,
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.server_add)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp),
                )
            }
        }
    }

    if (state.isFormOpen) {
        Dialog(onDismissRequest = viewModel::cancelForm) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(NekoRadius.xl),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                ServerFormCard(
                    form = state.form,
                    isEdit = state.formMode == ServerFormMode.Edit,
                    isTesting = state.formTesting,
                    isSaving = state.formSaving,
                    snapshot = state.formSnapshot,
                    error = state.formError,
                    onNameChange = viewModel::onNameChange,
                    onHostChange = viewModel::onHostChange,
                    onPortChange = viewModel::onPortChange,
                    onSchemeChange = viewModel::onSchemeChange,
                    onTest = viewModel::testFormConnection,
                    onSave = viewModel::saveAndConnect,
                    onCancel = viewModel::cancelForm,
                    onPickAvatar = {
                        avatarForForm = true
                        avatarPicker.launch("image/*")
                    },
                    onClearAvatar = viewModel::clearFormAvatar,
                )
            }
        }
    }

    state.pendingEndpointChange?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::cancelEndpointChange,
            title = { Text(stringResource(R.string.server_endpoint_change_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.server_endpoint_change_message,
                        pending.oldProfile.name,
                        pending.newProfile.host,
                    ),
                )
            },
            confirmButton = {
                Button(onClick = viewModel::confirmEndpointChange) {
                    Text(stringResource(R.string.server_endpoint_change_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelEndpointChange) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deleteTarget?.let { profile ->
        NekoConfirmDialog(
            title = stringResource(R.string.server_delete_confirm_title),
            message = stringResource(R.string.server_delete_confirm_message, profile.name),
            confirmLabel = stringResource(R.string.server_delete),
            onConfirm = {
                viewModel.delete(profile)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }

    argvDialog?.let { args ->
        val formatted = formatArgv(args)
        AlertDialog(
            onDismissRequest = { argvDialog = null },
            title = { Text(stringResource(R.string.server_launch_args_title)) },
            text = {
                Text(
                    text = formatted.ifBlank {
                        stringResource(R.string.server_launch_args_empty)
                    },
                    style = NekoMonoSmall,
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("server_args", formatted),
                        )
                        Toast.makeText(
                            context,
                            launchArgsCopiedMessage,
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Text(stringResource(R.string.server_launch_args_copy))
                }
            },
            dismissButton = {
                TextButton(onClick = { argvDialog = null }) {
                    Text(stringResource(R.string.server_close))
                }
            },
        )
    }

    if (showSecurityNotice) {
        AlertDialog(
            onDismissRequest = { showSecurityNotice = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Warning,
                    contentDescription = null,
                    tint = NekoTheme.colors.warning,
                )
            },
            title = { Text(stringResource(R.string.server_security_title)) },
            text = { Text(stringResource(R.string.server_security_message)) },
            confirmButton = {
                TextButton(onClick = { showSecurityNotice = false }) {
                    Text(stringResource(R.string.server_security_ack))
                }
            },
        )
    }

    pendingCropUri?.let { uri ->
        AvatarCropDialog(
            uri = uri,
            onDismiss = {
                pendingCropUri = null
                avatarForForm = false
            },
            onCropped = { bitmap ->
                val forForm = avatarForForm
                pendingCropUri = null
                avatarForForm = false
                if (forForm) {
                    viewModel.setFormAvatar(bitmap)
                }
            },
        )
    }
}

@Composable
private fun EmptyServers(onAdd: () -> Unit) {
    NekoEmptyState(
        icon = NekoIcons.ServerRack,
        title = stringResource(R.string.server_empty_title),
        subtitle = stringResource(R.string.server_empty_desc),
        actionLabel = stringResource(R.string.server_add),
        onAction = onAdd,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerListCard(
    card: ServerCardUi,
    expanded: Boolean,
    isFreeing: Boolean = false,
    onToggle: () -> Unit,
    onRefresh: () -> Unit,
    onFreeMemory: () -> Unit = {},
    onEdit: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit,
    onShowLaunchArgs: (List<String>) -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= 1.5f
    Card(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (card.isActive) {
                lerp(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.colorScheme.primaryContainer,
                    0.22f,
                )
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = if (card.isActive) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier
                .padding(NekoSpacing.cardPadding)
                .animateContentSize(
                    animationSpec = tween(NekoMotion.StandardMs),
                ),
            verticalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ServerAvatar(
                    avatarUri = card.profile.avatarUri,
                    name = card.profile.name,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = card.profile.name.ifBlank {
                                stringResource(R.string.server_unknown)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = NekoFontSize.titleLarge,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (stacked) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (card.isActive) {
                            Spacer(Modifier.width(NekoSpacing.sm))
                            NekoStatusBadge(
                                text = stringResource(R.string.server_current),
                                tone = NekoStatusTone.NEUTRAL,
                                icon = null,
                            )
                        }
                    }
                    Text(
                        text = card.profile.toConfig().baseUrl,
                        style = NekoMonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (stacked) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    card.snapshot?.let { snapshot ->
                        if (expanded) {
                            // 延迟与更新时间是两个不可拆分的原子项；窄屏时更新时间整行下移。
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(NekoSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.wrapContentWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xxs),
                                ) {
                                    Icon(
                                        imageVector = NekoIcons.Stopwatch,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(NekoIconSize.xs),
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.server_latency,
                                            snapshot.latencyMs,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.server_last_updated,
                                        formatTime(snapshot.checkedAt),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            CollapsedMetrics(snapshot)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NekoSpacing.xs),
                ) {
                    ServerStatusColumn(card)
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Outlined.KeyboardArrowUp
                        } else {
                            Icons.Outlined.KeyboardArrowDown
                        },
                        contentDescription = stringResource(
                            if (expanded) {
                                R.string.server_collapse
                            } else {
                                R.string.server_expand
                            },
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (expanded) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = NekoSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                CardActions(
                    isActive = card.isActive,
                    isOnline = card.isOnline,
                    isTesting = card.isTesting,
                    isFreeing = isFreeing,
                    onRefresh = onRefresh,
                    onFreeMemory = onFreeMemory,
                    onEdit = onEdit,
                    onSetActive = onSetActive,
                    onDelete = onDelete,
                )

                card.error?.let { error ->
                    Text(
                        text = stringResource(error.messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (card.snapshot != null) {
                        Text(
                            text = stringResource(R.string.server_last_data),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                card.snapshot?.let { snapshot ->
                    GpuSection(snapshot)
                    SystemSection(
                        stats = snapshot.stats,
                        onShowLaunchArgs = {
                            onShowLaunchArgs(snapshot.stats.argv.orEmpty())
                        },
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardActions(
    isActive: Boolean,
    isOnline: Boolean,
    isTesting: Boolean,
    isFreeing: Boolean,
    onRefresh: () -> Unit,
    onFreeMemory: () -> Unit,
    onEdit: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (!isActive) {
            TextButton(
                onClick = onSetActive,
                enabled = !isTesting,
                shape = RoundedCornerShape(NekoRadius.sm),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(NekoIconSize.sm),
                )
                Spacer(Modifier.width(NekoSpacing.xs))
                Text(
                    text = stringResource(R.string.server_set_current),
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        TextButton(
            onClick = onRefresh,
            enabled = !isTesting,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.sm),
            )
            Spacer(Modifier.width(NekoSpacing.xs))
            Text(stringResource(R.string.server_refresh))
        }
        TextButton(
            onClick = onEdit,
            enabled = !isTesting,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.sm),
            )
            Spacer(Modifier.width(NekoSpacing.xs))
            Text(stringResource(R.string.server_edit))
        }
        if (isOnline) {
            TextButton(
                onClick = onFreeMemory,
                enabled = !isTesting && !isFreeing,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = NekoIcons.MemoryStick,
                    contentDescription = null,
                    modifier = Modifier.size(NekoIconSize.sm),
                )
                Spacer(Modifier.width(NekoSpacing.xs))
                Text(stringResource(R.string.server_free_vram))
            }
        }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = onDelete,
            enabled = !isTesting,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = null,
                modifier = Modifier.size(NekoIconSize.sm),
            )
            Spacer(Modifier.width(NekoSpacing.xs))
            Text(text = stringResource(R.string.server_delete))
        }
    }
}

@Composable
private fun ServerStatusBadge(card: ServerCardUi) {
    val status = NekoStatusMapper.server(
        isTesting = card.isTesting,
        isOnline = card.isOnline,
        hasInvalidConfig = card.error == ServerError.InvalidConfig,
        hasError = card.error != null,
    )
    NekoStatusBadge(
        text = status.label(),
        tone = status.tone(),
        icon = status.icon(),
    )
}

@Composable
private fun ServerStatusColumn(card: ServerCardUi) {
    if (card.isOnline) {
        val activeCount =
            (card.snapshot?.runningCount ?: 0) + (card.snapshot?.pendingCount ?: 0)
        val status = NekoStatusMapper.server(
            isTesting = card.isTesting,
            isOnline = true,
            hasInvalidConfig = false,
            hasError = false,
        )
        val mergedLabel = if (activeCount > 0) {
            stringResource(R.string.server_online_tasks, activeCount)
        } else {
            status.label()
        }
        NekoStatusBadge(
            text = mergedLabel,
            tone = status.tone(),
            icon = status.icon(),
        )
    } else {
        ServerStatusBadge(card)
    }
}



@Preview(showBackground = true, widthDp = 412, heightDp = 800)
@Composable
private fun ServerEmptyPreview() {
    NekoPaintTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            EmptyServers(onAdd = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun ServerCardPreview() {
    NekoPaintTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            ServerListCard(
                card = ServerCardUi(
                    profile = ServerProfile(
                        id = "preview",
                        name = "客厅主机",
                        host = "192.168.1.10",
                    ),
                    isActive = true,
                ),
                expanded = true,
                onToggle = {},
                onRefresh = {},
                onEdit = {},
                onSetActive = {},
                onDelete = {},
                onShowLaunchArgs = {},
            )
        }
    }
}
