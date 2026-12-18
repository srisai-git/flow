package com.simats.focusflow

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.simats.focusflow.data.TokenSyncHelper
import com.simats.focusflow.service.NotificationHelper
import com.simats.focusflow.service.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.ui.components.FocusFlowBottomBar
import com.simats.focusflow.ui.navigation.Screen
import com.simats.focusflow.ui.theme.FOCUSFLOWTheme
import com.simats.focusflow.ui.theme.FocusFlowTheme
import com.simats.focusflow.ui.screens.AboutFlowScreen
import com.simats.focusflow.ui.screens.AccountRecoveryScreen
import com.simats.focusflow.ui.screens.ActivitiesScreen
import com.simats.focusflow.ui.screens.ActiveSessionScreen
import com.simats.focusflow.ui.screens.AvatarSelectionScreen
import com.simats.focusflow.ui.screens.CreateAccountScreen
import com.simats.focusflow.ui.screens.DailyFocusGoalScreen
import com.simats.focusflow.ui.screens.DashboardScreen
import com.simats.focusflow.ui.screens.DataAiPreferencesScreen
import com.simats.focusflow.ui.screens.DistractionAnalysisScreen
import com.simats.focusflow.ui.screens.EditProfileScreen
import com.simats.focusflow.ui.screens.EditTaskScreen
import com.simats.focusflow.ui.screens.ExportDataScreen
import com.simats.focusflow.ui.screens.FlowGardenScreen
import com.simats.focusflow.ui.screens.FocusTimeAnalysisScreen
import com.simats.focusflow.ui.screens.ForgotPasswordScreen
import com.simats.focusflow.ui.screens.GrootAiScreen
import com.simats.focusflow.ui.screens.HabitsScreen
import com.simats.focusflow.ui.screens.InsightsScreen
import com.simats.focusflow.ui.screens.LogDistractionScreen
import com.simats.focusflow.ui.screens.LoginScreen
import com.simats.focusflow.ui.screens.MakeItYoursScreen
import com.simats.focusflow.ui.screens.NotificationsScreen
import com.simats.focusflow.ui.screens.OnboardingScreen
import com.simats.focusflow.ui.screens.PlanNextDayScreen
import com.simats.focusflow.ui.screens.PomodoroScreen
import com.simats.focusflow.ui.screens.ProfileScreen
import com.simats.focusflow.ui.screens.ProgressConsistencyScreen
import com.simats.focusflow.ui.screens.ReadySetupCompleteScreen
import com.simats.focusflow.ui.screens.RecommendationsScreen
import com.simats.focusflow.ui.screens.SearchFiltersScreen
import com.simats.focusflow.ui.screens.SessionDetailsScreen
import com.simats.focusflow.ui.screens.SessionHistoryScreen
import com.simats.focusflow.ui.screens.SessionSummaryScreen
import com.simats.focusflow.ui.screens.SetIntentionScreen
import com.simats.focusflow.ui.screens.SetupProfileScreen
import com.simats.focusflow.ui.screens.SetupScreen
import com.simats.focusflow.ui.screens.SignupScreen
import com.simats.focusflow.ui.screens.SplashScreen
import com.simats.focusflow.ui.screens.TakeBreatherScreen
import com.simats.focusflow.ui.screens.TaskDetailsScreen
import com.simats.focusflow.ui.screens.TasksScreen
import com.simats.focusflow.ui.screens.TimerScreen
import com.simats.focusflow.ui.screens.WelcomeStartScreen
import com.simats.focusflow.ui.screens.WhyThisSuggestionScreen
import com.simats.focusflow.ui.theme.FOCUSFLOWTheme

