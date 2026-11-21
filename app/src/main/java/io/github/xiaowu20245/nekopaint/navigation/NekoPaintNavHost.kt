package io.github.xiaowu20245.nekopaint.navigation

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarAction
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.navigation.NekoPaintDestination
import io.github.xiaowu20245.nekopaint.feature.chat.ChatScreen
import io.github.xiaowu20245.nekopaint.feature.generate.GenerateScreen
import io.github.xiaowu20245.nekopaint.feature.history.HistoryDetailScreen
import io.github.xiaowu20245.nekopaint.feature.history.HistoryScreen
import io.github.xiaowu20245.nekopaint.feature.queue.TasksScreen
import io.github.xiaowu20245.nekopaint.feature.server.ServerScreen
import io.github.xiaowu20245.nekopaint.feature.settings.AboutSettingsScreen
import io.github.xiaowu20245.nekopaint.feature.settings.AiAssistantSettingsScreen
import io.github.xiaowu20245.nekopaint.feature.settings.AppearanceSettingsScreen
import io.github.xiaowu20245.nekopaint.feature.settings.NekoSettingsScreen
import io.github.xiaowu20245.nekopaint.feature.settings.PromptLexiconScreen
import io.github.xiaowu20245.nekopaint.feature.settings.SettingsScreen
import io.github.xiaowu20245.nekopaint.feature.settings.StorageSettingsScreen
import io.github.xiaowu20245.nekopaint.feature.workflow.WorkflowDetailScreen
import io.github.xiaowu20245.nekopaint.feature.workflow.WorkflowsScreen

private val mainTabRoutes: Set<String> = NekoPaintDestination.mainDestinations
    .mapTo(HashSet()) { it.route }

private const val TAB_FADE_IN_MS = 180
private const val TAB_FADE_OUT_MS = 120
private const val SUB_ENTER_MS = 240
private const val SUB_EXIT_MS = 180
private const val SUB_POP_MS = 220

