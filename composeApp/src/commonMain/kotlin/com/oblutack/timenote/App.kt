package com.oblutack.timenote

import com.oblutack.timenote.ui.theme.resolveTnColors
import com.oblutack.timenote.ui.theme.isDarkTheme
import com.oblutack.timenote.ui.theme.TnColors
import com.oblutack.timenote.ui.theme.ThemeMode
import com.oblutack.timenote.ui.theme.PlatformTheme
import com.oblutack.timenote.ui.theme.NoPlatformTheme
import com.oblutack.timenote.ui.theme.LocalPlatformTheme
import androidx.compose.foundation.isSystemInDarkTheme
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.DefaultAccentColor
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.core.STILL_WORKING_ROUTE
import com.oblutack.timenote.core.START_SESSION_ROUTE
import com.oblutack.timenote.core.startedFolderId
import com.oblutack.timenote.core.startedPlanDay
import com.oblutack.timenote.core.startedTemplateId
import kotlinx.coroutines.flow.first
import com.oblutack.timenote.core.continuedSessionId
import com.oblutack.timenote.ui.theme.TimenoteTheme
import com.oblutack.timenote.ui.theme.TnTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import com.oblutack.timenote.ui.components.LocalScreenVisibilityScope
import com.oblutack.timenote.ui.components.LocalSharedTransitionScope
import com.oblutack.timenote.ui.components.ScreenMotion
import com.oblutack.timenote.ui.theme.LocalPlatformTheme
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oblutack.timenote.feature_history.presentation.HistoryScreen
import com.oblutack.timenote.feature_timer.presentation.TimerScreen
import com.oblutack.timenote.feature_history.presentation.FolderDetailScreen
import com.oblutack.timenote.feature_history.presentation.GraphScreen
import com.oblutack.timenote.feature_history.presentation.HistoryViewModel
import com.oblutack.timenote.feature_history.presentation.TimenoteDetailScreen
import com.oblutack.timenote.feature_history.presentation.TrashScreen
import com.oblutack.timenote.feature_settings.presentation.SettingsScreen
import com.oblutack.timenote.feature_timer.presentation.TimerAction
import com.oblutack.timenote.feature_timer.presentation.TimerViewModel
import androidx.compose.runtime.CompositionLocalProvider
import com.oblutack.timenote.feature_welcome.WelcomeScreen
import kotlinx.coroutines.launch
import com.oblutack.timenote.di.AppContainer
import com.oblutack.timenote.di.LocalAppContainer
import com.oblutack.timenote.di.historyViewModel
import com.oblutack.timenote.di.timerViewModel
import com.oblutack.timenote.getCurrentTimeMillis

/** Where screens show short messages with an action ("Moved to trash", Undo). One host for the whole app. */
val LocalSnackbarHost = staticCompositionLocalOf<SnackbarHostState> { error("No snackbar host provided") }

// ==========================================
// 2. MAIN APP ENTRY POINT (Using NavHost)
// ==========================================
@Composable
fun App(
    container: AppContainer,
    launchRoute: String? = null,
    onLaunchRouteHandled: () -> Unit = {},
    /** Text or a link another app shared into Timenote (null when nothing was). */
    sharedText: String? = null,
    onSharedTextHandled: () -> Unit = {},
    platformTheme: PlatformTheme = NoPlatformTheme,
    /** App lock: while true the lock screen is shown instead of the app; [unlockPromptKey] changes each time it should ask. */
    locked: Boolean = false,
    unlockPromptKey: Int = 0,
    onUnlock: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val hidden by container.settingsRepository.hiddenItemsFlow.collectAsState(emptySet())
    CompositionLocalProvider(
        com.oblutack.timenote.core.LocalHiddenItems provides com.oblutack.timenote.core.HiddenItems(hidden),
        LocalAppContainer provides container,
        LocalSnackbarHost provides snackbarHostState,
        LocalPlatformTheme provides platformTheme
    ) {
        if (locked) {
            TimenoteTheme(rememberTnColors()) { com.oblutack.timenote.core.LockScreen(unlockPromptKey, onUnlock) }
        } else {
            AppContent(launchRoute, onLaunchRouteHandled, sharedText, onSharedTextHandled)
        }
    }
}

