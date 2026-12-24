package io.github.xiaowu20245.nekopaint.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ripple
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarAction
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.navigation.NekoPaintDestination
import io.github.xiaowu20245.nekopaint.core.ui.navigation.dispatchScreenBack
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme
import io.github.xiaowu20245.nekopaint.feature.settings.AppUpdateDialog
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NekoPaintApp() {
    val context = LocalContext.current
    val app = context.applicationContext as NekoPaintApplication
    val updateManager = app.container.appUpdateManager
    val updateState by updateManager.state.collectAsStateWithLifecycle()

    LaunchedEffect(updateManager) {
        // 避开冷启动首帧，延迟 2 秒静默检查更新（24h 冷却，离线静默跳过）。
        delay(2_000L)
        updateManager.checkAutomaticallyIfDue()
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = NekoPaintDestination.fromRoute(backStackEntry?.destination?.route)
    val isMainDestination = NekoPaintDestination.mainDestinations.any {
        it.route == backStackEntry?.destination?.route
    }
    var topBarAction by remember { mutableStateOf<NekoTopBarAction?>(null) }
    // 按 NavBackStackEntry.id 隔离顶栏图标操作，避免转场动画期间旧页面 onDispose 清空新页面的顶栏按钮。
    var topBarIconActionsByEntry by remember {
        mutableStateOf<Map<String, List<NekoTopBarIconAction>>>(emptyMap())
    }
    val currentEntryId = backStackEntry?.id
    val topBarIconActions = currentEntryId?.let { topBarIconActionsByEntry[it] }.orEmpty()
    var screenBackHandler by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var topBarTitle by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(backStackEntry?.destination?.route) {
        topBarTitle = null
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = topBarTitle ?: stringResource(currentDestination.labelRes),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        if (currentDestination == NekoPaintDestination.Chat) {
                            Surface(
                                shape = NekoShape.pill,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Text(
                                    text = stringResource(R.string.chat_beta),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (!isMainDestination) {
                        IconButton(
                            onClick = {
                                dispatchScreenBack(screenBackHandler) {
                                    navController.popBackStack()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    }
                },
                actions = {
                    val hideChatShortcut = currentDestination == NekoPaintDestination.Queue &&
                        topBarIconActions.size >= 3
                    if (isMainDestination && !hideChatShortcut) {
                        IconButton(
                            onClick = {
                                navController.navigate(NekoPaintDestination.Chat.route) {
                                    launchSingleTop = true
                                }
                            },
                        ) {
                            Icon(
                                imageVector = NekoIcons.Sparkles,
                                contentDescription = stringResource(R.string.chat_title),
                            )
                        }
                    }
                    topBarIconActions.forEach { action ->
                        when {
                            action.menuItems.isNotEmpty() -> NekoTopBarOverflowAction(action)
                            action.label != null -> TextButton(
                                onClick = action.onClick,
                                enabled = action.enabled,
                            ) {
                                Text(action.label)
                            }
                            action.icon != null -> IconButton(
                                onClick = action.onClick,
                                enabled = action.enabled,
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.contentDescription,
                                    tint = action.tint ?: LocalContentColor.current,
                                )
                            }
                        }
                    }
                    topBarAction?.let { action ->
                        if (action.leadingIcon != null || action.showDropdownArrow) {
                            NekoTopBarPillAction(action)
                        } else {
                            TextButton(
                                onClick = action.onClick,
                                enabled = action.enabled,
                            ) {
                                Text(action.label)
                            }
                        }
                    }
                },
            )
                if (!isMainDestination) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isMainDestination,
                enter = expandVertically(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Bottom,
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Bottom,
                ) + fadeOut(tween(140)),
            ) {
                NavigationBar {
                    NekoPaintDestination.mainDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = destination == currentDestination,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NekoPaintNavHost(
            navController = navController,
            onTopBarActionChange = { topBarAction = it },
            onTopBarIconActionsChange = { entryId, actions ->
                topBarIconActionsByEntry = if (actions.isEmpty()) {
                    topBarIconActionsByEntry - entryId
                } else {
                    topBarIconActionsByEntry + (entryId to actions)
                }
            },
            onBackHandlerChange = { screenBackHandler = it },
            onTopBarTitleChange = { topBarTitle = it },
            modifier = Modifier.padding(innerPadding),
        )
    }

    val pendingUpdate = updateState.availableUpdate
    if (updateState.dialogVisible && pendingUpdate != null) {
        AppUpdateDialog(
            update = pendingUpdate,
            downloadState = updateState.downloadState,
            onStartDownload = { updateManager.startDownload(pendingUpdate) },
            onCancelDownload = updateManager::cancelDownload,
            onIgnoreVersion = updateManager::ignoreCurrentUpdate,
            onDismiss = updateManager::dismissDialog,
        )
    }
}

@Composable
private fun NekoTopBarOverflowAction(action: NekoTopBarIconAction) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = action.enabled,
        ) {
            Icon(
                imageVector = action.icon ?: Icons.Outlined.MoreVert,
                contentDescription = action.contentDescription,
                tint = action.tint ?: LocalContentColor.current,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            action.menuItems.forEach { item ->
                val itemColor = when {
                    !item.enabled -> LocalContentColor.current.copy(alpha = 0.38f)
                    item.destructive -> MaterialTheme.colorScheme.error
                    else -> LocalContentColor.current
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = item.label,
                            color = itemColor,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = item.icon?.let { icon ->
                        {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = itemColor,
                            )
                        }
                    },
                    enabled = item.enabled,
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun NekoTopBarPillAction(action: NekoTopBarAction) {
    val interactionSource = remember { MutableInteractionSource() }
    val desc = action.contentDescription ?: action.label
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = desc }
            .clickable(
                enabled = action.enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 152.dp)
                .heightIn(min = 32.dp)
                .clip(NekoShape.pill)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                ),
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                action.leadingIcon?.let { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (action.showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(NekoTheme.colors.warning),
                    )
                }
                if (action.showDropdownArrow) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