class MainActivity : ComponentActivity() {
    private val pendingRoute = MutableStateFlow<String?>(null)
    private val authResolvedDestination = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentNavigation(intent)
    }

    private fun handleIntentNavigation(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        val navigateTo = incomingIntent.getStringExtra("navigate_to")
        val route = incomingIntent.getStringExtra("route")
        val target = when {
            navigateTo == "focus_timer" || navigateTo == "timer" -> Screen.Timer.route
            !route.isNullOrBlank() -> if (route == "focus_timer") Screen.Timer.route else route
            else -> null
        }
        if (target != null) {
            pendingRoute.value = target
        }
    }

    private var resolvedDestination: String? = null

    override fun onResume() {
        super.onResume()
        try {
            com.simats.focusflow.data.session.FocusStatsStore.recalculateForToday(applicationContext)
        } catch (_: Exception) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            com.simats.focusflow.data.session.FocusStatsStore.recalculateForToday(applicationContext)
        } catch (_: Exception) {}
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        lifecycleScope.launch {
            val target = withTimeoutOrNull(1500L) {
                try {
                    withContext(Dispatchers.IO) {
                        val sessionManager = SessionManager.getInstance(applicationContext)
                        val session = sessionManager.userSessionFlow.first()
                        if (session.isLoggedIn && (session.userId ?: 0) > 0) {
                            if (session.isOnboardingCompleted) {
                                val nav = intent.getStringExtra("navigate_to")
                                val r = intent.getStringExtra("route")
                                if (nav == "focus_timer" || nav == "timer" || r == "timer" || r == Screen.Timer.route) {
                                    Screen.Timer.route
                                } else {
                                    Screen.Home.route
                                }
                            } else "make_it_yours/${session.userId ?: 1}"
                        } else {
                            "welcome_start"
                        }
                    }
                } catch (_: Exception) {
                    "welcome_start"
                }
            } ?: "welcome_start"

            resolvedDestination = target
            authResolvedDestination.value = target
        }

        try {
            NotificationHelper.createNotificationChannels(applicationContext)
        } catch (e: Exception) {
            Log.e("MainActivity", "NotificationHelper init failed: ${e.message}")
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sessionManager = SessionManager.getInstance(applicationContext)
                val notifEnabled = sessionManager.notificationsEnabledFlow.first()
                val dailyEnabled = sessionManager.dailyReminderEnabledFlow.first()
                val reminderTime = sessionManager.reminderTimeFlow.first()
                ReminderScheduler.scheduleDailyReminder(
                    applicationContext,
                    reminderTime,
                    notifEnabled && dailyEnabled
                )
            } catch (e: Exception) {
                Log.e("MainActivity", "Failed to schedule daily reminder on startup: ${e.message}")
            }
        }

        handleIntentNavigation(intent)

        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    Log.w("FlowFCM", "Fetching FCM registration token failed", task.exception)
                    return@addOnCompleteListener
                }
                val token = task.result
                Log.d("FlowFCM", "Device Token: $token")
                token?.let { fcmToken ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            val sessionManager = SessionManager.getInstance(applicationContext)
                            val session = sessionManager.userSessionFlow.first()
                            val uid = session.userId ?: 0
                            if (uid > 0) {
                                TokenSyncHelper.syncFcmToken(fcmToken, uid)
                            }
                        } catch (_: Exception) {}
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("FlowFCM", "Firebase messaging initialization skipped: ${e.message}")
        }

        setContent {
            val context = LocalContext.current
            val sessionManager = remember { SessionManager.getInstance(context) }
            val themeMode by sessionManager.themeModeFlow.collectAsState(initial = "light")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {  }

                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val startRoute by authResolvedDestination.collectAsState()
            val effectiveRoute = startRoute ?: resolvedDestination ?: "welcome_start"

            Crossfade(
                targetState = (startRoute != null),
                animationSpec = tween(300),
                label = "splashCrossfade"
            ) { isReady ->
                if (!isReady) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0B0A10))
                    )
                } else {
                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route
                    val isPreHome = when {
                        currentRoute != null -> currentRoute in setOf(
                            "welcome_start", "onboarding", "login", "signup", "create_account",
                            "forgot_password", "account_recovery", "splash", "setup"
                        ) || currentRoute.startsWith("make_it_yours")
                        else -> effectiveRoute != Screen.Home.route && effectiveRoute != "home" && effectiveRoute != "dashboard"
                    }
                    val effectiveThemeMode = if (isPreHome) "light" else themeMode

                    FOCUSFLOWTheme(themeMode = effectiveThemeMode) {
                        val isMainScreen = Screen.isMainScreen(currentRoute)

                        val targetRoute by pendingRoute.collectAsState()
                        LaunchedEffect(targetRoute, currentRoute) {
                            val route = targetRoute
                            if (route != null && currentRoute != null) {
                                try {
                                    val target = if (route == "focus_timer") Screen.Timer.route else route
                                    navController.navigate(target) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = false
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                } catch (e: Exception) {
                                    Log.e("MainActivity", "Failed to navigate to route: $route", e)
                                }
                                pendingRoute.value = null
                            }
                        }

                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = FocusFlowTheme.colors.background,
                            contentWindowInsets = WindowInsets.statusBars,
                            bottomBar = {
                                if (isMainScreen) {
                                    FocusFlowBottomBar(
                                        navController = navController,
                                        onNavigate = { route ->
                                            val target = if (route == "dashboard") Screen.Home.route else route
                                            val isHome = (target == Screen.Home.route || target == "home")
                                            val current = currentRoute
                                            if (current == target || (isHome && (current == "home" || current == "dashboard"))) {
                                                return@FocusFlowBottomBar
                                            }
                                            navController.navigate(target) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = false
                                                }
                                                launchSingleTop = true
                                                restoreState = false
                                            }
                                        }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = effectiveRoute,
                                modifier = Modifier.padding(innerPadding),
                                enterTransition = { fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.96f, animationSpec = tween(350, easing = FastOutSlowInEasing)) },
                                exitTransition = { fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)) },
                                popEnterTransition = { fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.96f, animationSpec = tween(350, easing = FastOutSlowInEasing)) },
                                popExitTransition = { fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)) }
                            ) {
                        composable("welcome_start") {
                            WelcomeStartScreen(
                                onBack = { navController.popBackStack() },
                                onCreateAccount = { navController.navigate("signup") },
                                onLogin = { navController.navigate("login") }
                            )
                        }
                        composable("onboarding") {
                            OnboardingScreen(
                                onNavigateToLogin = {
                                    navController.navigate("login")
                                }
                            )
                        }
                        composable("login") {
                            LoginScreen(
                                onBack = { navController.popBackStack() },
                                onLoginSuccess = {
                                    try {
                                        navController.graph.setStartDestination(Screen.Home.route)
                                    } catch (_: Exception) {}
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onForgotPassword = {
                                    navController.navigate("forgot_password")
                                },
                                onNavigateToSignup = {
                                    navController.navigate("signup")
                                },
                                onCreateAccount = {
                                    navController.navigate("signup")
                                }
                            )
                        }
                        composable("signup") {
                            SignupScreen(
                                onBack = { navController.popBackStack() },
                                onSignupSuccess = { userId ->
                                    navController.navigate("make_it_yours/$userId") {
                                        popUpTo("signup") { inclusive = true }
                                    }
                                },
                                onNavigateToLogin = {
                                    navController.navigate("login")
                                }
                            )
                        }
                        composable("create_account") {
                            SignupScreen(
                                onBack = { navController.popBackStack() },
                                onSignupSuccess = { userId ->
                                    navController.navigate("make_it_yours/$userId") {
                                        popUpTo("create_account") { inclusive = true }
                                    }
                                },
                                onNavigateToLogin = {
                                    navController.navigate("login")
                                }
                            )
                        }
                        composable("make_it_yours") {
                            MakeItYoursScreen(
                                userId = 1,
                                onEnterDashboard = {
                                    try {
                                        navController.graph.setStartDestination(Screen.Home.route)
                                    } catch (_: Exception) {}
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable(
                            route = "make_it_yours/{userId}",
                            arguments = listOf(
                                navArgument("userId") {
                                    type = NavType.IntType
                                    defaultValue = 1
                                }
                            )
                        ) { backStackEntry ->
                            val userId = backStackEntry.arguments?.getInt("userId") ?: 1
                            MakeItYoursScreen(
                                userId = userId,
                                onEnterDashboard = {
                                    try {
                                        navController.graph.setStartDestination(Screen.Home.route)
                                    } catch (_: Exception) {}
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable("setup") {
                            SetupScreen(
                                onBack = { navController.popBackStack() },
                                onNavigateNext = {
                                    try {
                                        navController.graph.setStartDestination(Screen.Home.route)
                                    } catch (_: Exception) {}
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable(Screen.Home.route) {
                            DashboardScreen(
                                onNavigateToTimer = { navController.navigate(Screen.Timer.route) },
                                onNavigateToTasks = { navController.navigate(Screen.Tasks.route) },
                                onNavigateToHabits = { navController.navigate(Screen.Habits.route) },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToNotifications = { navController.navigate("notifications") },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToSetIntention = { navController.navigate(Screen.Timer.route) },
                                onNavigateToSessionHistory = { navController.navigate("session_history") },
                                onNavigateToSearchFilters = { navController.navigate("search_filters") },
                                onNavigateToDataAi = { navController.navigate("data_ai_preferences") },
                                onNavigateToGrootAi = { navController.navigate("groot_ai") },
                                onNavigateToFocusAnalysis = { navController.navigate("focus_time_analysis") },
                                onNavigateToDistraction = { navController.navigate("distraction_analysis") },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") },
                                onNavigateToFlowGarden = { navController.navigate("flow_garden") },
                                onNavigateToPomodoro = { navController.navigate("pomodoro_screen") }
                            )
                        }
                        composable("dashboard") {
                            DashboardScreen(
                                onNavigateToTimer = { navController.navigate(Screen.Timer.route) },
                                onNavigateToTasks = { navController.navigate(Screen.Tasks.route) },
                                onNavigateToHabits = { navController.navigate(Screen.Habits.route) },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToNotifications = { navController.navigate("notifications") },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToSetIntention = { navController.navigate(Screen.Timer.route) },
                                onNavigateToSessionHistory = { navController.navigate("session_history") },
                                onNavigateToSearchFilters = { navController.navigate("search_filters") },
                                onNavigateToDataAi = { navController.navigate("data_ai_preferences") },
                                onNavigateToGrootAi = { navController.navigate("groot_ai") },
                                onNavigateToFocusAnalysis = { navController.navigate("focus_time_analysis") },
                                onNavigateToDistraction = { navController.navigate("distraction_analysis") },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") },
                                onNavigateToFlowGarden = { navController.navigate("flow_garden") },
                                onNavigateToPomodoro = { navController.navigate("pomodoro_screen") }
                            )
                        }
                        composable("activities") {
                            ActivitiesScreen(
                                initialTab = "Tasks",
                                onNavigateToHome = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") },
                                onNavigateToEditTask = { navController.navigate("edit_task") },
                                onNavigateToTimer = { navController.navigate(Screen.Timer.route) },
                                onNavigateToGrootAi = { prompt ->
                                    val encoded = if (!prompt.isNullOrBlank()) {
                                        try {
                                            java.net.URLEncoder.encode(prompt, "UTF-8")
                                        } catch (_: Exception) {
                                            ""
                                        }
                                    } else ""
                                    if (encoded.isNotBlank()) {
                                        navController.navigate("groot_ai?prompt=$encoded")
                                    } else {
                                        navController.navigate("groot_ai")
                                    }
                                }
                            )
                        }
                        composable(Screen.Tasks.route) {
                            ActivitiesScreen(
                                initialTab = "Tasks",
                                onNavigateToHome = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") },
                                onNavigateToEditTask = { navController.navigate("edit_task") },
                                onNavigateToTimer = { navController.navigate(Screen.Timer.route) },
                                onNavigateToGrootAi = { prompt ->
                                    val encoded = if (!prompt.isNullOrBlank()) {
                                        try {
                                            java.net.URLEncoder.encode(prompt, "UTF-8")
                                        } catch (_: Exception) {
                                            ""
                                        }
                                    } else ""
                                    if (encoded.isNotBlank()) {
                                        navController.navigate("groot_ai?prompt=$encoded")
                                    } else {
                                        navController.navigate("groot_ai")
                                    }
                                }
                            )
                        }
                        composable(Screen.Timer.route) {
                            TimerScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToGarden = { navController.navigate("flow_garden") }
                            )
                        }
                        composable(Screen.Habits.route) {
                            ActivitiesScreen(
                                initialTab = "Habits",
                                onNavigateToHome = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") },
                                onNavigateToEditTask = { navController.navigate("edit_task") },
                                onNavigateToTimer = { navController.navigate(Screen.Timer.route) },
                                onNavigateToGrootAi = { prompt ->
                                    val encoded = if (!prompt.isNullOrBlank()) {
                                        try {
                                            java.net.URLEncoder.encode(prompt, "UTF-8")
                                        } catch (_: Exception) {
                                            ""
                                        }
                                    } else ""
                                    if (encoded.isNotBlank()) {
                                        navController.navigate("groot_ai?prompt=$encoded")
                                    } else {
                                        navController.navigate("groot_ai")
                                    }
                                }
                            )
                        }
                        composable(Screen.Profile.route) {
                            val context = LocalContext.current
                            val coroutineScope = rememberCoroutineScope()
                            val sessionManager = remember { SessionManager.getInstance(context) }

                            ProfileScreen(
                                onNavigateToHome = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = false
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                },
                                onNavigateToTasks = { navController.navigate(Screen.Tasks.route) },
                                onNavigateToTimer = {
                                    navController.navigate(Screen.Timer.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onNavigateToInsights = { navController.navigate("focus_time_analysis") },
                                onNavigateToNotifications = { navController.navigate("notifications") },
                                onNavigateToDataAi = { navController.navigate("data_ai_preferences") },
                                onNavigateToDailyGoal = { navController.navigate("daily_focus_goal") },
                                onNavigateToExport = { navController.navigate("export_data") },
                                onNavigateToAboutFlow = { navController.navigate("about_flow") },
                                onNavigateToEditProfile = { navController.navigate("edit_profile") },
                                onNavigateToFlowGarden = { navController.navigate("flow_garden") },
                                onLogout = {
                                    coroutineScope.launch {
                                        try {
                                            com.simats.focusflow.service.FocusTimerService.resetService(applicationContext)
                                            com.simats.focusflow.utils.UsageStatsHelper.clearCache()
                                            com.simats.focusflow.data.repository.ProductivityRepository.clearUserCache()
                                            com.simats.focusflow.data.session.FocusStatsStore.clear(applicationContext)
                                        } catch (_: Exception) {}
                                        sessionManager.clearSession()
                                        navController.navigate("login") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }
                        composable("edit_task") {
                            EditTaskScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("set_intention") {
                            SetIntentionScreen(
                                onBack = { navController.popBackStack() },
                                onBeginFocus = { navController.navigate("active_session") }
                            )
                        }
                        composable("active_session") {
                            ActiveSessionScreen(
                                onBack = { navController.popBackStack() },
                                onEndSession = { navController.navigate("session_summary") },
                                onLogDistraction = { navController.navigate("log_distraction") },
                                onTakeBreak = { navController.navigate("take_breather") }
                            )
                        }
                        composable("take_breather") {
                            TakeBreatherScreen(
                                onResumeFocus = { navController.popBackStack() },
                                onSkipBreak = {
                                    com.simats.focusflow.service.FocusTimerService.skipBreak(applicationContext)
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable("log_distraction") {
                            LogDistractionScreen(
                                onBack = { navController.popBackStack() },
                                onResume = { navController.popBackStack() }
                            )
                        }
                        composable("session_summary") {
                            SessionSummaryScreen(
                                onBack = { navController.popBackStack() },
                                onSave = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(Screen.Home.route) { inclusive = true }
                                    }
                                },
                                onViewInsights = { navController.navigate("insights") },
                                onSessionDetails = { navController.navigate("session_details") },
                                onSessionHistory = { navController.navigate("session_history") }
                            )
                        }
                        composable("session_history") {
                            SessionHistoryScreen(
                                onBack = { navController.popBackStack() },
                                onSearch = { navController.navigate("search_filters") },
                                onSessionClick = { navController.navigate("session_details") }
                            )
                        }
                        composable("session_details") {
                            SessionDetailsScreen(
                                onBack = { navController.popBackStack() },
                                onViewHistory = { navController.navigate("session_history") }
                            )
                        }
                        composable("search_filters") {
                            SearchFiltersScreen(
                                onBack = { navController.popBackStack() },
                                onApply = { navController.popBackStack() }
                            )
                        }
                        composable("insights") {
                            InsightsScreen(
                                onNavigateToHome = {
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = false
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                },
                                onNavigateToTasks = { navController.navigate(Screen.Tasks.route) },
                                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                                onNavigateToFocusAnalysis = { navController.navigate("focus_time_analysis") },
                                onNavigateToDistraction = { navController.navigate("distraction_analysis") },
                                onNavigateToProgressConsistency = { navController.navigate("progress_consistency") }
                            )
                        }
                        composable("focus_time_analysis") {
                            FocusTimeAnalysisScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("distraction_analysis") {
                            DistractionAnalysisScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("ai_report") {
                            LaunchedEffect(Unit) {
                                navController.navigate("insights") {
                                    popUpTo("ai_report") { inclusive = true }
                                }
                            }
                        }
                        composable("weekly_report_details") {
                            LaunchedEffect(Unit) {
                                navController.navigate("insights") {
                                    popUpTo("weekly_report_details") { inclusive = true }
                                }
                            }
                        }
                        composable("recommendations") {
                            RecommendationsScreen(
                                onBack = { navController.popBackStack() },
                                onPlanPrediction = { navController.navigate("plan_next_day") },
                                onWhySuggestion = { navController.navigate("why_suggestion") }
                            )
                        }
                        composable("why_suggestion") {
                            WhyThisSuggestionScreen(
                                onBack = { navController.popBackStack() },
                                onApply = { navController.popBackStack() }
                            )
                        }
                        composable("plan_next_day") {
                            PlanNextDayScreen(
                                onBack = { navController.popBackStack() },
                                onReviewTasks = { navController.navigate(Screen.Tasks.route) }
                            )
                        }
                        composable("progress_consistency") {
                            ProgressConsistencyScreen(onBack = { navController.popBackStack() })
                        }
                        composable("flow_garden") {
                            FlowGardenScreen(
                                onBack = { navController.popBackStack() },
                                onStartFocus = { navController.navigate(Screen.Timer.route) }
                            )
                        }
                        composable("pomodoro_screen") {
                            PomodoroScreen(onNavigateBack = { navController.popBackStack() })
                        }
                        composable("edit_profile") {
                            EditProfileScreen(
                                onBack = { navController.popBackStack() },
                                onSaveSuccess = { navController.popBackStack() }
                            )
                        }
                        composable("about_flow") {
                            AboutFlowScreen(onBack = { navController.popBackStack() })
                        }
                        composable("daily_focus_goal") {
                            DailyFocusGoalScreen(
                                onBack = { navController.popBackStack() },
                                onSave = { navController.popBackStack() }
                            )
                        }
                        composable("export_data") {
                            ExportDataScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("notifications") {
                            NotificationsScreen(onBack = { navController.popBackStack() })
                        }
                        composable("data_ai_preferences") {
                            DataAiPreferencesScreen(onBack = { navController.popBackStack() })
                        }
                        composable("setup_profile") {
                            val setupProfileViewModel: com.simats.focusflow.ui.viewmodel.SetupProfileViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                            setupProfileViewModel.initSessionManager(sessionManager)
                            SetupProfileScreen(
                                onBack = { navController.popBackStack() },
                                onContinue = { navController.navigate("setup") },
                                onSkip = { navController.navigate("setup") },
                                viewModel = setupProfileViewModel
                            )
                        }
                        composable("avatar_selection") {
                            val avatarViewModel: com.simats.focusflow.ui.viewmodel.AvatarSelectionViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                            avatarViewModel.initSessionManager(sessionManager)
                            AvatarSelectionScreen(
                                onBack = { navController.popBackStack() },
                                onContinue = { navController.navigate("setup") },
                                onSkip = { navController.navigate("setup") },
                                avatarViewModel = avatarViewModel
                            )
                        }
                        composable("ready_setup_complete") {
                            ReadySetupCompleteScreen(
                                onBack = { navController.popBackStack() },
                                onGoToDashboard = {
                                    try {
                                        navController.graph.setStartDestination(Screen.Home.route)
                                    } catch (_: Exception) {}
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onEditPreferences = { navController.navigate("setup") }
                            )
                        }
                        composable("forgot_password") {
                            ForgotPasswordScreen(
                                onBack = { navController.popBackStack() },
                                onResetSuccess = {
                                    navController.popBackStack("login", inclusive = false)
                                }
                            )
                        }
                        composable("account_recovery") {
                            AccountRecoveryScreen(
                                onBack = { navController.popBackStack() },
                                onBackToLogin = { navController.popBackStack("login", inclusive = false) }
                            )
                        }
                        composable("task_details") {
                            TaskDetailsScreen(
                                onBack = { navController.popBackStack() },
                                onStartFocus = { navController.navigate("set_intention") },
                                onEditTask = { navController.navigate("edit_task") }
                            )
                        }
                        composable(
                            route = "groot_ai?prompt={prompt}",
                            arguments = listOf(
                                androidx.navigation.navArgument("prompt") {
                                    type = androidx.navigation.NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            val prompt = backStackEntry.arguments?.getString("prompt")
                            GrootAiScreen(
                                initialPrompt = prompt,
                                onBack = { navController.popBackStack() },
                                onNavigate = { route -> navController.navigate(route) }
                            )
                        }
                        composable("groot_ai") {
                            GrootAiScreen(
                                onBack = { navController.popBackStack() },
                                onNavigate = { route -> navController.navigate(route) }
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
}