/**
 * [content] in the app's theme, for a small screen that is not the app itself (the floating Quick note editor of the home-screen widget).
 */
@Composable
fun PlatformThemeHost(container: AppContainer, platformTheme: PlatformTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppContainer provides container, LocalPlatformTheme provides platformTheme) {
        TimenoteTheme(rememberTnColors()) { content() }
    }
}

/** The theme the person chose, with the phone's own colours when they asked for them. Dark until the choice is read. */
@Composable
private fun rememberTnColors(): TnColors {
    val settings = LocalAppContainer.current.settingsRepository
    val mode by settings.themeModeFlow.collectAsState(initial = null)
    val wantsDynamic by settings.dynamicColorsFlow.collectAsState(initial = false)
    val platform = LocalPlatformTheme.current
    val systemDark = isSystemInDarkTheme()
    val chosen = mode ?: ThemeMode.Dark
    val dynamic = if (wantsDynamic) platform.dynamicColors(isDarkTheme(chosen, systemDark)) else null
    val colors = resolveTnColors(chosen, systemDark, dynamic)
    // The status and navigation bars follow the theme
    SideEffect { platform.applySystemBars(colors.background, colors.isLight) }
    return colors
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AppContent(launchRoute: String?, onLaunchRouteHandled: () -> Unit, sharedText: String?, onSharedTextHandled: () -> Unit) {
    TimenoteTheme(rememberTnColors()) {
        // --- NEW: Official Navigation Controller ---
        val navController = rememberNavController()
        // One timer for the whole app, not one per screen: a timer screen that is replaced (a branch, "Start Session"
        // from a folder) must show the same session, not start a second timer with its own state
        val timerViewModel: TimerViewModel = timerViewModel()
        val permissions = com.oblutack.timenote.core.LocalPermissionAsker.current
        val container = LocalAppContainer.current
        val timerState by timerViewModel.state.collectAsState()
        val planScope = rememberCoroutineScope()
        val startFromTile = {
            if (!timerState.isRunning && !timerState.isPaused) permissions.notifications { timerViewModel.onAction(TimerAction.Start) }
        }
        val continueFromShortcut = { id: String ->
            if (!timerState.isRunning && !timerState.isPaused) permissions.notifications { timerViewModel.onAction(TimerAction.StartContinuation(id)) }
        }
        // A screen the app was asked to open (a tapped notification)
        LaunchedEffect(launchRoute) {
            if (launchRoute == STILL_WORKING_ROUTE) {
                // The "still working?" reminder: show the timer and ask
                navController.navigate("timer") { launchSingleTop = true }
                timerViewModel.onAction(TimerAction.AskStillWorking)
                onLaunchRouteHandled()
            } else if (continuedSessionId(launchRoute) != null) {
                // The launcher shortcut "Continue: ...": the timer, continuing that session (only when nothing runs)
                navController.navigate("timer") { launchSingleTop = true }
                continueFromShortcut(continuedSessionId(launchRoute)!!)
                onLaunchRouteHandled()
            } else if (startedTemplateId(launchRoute) != null) {
                // The Templates widget: the timer, filled in from that template and started (a running session is left alone)
                val id = startedTemplateId(launchRoute)!!
                navController.navigate("timer") { launchSingleTop = true }
                if (!timerState.isRunning && !timerState.isPaused) {
                    val template = container.templateRepository.templates.first().find { it.id == id }
                    if (template != null) permissions.notifications {
                        timerViewModel.onAction(TimerAction.ApplyTemplate(template))
                        timerViewModel.onAction(TimerAction.Start)
                    }
                }
                onLaunchRouteHandled()
            } else if (startedFolderId(launchRoute) != null) {
                // The Project widget: the timer, started in that folder (a running session is left alone)
                val id = startedFolderId(launchRoute)!!
                navController.navigate("timer") { launchSingleTop = true }
                if (!timerState.isRunning && !timerState.isPaused) permissions.notifications {
                    timerViewModel.onAction(TimerAction.PrepareInFolder(id))
                    timerViewModel.onAction(TimerAction.Start)
                }
                onLaunchRouteHandled()
            } else if (startedPlanDay(launchRoute) != null) {
                // "Next up" reminder: the timer, filled in from the planned session and started (a running session is left alone)
                val day = startedPlanDay(launchRoute)!!
                navController.navigate("timer") { launchSingleTop = true }
                if (!timerState.isRunning && !timerState.isPaused) {
                    val page = container.dayPageRepository.page(day).first()
                    val title = page.planTitle
                    if (title != null) permissions.notifications {
                        timerViewModel.onAction(TimerAction.ApplyTemplate(com.oblutack.timenote.feature_timer.domain.SessionTemplate(
                            id = "next-up", name = title, title = title, folderId = page.planFolderId,
                            tagIds = emptyList(), focusMinutes = null, checklist = "", createdAt = 0L
                        )))
                        timerViewModel.onAction(TimerAction.Start)
                        planScope.launch { container.dayPageRepository.clearPlan(day) }
                    }
                }
                onLaunchRouteHandled()
            } else if (launchRoute == START_SESSION_ROUTE) {
                // The Quick Settings tile: show the timer and start (a session already running is left alone)
                navController.navigate("timer") { launchSingleTop = true }
                startFromTile()
                onLaunchRouteHandled()
            } else if (launchRoute != null) {
                navController.navigate(launchRoute) { launchSingleTop = true }
                onLaunchRouteHandled()
            }
        }
        // Text or a link shared from another app: the timer decides what to do with it
        LaunchedEffect(sharedText) {
            if (sharedText != null) {
                navController.navigate("timer") { launchSingleTop = true }
                timerViewModel.onAction(TimerAction.ReceiveShared(sharedText))
                onSharedTextHandled()
            }
        }
        // After a delete, from any screen: a short message with Undo, instead of an instant, silent loss
        val snackbar = LocalSnackbarHost.current
        val sessions = LocalAppContainer.current.sessionRepository
        LaunchedEffect(Unit) {
            sessions.undoOffers.collect { undo ->
                val result = snackbar.showSnackbar(message = undo.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) undo.ids.forEach { sessions.restoreTimenote(it) }
            }
        }
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        // We only need to remember the History Tab state now!
        var historyTab by remember { mutableStateOf(0) }

        val snackbarHostState = LocalSnackbarHost.current
        Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(data, containerColor = TnTheme.colors.surfaceRaised, contentColor = TextPrimary, actionColor = DefaultAccentColor)
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = SurfaceDark,
                    contentColor = TextSecondary
                ) {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.PlayArrow, contentDescription = "Timer") },
                        label = { Text("Timer") },
                        selected = currentRoute?.startsWith("timer") == true, // the route carries optional arguments
                        onClick = {
                            navController.navigate("timer") {
                                // Prevents building up a massive backstack if you click the tab 10 times
                                navController.graph.startDestinationRoute?.let { startRoute -> popUpTo(startRoute) { saveState = true } }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = DefaultAccentColor,
                            selectedTextColor = DefaultAccentColor,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.DateRange, contentDescription = "History") },
                        label = { Text("History") },
                        selected = currentRoute?.startsWith("history") == true, // Highlight if on history OR its sub-screens
                        onClick = {
                            navController.navigate("history") {
                                navController.graph.startDestinationRoute?.let { startRoute -> popUpTo(startRoute) { saveState = true } }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = DefaultAccentColor,
                            selectedTextColor = DefaultAccentColor,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = Color.Transparent
                        )
                    )
                }
            }
        ) { innerPadding ->
            // --- NEW: NavHost handles all the screen transitions and back gestures! ---
            val motion = ScreenMotion(LocalPlatformTheme.current.animationsEnabled())
            SharedTransitionLayout(modifier = Modifier.padding(innerPadding).fillMaxSize().background(BackgroundDark)) {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = "timer",
                modifier = Modifier.fillMaxSize(),
                enterTransition = { motion.enter(initialState.destination.route, targetState.destination.route) },
                exitTransition = { motion.exit(initialState.destination.route, targetState.destination.route) },
                popEnterTransition = { motion.popEnter(initialState.destination.route, targetState.destination.route) },
                popExitTransition = { motion.popExit(initialState.destination.route, targetState.destination.route) }
            ) {
                composable(
                    route = "timer?parentId={parentId}&waypointId={waypointId}&folderId={folderId}&continueId={continueId}&token={token}",
                    arguments = listOf(
                        androidx.navigation.navArgument("folderId") { nullable = true; defaultValue = null },
                        androidx.navigation.navArgument("continueId") { nullable = true; defaultValue = null },
                        androidx.navigation.navArgument("parentId") { nullable = true; defaultValue = null },
                        androidx.navigation.navArgument("waypointId") { nullable = true; defaultValue = null },
                        // Unique per "branch" navigation. The arguments stay on the back stack entry, so without
                        // it the old branch would be re-applied every time this screen is re-entered.
                        androidx.navigation.navArgument("token") { nullable = true; defaultValue = null }
                    )
                ) { backStackEntry ->
                    val parentId = backStackEntry.arguments?.getString("parentId")
                    val waypointId = backStackEntry.arguments?.getString("waypointId")
                    val branchToken = backStackEntry.arguments?.getString("token")
                    val folderId = backStackEntry.arguments?.getString("folderId")

                    LaunchedEffect(parentId, waypointId, branchToken) {
                        if (parentId != null && waypointId != null) {
                            timerViewModel.onAction(TimerAction.SetParentLinks(parentId, waypointId, branchToken))
                        }
                    }

                    val continueId = backStackEntry.arguments?.getString("continueId")
                    LaunchedEffect(continueId, branchToken) {
                        if (continueId != null) timerViewModel.onAction(TimerAction.Continue(continueId, branchToken))
                    }

                    LaunchedEffect(folderId, branchToken) {
                        if (folderId != null) timerViewModel.onAction(TimerAction.PrepareInFolder(folderId, branchToken))
                    }

                    TimerScreen(viewModel = timerViewModel)
                }
                composable("history") {
                    CompositionLocalProvider(LocalScreenVisibilityScope provides this) {
                    HistoryScreen(
                        selectedTab = historyTab,
                        onTabSelected = { historyTab = it },
                        onTimenoteClick = { id -> navController.navigate("details/$id") },
                        onFolderClick = { id -> navController.navigate("folder_details/$id") },
                        onTrashClick = { navController.navigate("trash") },
                        onSettingsClick = { navController.navigate("settings") },
                        onGraphClick = { navController.navigate("graph") },
                        onInsightsClick = { navController.navigate("insights") },
                        onDayClick = { day -> navController.navigate(if (day == null) "day" else "day?day=$day") },
                        onStartSessionClick = {
                            navController.navigate("timer") {
                                navController.graph.startDestinationRoute?.let { startRoute -> popUpTo(startRoute) { saveState = true } }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onContinueClick = { id ->
                            navController.navigate("timer?continueId=$id&token=${getCurrentTimeMillis()}") {
                                popUpTo("timer") { inclusive = true }
                            }
                        }
                    )
                    }
                }

                composable("insights") {
                    com.oblutack.timenote.feature_insights.presentation.InsightsScreen(
                        onBackClick = { navController.popBackStack() },
                        onTimenoteClick = { id -> navController.navigate("details/$id") }
                    )
                }

                composable(
                    "day?day={day}",
                    arguments = listOf(androidx.navigation.navArgument("day") { type = androidx.navigation.NavType.IntType; defaultValue = Int.MIN_VALUE })
                ) { backStackEntry ->
                    val day = backStackEntry.arguments?.getInt("day")?.takeIf { it != Int.MIN_VALUE }
                    com.oblutack.timenote.feature_history.presentation.DayScreen(
                        startDay = day,
                        onBackClick = { navController.popBackStack() },
                        onTimenoteClick = { id -> navController.navigate("details/$id") }
                    )
                }

                composable(
                    "graph?focus={focus}",
                    arguments = listOf(androidx.navigation.navArgument("focus") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null })
                ) { backStackEntry ->
                    GraphScreen(
                        onBackClick = { navController.popBackStack() },
                        onTimenoteClick = { id -> navController.navigate("details/$id") },
                        onContinueClick = { id ->
                            navController.navigate("timer?continueId=$id&token=${getCurrentTimeMillis()}") {
                                popUpTo("timer") { inclusive = true }
                            }
                        },
                        focusId = backStackEntry.arguments?.getString("focus")
                    )
                }

                composable("details/{id}") { backStackEntry ->
                    val id = backStackEntry.arguments?.getString("id")
                    if (id != null) {
                        CompositionLocalProvider(LocalScreenVisibilityScope provides this) {
                        TimenoteDetailScreen(
                            timenoteId = id,
                            onBackClick = { navController.popBackStack() },
                            // --- NEW: Allow jumping to child timenotes ---
                            onTimenoteClick = { childId -> navController.navigate("details/$childId") },
                            // ---------------------------------------------
                            onContinueClick = { id ->
                                navController.navigate("timer?continueId=$id&token=${getCurrentTimeMillis()}") {
                                    popUpTo("timer") { inclusive = true }
                                }
                            },
                            onShowOnGraph = { sessionId -> navController.navigate("graph?focus=$sessionId") },
                            onBranchClick = { parentId, waypointId ->
                                navController.navigate("timer?parentId=$parentId&waypointId=$waypointId&token=${getCurrentTimeMillis()}") {
                                    popUpTo("timer") { inclusive = true }
                                }
                            }
                        )
                        }
                    }
                }
                composable("folder_details/{id}") { backStackEntry ->
                    val id = backStackEntry.arguments?.getString("id")
                    if (id != null) {
                        FolderDetailScreen(
                            folderId = id,
                            onBackClick = { navController.popBackStack() },
                            onTimenoteClick = { noteId -> navController.navigate("details/$noteId") },
                            onStartSessionClick = {
                                navController.navigate("timer?folderId=$id&token=${getCurrentTimeMillis()}") {
                                    popUpTo("timer") { inclusive = true }
                                }
                            }
                        )
                    }
                }
                composable("trash") {
                    // Assuming you have TrashScreen imported or using full package path:
                    TrashScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        onBackClick = { navController.popBackStack() },
                        onCustomizeClick = { navController.navigate("customize") }
                    )
                }
                composable("customize") {
                    com.oblutack.timenote.feature_settings.presentation.CustomizeScreen(onBackClick = { navController.popBackStack() })
                }
            }
            }
            }
        }
        // First run: three welcome pages over the whole app (also when replayed from Help). Not before the choice is known.
        val settingsStore = LocalAppContainer.current.settingsRepository
        val welcomeSeen by settingsStore.welcomeSeenFlow.collectAsState(initial = null)
        val welcomeScope = rememberCoroutineScope()
        if (welcomeSeen == false) {
            WelcomeScreen(onDone = { welcomeScope.launch { settingsStore.setWelcomeSeen(true) } })
        }
        }
    }
}