@Composable
fun NekoPaintNavHost(
    navController: NavHostController,
    onTopBarActionChange: (NekoTopBarAction?) -> Unit,
    modifier: Modifier = Modifier,
    onTopBarIconActionsChange: (String, List<NekoTopBarIconAction>) -> Unit = { _, _ -> },
    onBackHandlerChange: ((() -> Boolean)?) -> Unit = {},
    onTopBarTitleChange: (String?) -> Unit = {},
) {
    val navigateToMainTab: (NekoPaintDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // 统一 MD3 动效策略：
    // 1. 顶层主 Tab 之间使用轻量 Crossfade，不出现硬切；
    // 2. 进入/退出任意二级页（含工作流详情、历史详情、6 个设置子页、Neko I）统一使用 Shared Axis X，消除前页瞬间消失导致的闪白/闪黑。
    NavHost(
        navController = navController,
        startDestination = NekoPaintDestination.Server.route,
        modifier = modifier,
        enterTransition = {
            if (isMainTabTransition(initialState.destination.route, targetState.destination.route)) {
                fadeIn(tween(TAB_FADE_IN_MS, easing = FastOutSlowInEasing))
            } else {
                slideInHorizontally(
                    animationSpec = tween(SUB_ENTER_MS, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> fullWidth / 10 },
                ) + fadeIn(tween(SUB_ENTER_MS, easing = FastOutSlowInEasing))
            }
        },
        exitTransition = {
            if (isMainTabTransition(initialState.destination.route, targetState.destination.route)) {
                fadeOut(tween(TAB_FADE_OUT_MS, easing = FastOutSlowInEasing))
            } else {
                slideOutHorizontally(
                    animationSpec = tween(SUB_EXIT_MS, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> -fullWidth / 20 },
                ) + fadeOut(tween(SUB_EXIT_MS, easing = FastOutSlowInEasing))
            }
        },
        popEnterTransition = {
            if (isMainTabTransition(initialState.destination.route, targetState.destination.route)) {
                fadeIn(tween(TAB_FADE_IN_MS, easing = FastOutSlowInEasing))
            } else {
                slideInHorizontally(
                    animationSpec = tween(SUB_POP_MS, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> -fullWidth / 20 },
                ) + fadeIn(tween(SUB_POP_MS, easing = FastOutSlowInEasing))
            }
        },
        popExitTransition = {
            if (isMainTabTransition(initialState.destination.route, targetState.destination.route)) {
                fadeOut(tween(TAB_FADE_OUT_MS, easing = FastOutSlowInEasing))
            } else {
                slideOutHorizontally(
                    animationSpec = tween(SUB_POP_MS, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> fullWidth / 10 },
                ) + fadeOut(tween(SUB_POP_MS, easing = FastOutSlowInEasing))
            }
        },
    ) {
        composable(route = NekoPaintDestination.Server.route) {
            ServerScreen()
        }
        composable(route = NekoPaintDestination.Workflows.route) {
            WorkflowsScreen(
                onOpenTemplate = { templateId ->
                    navController.navigate("workflow/$templateId")
                },
            )
        }
        composable(
            route = "workflow/{templateId}",
            arguments = listOf(
                navArgument("templateId") { type = NavType.StringType },
            ),
        ) { entry ->
            WorkflowDetailScreen(
                templateId = entry.arguments?.getString("templateId").orEmpty(),
                onTopBarActionChange = onTopBarActionChange,
                onOpenAiSettings = {
                    navController.navigate(NekoPaintDestination.AiAssistant.route)
                },
                onOpenQueue = {
                    navigateToMainTab(NekoPaintDestination.Queue)
                },
                onBack = { navController.popBackStack() },
                onBackHandlerChange = onBackHandlerChange,
                onTitleChange = onTopBarTitleChange,
            )
        }
        composable(NekoPaintDestination.Generate.route) { GenerateScreen() }
        composable(route = NekoPaintDestination.Queue.route) { entry ->
            TasksScreen(
                onOpenWorkflows = { navigateToMainTab(NekoPaintDestination.Workflows) },
                onOpenServer = { navigateToMainTab(NekoPaintDestination.Server) },
                onOpenDetail = { promptId ->
                    navController.navigate("history/$promptId")
                },
                onOpenWorkflow = { templateId ->
                    navController.navigate("workflow/$templateId")
                },
                onAskNekoI = { promptId ->
                    navController.navigate(chatRoute(promptId))
                },
                onTopBarIconActionsChange = { actions ->
                    onTopBarIconActionsChange(entry.id, actions)
                },
            )
        }
        composable(NekoPaintDestination.History.route) { entry ->
            HistoryScreen(
                onOpenDetail = { promptId ->
                    navController.navigate("history/$promptId")
                },
                onOpenWorkflow = { templateId ->
                    navController.navigate("workflow/$templateId")
                },
                onAskNekoI = { promptId ->
                    navController.navigate(chatRoute(promptId))
                },
                onTopBarIconActionsChange = { actions ->
                    onTopBarIconActionsChange(entry.id, actions)
                },
            )
        }
        composable(
            route = "${NekoPaintDestination.Chat.route}?promptId={promptId}",
            arguments = listOf(
                navArgument("promptId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            ChatScreen(
                onOpenAiSettings = {
                    navController.navigate(NekoPaintDestination.AiAssistant.route)
                },
                onTopBarIconActionsChange = { actions ->
                    onTopBarIconActionsChange(entry.id, actions)
                },
                onBackHandlerChange = onBackHandlerChange,
                promptId = entry.arguments?.getString("promptId"),
            )
        }
        composable(
            route = "history/{promptId}",
            arguments = listOf(
                navArgument("promptId") { type = NavType.StringType },
            ),
        ) { entry ->
            HistoryDetailScreen(
                promptId = entry.arguments?.getString("promptId").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenWorkflow = { templateId ->
                    navController.navigate("workflow/$templateId")
                },
                onAskNekoI = { promptId ->
                    navController.navigate(chatRoute(promptId))
                },
                onTitleChange = onTopBarTitleChange,
            )
        }
        composable(route = NekoPaintDestination.Settings.route) {
            SettingsScreen(
                onOpenLexicon = {
                    navController.navigate(NekoPaintDestination.PromptLexicon.route)
                },
                onOpenAiSettings = {
                    navController.navigate(NekoPaintDestination.AiAssistant.route)
                },
                onOpenNekoSettings = {
                    navController.navigate(NekoPaintDestination.NekoSettings.route)
                },
                onOpenAppearance = {
                    navController.navigate(NekoPaintDestination.AppearanceSettings.route)
                },
                onOpenStorage = {
                    navController.navigate(NekoPaintDestination.StorageSettings.route)
                },
                onOpenAbout = {
                    navController.navigate(NekoPaintDestination.AboutSettings.route)
                },
            )
        }
        composable(route = NekoPaintDestination.PromptLexicon.route) {
            PromptLexiconScreen()
        }
        composable(route = NekoPaintDestination.AiAssistant.route) {
            AiAssistantSettingsScreen(
                onBack = { navController.popBackStack() },
                onBackHandlerChange = onBackHandlerChange,
            )
        }
        composable(route = NekoPaintDestination.NekoSettings.route) {
            NekoSettingsScreen(
                onBack = { navController.popBackStack() },
                onBackHandlerChange = onBackHandlerChange,
            )
        }
        composable(route = NekoPaintDestination.AppearanceSettings.route) {
            AppearanceSettingsScreen()
        }
        composable(route = NekoPaintDestination.StorageSettings.route) {
            StorageSettingsScreen()
        }
        composable(route = NekoPaintDestination.AboutSettings.route) {
            AboutSettingsScreen()
        }
    }
}

private fun isMainTabTransition(fromRoute: String?, toRoute: String?): Boolean =
    fromRoute in mainTabRoutes && toRoute in mainTabRoutes

private fun chatRoute(promptId: String): String =
    "${NekoPaintDestination.Chat.route}?promptId=${Uri.encode(promptId)}"
