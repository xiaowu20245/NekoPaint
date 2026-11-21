package io.github.xiaowu20245.nekopaint.feature.queue

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoMotion
import io.github.xiaowu20245.nekopaint.feature.history.HistoryScreen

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
    var selectedSegment by rememberSaveable { mutableStateOf(initialSegment) }
    var activeQueueCount by rememberSaveable { mutableIntStateOf(0) }

    // 两个分段的顶栏操作独立存放，避免 AnimatedContent 过渡期间旧分段 onDispose 清空新分段的顶栏按钮。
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
            onSelect = { selectedSegment = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )

        AnimatedContent(
            targetState = selectedSegment,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val offsetFactor = if (forward) 1 else -1
                (slideInHorizontally(
                    animationSpec = tween(NekoMotion.StandardMs, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> offsetFactor * (fullWidth / 16) },
                ) + fadeIn(tween(NekoMotion.StandardMs))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(NekoMotion.FastMs, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> -offsetFactor * (fullWidth / 20) },
                    ) + fadeOut(tween(NekoMotion.FastMs)))
            },
            label = "tasksSegmentContent",
        ) { segment ->
            when (segment) {
                TasksSegment.QUEUE -> {
                    QueueScreen(
                        onOpenHistory = { selectedSegment = TasksSegment.HISTORY },
                        onOpenWorkflows = onOpenWorkflows,
                        onOpenServer = onOpenServer,
                        onTopBarIconActionsChange = { queueActions = it },
                        onActiveCountChange = { activeQueueCount = it },
                        embeddedInTasks = true,
                    )
                }

                TasksSegment.HISTORY -> {
                    HistoryScreen(
                        onOpenDetail = onOpenDetail,
                        onOpenWorkflow = onOpenWorkflow,
                        onAskNekoI = onAskNekoI,
                        onTopBarIconActionsChange = { historyActions = it },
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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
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
    // 外层容器总高 50dp，内部 38dp + 上下左右各 6dp，同心圆角（16dp / 10dp）四边严格等距。
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                },
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp),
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
        )
    }
}
