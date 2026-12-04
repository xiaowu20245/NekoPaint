package io.github.xiaowu20245.nekopaint.feature.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.feature.history.HistoryScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

enum class TasksSegment {
    QUEUE,
    HISTORY,
}

@Composable
fun TasksScreen(
    onOpenWorkflows: () -> Unit,
    onOpenServer: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenWorkflow: (String) -> Unit,
    onAskNekoI: (String) -> Unit,
    onTopBarIconActionsChange: (List<NekoTopBarIconAction>) -> Unit,
    initialSegment: TasksSegment = TasksSegment.QUEUE,
) {
    val context = LocalContext.current
    val taskManager = (context.applicationContext as? NekoPaintApplication)?.container?.taskManager
    val activeQueueCount by remember(taskManager) {
        taskManager?.queueRemaining ?: MutableStateFlow(0)
    }.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = initialSegment.ordinal) {
        TasksSegment.entries.size
    }
    val scope = rememberCoroutineScope()
    val selectedSegment = TasksSegment.entries[pagerState.currentPage]
    var historySelectionMode by remember { mutableStateOf(false) }

    // 两个分段的顶栏操作独立存放，避免分页切换时旧分段 onDispose 清空新分段的顶栏按钮。
    var queueActions by remember { mutableStateOf<List<NekoTopBarIconAction>>(emptyList()) }
    var historyActions by remember { mutableStateOf<List<NekoTopBarIconAction>>(emptyList()) }

    val activeActions = when (selectedSegment) {
        TasksSegment.QUEUE -> queueActions
        TasksSegment.HISTORY -> historyActions
    }
    LaunchedEffect(activeActions) {
        onTopBarIconActionsChange(activeActions)
    }
    DisposableEffect(Unit) {
        onDispose {
            onTopBarIconActionsChange(emptyList())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TasksSegmentBar(
            selected = selectedSegment,
            activeQueueCount = activeQueueCount,
            onSelect = { segment ->
                scope.launch { pagerState.animateScrollToPage(segment.ordinal) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )

        // 横向滑动切换队列/历史（历史处于多选态时让位给网格滑动多选），点击顶部切换栏同样驱动 pager。
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !(selectedSegment == TasksSegment.HISTORY && historySelectionMode),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            key = { page -> TasksSegment.entries[page].name },
        ) { page ->
            when (TasksSegment.entries[page]) {
                TasksSegment.QUEUE -> {
                    QueueScreen(
                        onOpenHistory = {
                            scope.launch {
                                pagerState.animateScrollToPage(TasksSegment.HISTORY.ordinal)
                            }
                        },
                        onOpenWorkflows = onOpenWorkflows,
                        onOpenWorkflow = onOpenWorkflow,
                        onOpenServer = onOpenServer,
                        onTopBarIconActionsChange = { queueActions = it },
                        embeddedInTasks = true,
                    )
                }

                TasksSegment.HISTORY -> {
                    HistoryScreen(
                        onOpenDetail = onOpenDetail,
                        onOpenWorkflow = onOpenWorkflow,
                        onAskNekoI = onAskNekoI,
                        onTopBarIconActionsChange = { historyActions = it },
                        onSelectionModeChange = { historySelectionMode = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun TasksSegmentBar(
    selected: TasksSegment,
    activeQueueCount: Int,
    onSelect: (TasksSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(NekoRadius.lg),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val queueLabel = if (activeQueueCount > 0) {
                stringResource(R.string.tasks_tab_queue_count, activeQueueCount)
            } else {
                stringResource(R.string.tasks_tab_queue)
            }
            SegmentPill(
                label = queueLabel,
                selected = selected == TasksSegment.QUEUE,
                onClick = { onSelect(TasksSegment.QUEUE) },
                modifier = Modifier.weight(1f),
            )
            SegmentPill(
                label = stringResource(R.string.tasks_tab_history),
                selected = selected == TasksSegment.HISTORY,
                onClick = { onSelect(TasksSegment.HISTORY) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 外层 48dp 点击层，内部 38dp 胶囊；按下深色只画在胶囊上。
    val shape = RoundedCornerShape(NekoRadius.smPlus)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(shape)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                )
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
