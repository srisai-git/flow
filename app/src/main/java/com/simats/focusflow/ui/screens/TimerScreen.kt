package com.simats.focusflow.ui.screens

import androidx.compose.animation.AnimatedVisibility
import com.simats.focusflow.ui.components.LiveTreeGrowthVisual
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simats.focusflow.data.local.FocusSessionDatabase
import com.simats.focusflow.data.models.FocusSessionRecord
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.service.SmartBreakCategory
import com.simats.focusflow.service.SmartBreakManager
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.simats.focusflow.data.session.BlockedAppsManager
import com.simats.focusflow.service.NotificationHelper
import com.simats.focusflow.ui.components.AmbientMeshGlowHeader
import com.simats.focusflow.ui.components.FocusFlowShieldBadge
import com.simats.focusflow.ui.components.SelectBlockedAppsSheet
import com.simats.focusflow.ui.components.bounceClick
import com.simats.focusflow.ui.theme.FocusFlowTheme
import com.simats.focusflow.ui.viewmodel.TimerMode
import com.simats.focusflow.ui.viewmodel.TimerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(
    onNavigateBack: () -> Unit = {},
    onNavigateToGarden: () -> Unit = {},
    viewModel: TimerViewModel = viewModel()
) {
    val context = LocalContext.current
    val colors = FocusFlowTheme.colors

    val blockedAppsManager = remember { BlockedAppsManager.getInstance(context) }
    val blockedPackages by blockedAppsManager.blockedPackagesFlow.collectAsState()
    var showSelectBlockedAppsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.initSessionManager(context, SessionManager.getInstance(context))
        blockedAppsManager.refreshBlockedPackages()
    }

    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClockTimePicker by remember { mutableStateOf(false) }
    var showUsagePermissionDialog by remember { mutableStateOf(false) }
    var isStrictFocus by rememberSaveable { mutableStateOf(false) }
    var hasAccessibilityPermission by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var backgroundJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val refreshPermissions = {
        hasAccessibilityPermission = com.simats.focusflow.service.FocusBlockerAccessibilityService.isAccessibilityServiceEnabled(context)
    }

    val focusSessions = remember(state.recentSessions) {
        state.recentSessions.filter { !it.sessionType.contains("break", ignoreCase = true) }
    }

    LaunchedEffect(Unit) {
        isStrictFocus = com.simats.focusflow.service.FocusTimerService.timerStateFlow.value.isStrictFocus
        refreshPermissions()
    }

    DisposableEffect(lifecycleOwner, isStrictFocus, state.isRunning) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                scope.launch {
                    delay(300L)
                    refreshPermissions()
                }
            }
            if (state.isRunning && state.remainingSeconds > 0 && event == Lifecycle.Event.ON_STOP) {
                val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                if (pm?.isInteractive != false) {
                    viewModel.markStrictViolation()
                }
            }
            if (isStrictFocus && state.isRunning) {
                if (event == Lifecycle.Event.ON_STOP) {
                    backgroundJob?.cancel()
                    backgroundJob = scope.launch(Dispatchers.IO) {
                        delay(10000L)
                        if (lifecycleOwner.lifecycle.currentState < Lifecycle.State.STARTED && state.isRunning) {
                            try {
                                val sessionMgr = SessionManager.getInstance(context)
                                val session = sessionMgr.userSessionFlow.first()
                                val uId = session.userId ?: 1
                                val repo = ProductivityRepository()
                                repo.logDistraction(
                                    userId = uId,
                                    reason = "App backgrounded during focus",
                                    category = "Digital",
                                    durationSeconds = 10
                                )
                                val localDb = FocusSessionDatabase.getInstance(context)
                                localDb.insertDistraction(
                                    userId = uId,
                                    reason = "App backgrounded during focus",
                                    category = "Digital",
                                    durationSeconds = 10
                                )
                                NotificationHelper.showNotification(
                                    context = context,
                                    title = "Strict Focus Alert",
                                    body = "App was backgrounded during active focus. Return to stay in flow!",
                                    route = "timer"
                                )
                            } catch (_: Exception) {}
                        }
                    }
                } else if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                    backgroundJob?.cancel()
                    backgroundJob = null
                    refreshPermissions()
                }
            } else if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            backgroundJob?.cancel()
        }
    }

    LaunchedEffect(state.remainingSeconds) {
        if (state.remainingSeconds == 0 && state.totalSeconds > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    if (showSelectBlockedAppsSheet) {
        SelectBlockedAppsSheet(
            onDismiss = {
                showSelectBlockedAppsSheet = false
                blockedAppsManager.refreshBlockedPackages()
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(colors.background)
        ) {
            AmbientMeshGlowHeader(height = 260.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FOCUSFLOW",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryLight,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Focus Timer",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (state.currentMode != TimerMode.FOCUS) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Break in Progress",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF10B981)
                            )
                            Text(
                                text = "Rest and recharge before next flow interval",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.skipBreak()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Skip Break", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            var showCustomActivityDialog by remember { mutableStateOf(false) }
            var customActivityInput by remember { mutableStateOf("") }
            val presetActivities = remember {
                listOf("Study / Exam Prep", "Coding / Project", "Reading", "Assignment", "Deep Work")
            }

            if (state.isRunning && !state.isBreak) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF12101E),
                    border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Focusing on: ${state.selectedActivity}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFC4B5FD),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            } else if (!state.isBreak) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "What activity are you working on?",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetActivities.forEach { act ->
                            val isSelected = state.selectedActivity == act
                            Surface(
                                onClick = { viewModel.setSelectedActivity(act) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFF7C3AED) else Color(0xFF12101E),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF8B5CF6) else Color(0xFF262338)
                                )
                            ) {
                                Text(
                                    text = act,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                        val isCustom = state.selectedActivity !in presetActivities
                        Surface(
                            onClick = {
                                customActivityInput = if (isCustom) state.selectedActivity else ""
                                showCustomActivityDialog = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isCustom) Color(0xFF7C3AED) else Color(0xFF12101E),
                            border = BorderStroke(
                                1.dp,
                                if (isCustom) Color(0xFF8B5CF6) else Color(0xFF262338)
                            )
                        ) {
                            Text(
                                text = if (isCustom) state.selectedActivity else "+ Custom",
                                fontSize = 11.5.sp,
                                fontWeight = if (isCustom) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCustom) Color.White else Color(0xFFC4B5FD),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (showCustomActivityDialog) {
                AlertDialog(
                    onDismissRequest = { showCustomActivityDialog = false },
                    containerColor = Color(0xFF12101E),
                    title = {
                        Text("Custom Activity", color = Color.White, fontWeight = FontWeight.Bold)
                    },
                    text = {
                        OutlinedTextField(
                            value = customActivityInput,
                            onValueChange = { customActivityInput = it },
                            placeholder = { Text("e.g. Math Revision") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF8B5CF6),
                                unfocusedBorderColor = Color(0xFF262338),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (customActivityInput.isNotBlank()) {
                                    viewModel.setSelectedActivity(customActivityInput.trim())
                                }
                                showCustomActivityDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                        ) {
                            Text("Save", color = Color.White)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCustomActivityDialog = false }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                    }
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    onClick = { viewModel.setSettingsOpen(true) },
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.bounceClick()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = colors.primaryLight,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Interval: ",
                            fontSize = 12.5.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "${state.getDurationMinutes(state.currentMode)} Minutes",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryLight
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "• Tap to adjust",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                if (state.currentMode == TimerMode.FOCUS) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(5, 15, 25, 45, 60).forEach { mins ->
                            val isCurrent = state.focusMinutes == mins
                            Surface(
                                onClick = {
                                    viewModel.updateCustomDurations(
                                        focus = mins,
                                        shortBreak = state.shortBreakMinutes,
                                        longBreak = state.longBreakMinutes
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent) colors.primary.copy(alpha = 0.18f) else colors.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) colors.primary else colors.border
                                ),
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .bounceClick()
                            ) {
                                Text(
                                    text = "${mins}m",
                                    fontSize = 12.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) colors.primaryLight else colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.smartBreakPromptVisible && !state.isMidSessionBreakActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    SmartBreakBannerCard(
                        category = state.smartBreakCategory,
                        title = state.smartBreakTitle,
                        suggestion = state.smartBreakSuggestion ?: "Take a few sips of water to keep your focus sharp.",
                        reason = state.smartBreakReason,
                        durationMinutes = state.smartBreakDurationMinutes,
                        onTakeBreak = { viewModel.startMidSessionBreak() },
                        onDismiss = { viewModel.skipMidSessionBreak() }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            AnimatedVisibility(
                visible = state.isMidSessionBreakActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    ActiveMicroBreakBanner(
                        onResumeFocus = { viewModel.skipBreak() }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (state.currentMode == TimerMode.FOCUS) {
                val hasTreeViolation by com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolationFlow.collectAsState()
                val elapsedRatio = if (state.totalSeconds > 0) {
                    (state.totalSeconds - state.remainingSeconds).toFloat() / state.totalSeconds.toFloat()
                } else 0f
                LiveTreeGrowthVisual(
                    progress = elapsedRatio,
                    isCompleted = state.remainingSeconds == 0 && !hasTreeViolation,
                    isWithered = hasTreeViolation,
                    isRunning = state.isRunning,
                    durationMinutes = state.focusMinutes
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            TimerCountdownDial(
                remainingSeconds = state.remainingSeconds,
                totalSeconds = state.totalSeconds,
                isRunning = state.isRunning,
                onClockClick = {
                    if (!state.isRunning) {
                        showClockTimePicker = true
                    }
                }
            )

            Spacer(modifier = Modifier.height(32.dp))

            val hairlineBorder = colors.cardBorderBrush

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.resetTimer()
                    },
                    shape = CircleShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, hairlineBorder),
                    modifier = Modifier
                        .size(54.dp)
                        .bounceClick()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset Timer",
                            tint = colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(22.dp))

                Surface(
                    onClick = {
                        if (state.isRunning) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        viewModel.toggleStartPause()
                    },
                    modifier = Modifier
                        .height(64.dp)
                        .width(150.dp)
                        .bounceClick(),
                    shape = RoundedCornerShape(32.dp),
                    color = Color(0xFF8B5CF6),
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.30f), Color.Transparent)
                        )
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isRunning) "Pause" else "Start",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isRunning) "Pause" else "Start",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.width(22.dp))

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.skipSession()
                    },
                    shape = CircleShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, hairlineBorder),
                    modifier = Modifier
                        .size(54.dp)
                        .bounceClick()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Skip Session",
                            tint = colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, hairlineBorder)
            ) {
                Text(
                    text = "Sessions completed today: ${state.completedSessions}",
                    fontSize = 12.sp,
                    color = if (colors.isDark) Color(0xFFC4B5FD) else colors.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                onClick = onNavigateToGarden,
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF10B981).copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                modifier = Modifier.bounceClick()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Park,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "View Garden",
                        fontSize = 12.sp,
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (state.isRunning && !state.isBreak && state.focusMinutes >= SmartBreakManager.MIN_ELIGIBLE_MINUTES && !state.isMidSessionBreakActive && !state.smartBreakPromptVisible) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = { viewModel.requestSmartBreak() },
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF7C3AED).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.45f)),
                    modifier = Modifier.bounceClick()
                ) {
                    Text(
                        text = "Take Smart Break",
                        fontSize = 12.sp,
                        color = Color(0xFFC4B5FD),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val strictScale by animateFloatAsState(
                targetValue = if (isStrictFocus) 1.04f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "StrictShieldScale"
            )

            val strictBorderColor by animateColorAsState(
                targetValue = if (isStrictFocus) {
                    Color(0xFF8B5CF6).copy(alpha = 0.50f)
                } else {
                    if (colors.isDark) Color(0xFF2D264B) else Color(0xFFE5E7EB)
                },
                animationSpec = tween(durationMillis = 350),
                label = "StrictBorderGlow"
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isStrictFocus) {
                    if (colors.isDark) Color(0xFF181526) else Color(0xFFF5F3FF)
                } else {
                    if (colors.isDark) Color(0xFF13111C) else Color(0xFFFFFFFF)
                },
                border = BorderStroke(1.dp, strictBorderColor),
                shadowElevation = if (isStrictFocus) 2.dp else 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .bounceClick()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FocusFlowShieldBadge(
                                modifier = Modifier
                                    .size(44.dp)
                                    .scale(strictScale)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "Strict Focus Mode",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (colors.isDark) colors.textPrimary else Color(0xFF111827)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Blocks distracting apps during focus.",
                                    fontSize = 13.sp,
                                    color = if (colors.isDark) colors.textMuted else Color(0xFF6B7280),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = isStrictFocus,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    isStrictFocus = true
                                    com.simats.focusflow.service.FocusTimerService.setStrictFocus(context, true)
                                    refreshPermissions()
                                } else {
                                    isStrictFocus = false
                                    com.simats.focusflow.service.FocusTimerService.setStrictFocus(context, false)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF7C3AED),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFE5E7EB),
                                uncheckedBorderColor = Color(0xFFD1D5DB)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    HorizontalDivider(
                        color = if (colors.isDark) Color(0xFF262338) else Color(0xFFE5E7EB),
                        thickness = 1.dp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSelectBlockedAppsSheet = true }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blocked apps (${blockedPackages.size} selected)",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (colors.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Customize",
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Select Apps",
                                tint = if (colors.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (isStrictFocus && !hasAccessibilityPermission) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(
                        1.dp,
                        Color(0xFFF59E0B).copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "STRICT APP BLOCKER SETUP",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF59E0B),
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Setup Needed",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF59E0B)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Accessibility Service",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Required to detect and lock out blocked apps instantly",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                            Button(
                                onClick = {
                                    com.simats.focusflow.service.FocusBlockerAccessibilityService.openAccessibilitySettings(context, force = true)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Enable", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT FOCUS SESSIONS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryLight,
                    letterSpacing = 1.sp
                )

                Text(
                    text = "View All (${focusSessions.size})",
                    fontSize = 12.sp,
                    color = colors.primaryLight,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { viewModel.setHistoryOpen(true) }
                        .bounceClick()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (focusSessions.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassBottom,
                            contentDescription = null,
                            tint = colors.primaryLight,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No focus sessions recorded yet. Start a session above!",
                            fontSize = 13.sp,
                            color = colors.textMuted
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    focusSessions.take(3).forEach { session ->
                        FocusSessionItemCard(session = session)
                    }
                }
            }

            Spacer(modifier = Modifier.height(96.dp))
        }

        if (state.isSettingsOpen) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.setSettingsOpen(false) },
                containerColor = colors.surface,
                scrimColor = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.border)
                    )
                }
            ) {
                CustomizeDurationsSheet(
                    currentFocus = state.focusMinutes,
                    currentShortBreak = state.shortBreakMinutes,
                    currentLongBreak = state.longBreakMinutes,
                    smartMidBreaksEnabled = state.smartMidBreaksEnabled,
                    onToggleSmartMidBreaks = { viewModel.setSmartMidBreaksEnabled(it) },
                    onDismiss = { viewModel.setSettingsOpen(false) },
                    onSave = { f, sb, lb ->
                        viewModel.updateCustomDurations(f, sb, lb)
                    }
                )
            }
        }

        if (state.isHistoryOpen) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.setHistoryOpen(false) },
                containerColor = colors.surface,
                scrimColor = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.border)
                    )
                }
            ) {
                SessionHistorySheet(
                    sessions = focusSessions,
                    onDismiss = { viewModel.setHistoryOpen(false) }
                )
            }
        }

        if (showClockTimePicker) {
            ClockTimePickerDialog(
                initialMinutes = state.focusMinutes,
                onDismiss = { showClockTimePicker = false },
                onConfirm = { hours, minutes ->
                    viewModel.setCustomFocusDuration(hours, minutes)
                    showClockTimePicker = false
                }
            )
        }

        if (showUsagePermissionDialog) {
            AlertDialog(
                onDismissRequest = { showUsagePermissionDialog = false },
                title = {
                    Text(
                        text = "Usage Access Required",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "Strict Focus Mode blocks distracting apps and shields your focus sessions. Please grant Usage Access permission to enable real-time app protection.",
                        color = colors.textMuted,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showUsagePermissionDialog = false
                            isStrictFocus = true
                            com.simats.focusflow.service.FocusTimerService.setStrictFocus(context, true)
                            com.simats.focusflow.utils.UsageStatsHelper.openUsageAccessSettings(context)
                        }
                    ) {
                        Text("Grant Permission", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showUsagePermissionDialog = false
                            isStrictFocus = false
                            com.simats.focusflow.service.FocusTimerService.setStrictFocus(context, false)
                        }
                    ) {
                        Text("Cancel", color = colors.textMuted)
                    }
                },
                containerColor = colors.surface,
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}
}



@Composable
private fun SessionHistorySheet(
    sessions: List<FocusSessionRecord>,
    onDismiss: () -> Unit
) {
    val colors = FocusFlowTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 36.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SESSION HISTORY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryLight,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "Logged Focus Sessions",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No focus session records found in database.",
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sessions.forEach { s ->
                    FocusSessionItemCard(session = s)
                }
            }
        }
    }
}

private fun formatRecentSessionDate(rawDate: String): String {
    if (rawDate.isBlank()) return "Recent"
    val clean = rawDate.trim()
    val parsedDate = try {
        when {
            clean.contains("T") -> SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).parse(clean.substringBefore("."))
            clean.length >= 19 -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).parse(clean.take(19))
            clean.length == 16 -> SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).parse(clean)
            clean.length == 10 -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(clean)
            else -> null
        }
    } catch (_: Exception) { null }

    if (parsedDate == null) {
        return if (clean.length >= 16) clean.substring(0, 16) else clean
    }

    val nowCal = Calendar.getInstance()
    val sessionCal = Calendar.getInstance().apply { time = parsedDate }

    val isSameYear = nowCal.get(Calendar.YEAR) == sessionCal.get(Calendar.YEAR)
    val isToday = isSameYear && nowCal.get(Calendar.DAY_OF_YEAR) == sessionCal.get(Calendar.DAY_OF_YEAR)

    val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = isSameYear && yestCal.get(Calendar.DAY_OF_YEAR) == sessionCal.get(Calendar.DAY_OF_YEAR)

    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeStr = timeFormat.format(parsedDate)

    return when {
        isToday -> "Today, $timeStr"
        isYesterday -> "Yesterday, $timeStr"
        isSameYear -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(parsedDate)
        else -> SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault()).format(parsedDate)
    }
}

@Composable
private fun FocusSessionItemCard(session: FocusSessionRecord) {
    val colors = FocusFlowTheme.colors

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassBottom,
                        contentDescription = null,
                        tint = colors.primaryLight,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = "${session.durationMinutes} min Focus",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    val tag = if (session.tag.isNotBlank() && session.tag != "Focus Sprint" && session.tag != "General") {
                        session.tag
                    } else if (session.taskTitle.isNotBlank()) {
                        session.taskTitle
                    } else if (session.taskCategory.isNotBlank()) {
                        session.taskCategory
                    } else {
                        "Deep Work"
                    }

                    val dateToDisplay = formatRecentSessionDate(session.completedAt.ifBlank { session.startedAt })

                    Text(
                        text = "$tag • $dateToDisplay",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            }

            if (!session.isSynced) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Syncing",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Sync pending",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF59E0B)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Completed",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }
            }
        }
    }
}



@Composable
private fun SmartBreakBannerCard(
    category: SmartBreakCategory,
    title: String,
    suggestion: String,
    reason: String,
    durationMinutes: Int,
    onTakeBreak: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FocusFlowTheme.colors
    val accentColor = if (colors.isDark) colors.primaryLight else colors.primary
    val categoryIcon = when (category) {
        SmartBreakCategory.HYDRATION -> Icons.Default.WaterDrop
        SmartBreakCategory.MEAL -> Icons.Default.Restaurant
        SmartBreakCategory.WALK_STRETCH -> Icons.Default.DirectionsWalk
        SmartBreakCategory.MINI_MEDITATION -> Icons.Default.SelfImprovement
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.14f))
                        .border(1.dp, colors.primary.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "SMART MICRO-BREAK (${durationMinutes}M)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = accentColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = suggestion,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = reason,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = colors.textMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onTakeBreak,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .bounceClick()
                ) {
                    Text(
                        text = "Take 2-Min Break",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.32f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.surfaceVariant,
                        contentColor = accentColor
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    Text(
                        text = "Dismiss / Keep Focusing",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveMicroBreakBanner(
    onResumeFocus: () -> Unit
) {
    val colors = FocusFlowTheme.colors
    val accentColor = if (colors.isDark) colors.primaryLight else colors.primary

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Micro-Break Active",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Focus paused safely without breaking strict streak.",
                    fontSize = 11.sp,
                    color = colors.textMuted
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            TextButton(
                onClick = onResumeFocus,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Resume Focus",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }
    }
}

@Composable
private fun CustomizeDurationsSheet(
    currentFocus: Int,
    currentShortBreak: Int,
    currentLongBreak: Int,
    smartMidBreaksEnabled: Boolean,
    onToggleSmartMidBreaks: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (focus: Int, shortBreak: Int, longBreak: Int) -> Unit
) {
    val colors = FocusFlowTheme.colors
    var focusVal by remember { mutableFloatStateOf(currentFocus.coerceIn(5, 90).toFloat()) }
    var shortBreakVal by remember { mutableFloatStateOf(currentShortBreak.toFloat()) }
    var longBreakVal by remember { mutableFloatStateOf(currentLongBreak.toFloat()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 36.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Timer Durations",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Focus Interval", fontSize = 14.sp, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Text("${focusVal.roundToInt()} min", fontSize = 14.sp, color = colors.primaryLight, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = focusVal,
            onValueChange = { focusVal = it },
            valueRange = 1f..90f,
            steps = 88,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceVariant
            )
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Short Break", fontSize = 14.sp, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Text("${shortBreakVal.roundToInt()} min", fontSize = 14.sp, color = colors.primaryLight, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = shortBreakVal,
            onValueChange = { shortBreakVal = it },
            valueRange = 1f..15f,
            steps = 13,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceVariant
            )
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Long Break", fontSize = 14.sp, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Text("${longBreakVal.roundToInt()} min", fontSize = 14.sp, color = colors.primaryLight, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = longBreakVal,
            onValueChange = { longBreakVal = it },
            valueRange = 10f..30f,
            steps = 3,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceVariant
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceVariant,
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Mid-Session Breaks",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Hydration, stretch, and reset prompts for 30m+ sessions",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = smartMidBreaksEnabled,
                    onCheckedChange = onToggleSmartMidBreaks,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.primary,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.border
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                onSave(focusVal.roundToInt(), shortBreakVal.roundToInt(), longBreakVal.roundToInt())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .bounceClick(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White)
        ) {
            Text(
                text = "Apply Durations",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}



@Composable
private fun TimerCountdownDial(
    remainingSeconds: Int,
    totalSeconds: Int,
    isRunning: Boolean,
    onClockClick: (() -> Unit)? = null
) {
    val colors = FocusFlowTheme.colors
    val surfaceVariant = colors.surfaceVariant

    val targetProgress = remember(remainingSeconds, totalSeconds) {
        if (totalSeconds > 0) remainingSeconds.toFloat() / totalSeconds.toFloat() else 0f
    }
    val animatedProgressState = animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 350),
        label = "timerProgress"
    )

    val elapsedFraction = remember(remainingSeconds, totalSeconds) {
        if (totalSeconds > 0) ((totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    }

    val currentRingColor = remember(elapsedFraction) {
        if (elapsedFraction < 0.5f) {
            androidx.compose.ui.graphics.lerp(Color(0xFF06B6D4), Color(0xFF8B5CF6), elapsedFraction * 2f)
        } else {
            androidx.compose.ui.graphics.lerp(Color(0xFF8B5CF6), Color(0xFF10B981), (elapsedFraction - 0.5f) * 2f)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "timerRingPulse")
    val pulseGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseGlowAlpha"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringRotation"
    )

    val formattedTime = remember(remainingSeconds) {
        val mins = remainingSeconds / 60
        val secs = remainingSeconds % 60
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    val sweepBrush = remember(currentRingColor) {
        Brush.sweepGradient(
            listOf(
                Color(0xFF06B6D4),
                Color(0xFF8B5CF6),
                Color(0xFF10B981),
                currentRingColor,
                Color(0xFF06B6D4)
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val dialSize = minOf(maxWidth * 0.72f, 250.dp).coerceAtLeast(180.dp)
        Box(
            modifier = Modifier
                .size(dialSize)
                .then(
                    if (!isRunning && onClockClick != null) {
                        Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onClockClick
                            )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val strokeWidthPx = remember(density) { with(density) { 12.dp.toPx() } }
            val glowWidthPx = remember(density) { with(density) { 22.dp.toPx() } }
            val bgStroke = remember(strokeWidthPx) { Stroke(width = strokeWidthPx) }
            val arcStroke = remember(strokeWidthPx) { Stroke(width = strokeWidthPx, cap = StrokeCap.Round) }
            val glowStroke = remember(glowWidthPx) { Stroke(width = glowWidthPx, cap = StrokeCap.Round) }
            val clipOvalPath = remember { androidx.compose.ui.graphics.Path() }
            val wavePath = remember { androidx.compose.ui.graphics.Path() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width <= 0f || size.height <= 0f || size.minDimension <= strokeWidthPx * 2f) return@Canvas
                val pad = strokeWidthPx / 2f
                val innerDiameter = size.minDimension - strokeWidthPx * 2f

                clipOvalPath.reset()
                clipOvalPath.addOval(androidx.compose.ui.geometry.Rect(strokeWidthPx, strokeWidthPx, size.width - strokeWidthPx, size.height - strokeWidthPx))

                clipPath(clipOvalPath) {
                    val progressVal = animatedProgressState.value.coerceIn(0f, 1f)
                    val liquidLevelY = size.height - (size.height - strokeWidthPx * 2f) * progressVal - strokeWidthPx
                    wavePath.reset()
                    val amplitude = if (isRunning) 6.dp.toPx() else 2.5.dp.toPx()
                    val waveLen = size.width * 0.75f
                    wavePath.moveTo(0f, size.height)
                    wavePath.lineTo(0f, liquidLevelY)
                    var wx = 0f
                    while (wx <= size.width) {
                        val wy = liquidLevelY + kotlin.math.sin((wx / waveLen) * 2 * Math.PI.toFloat() + wavePhase) * amplitude
                        wavePath.lineTo(wx, wy)
                        wx += 4f
                    }
                    wavePath.lineTo(size.width, size.height)
                    wavePath.close()

                    drawPath(
                        path = wavePath,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color(0xFF06B6D4).copy(alpha = 0.16f),
                                Color(0xFF8B5CF6).copy(alpha = 0.32f),
                                Color(0xFF10B981).copy(alpha = 0.42f)
                            ),
                            startY = liquidLevelY,
                            endY = size.height
                        )
                    )
                }

                drawCircle(
                    color = surfaceVariant,
                    style = bgStroke
                )

                if (totalSeconds > 0) {
                    val currentStartAngle = -90f
                    drawArc(
                        brush = sweepBrush,
                        startAngle = currentStartAngle,
                        sweepAngle = animatedProgressState.value * 360f,
                        useCenter = false,
                        style = glowStroke,
                        alpha = if (isRunning) pulseGlowAlpha else 0.22f
                    )

                    drawArc(
                        brush = sweepBrush,
                        startAngle = currentStartAngle,
                        sweepAngle = animatedProgressState.value * 360f,
                        useCenter = false,
                        style = arcStroke
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formattedTime,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isRunning) "In Deep Flow" else "Tap clock to adjust",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRunning) currentRingColor else colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun ClockTimePickerDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (hours: Int, minutes: Int) -> Unit
) {
    val colors = FocusFlowTheme.colors
    var hours by remember { mutableIntStateOf((initialMinutes / 60).coerceIn(0, 3)) }
    var minutes by remember { mutableIntStateOf((initialMinutes % 60).coerceIn(0, 59)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = "SET DURATION",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryLight,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Focus Timer Duration",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.background,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.width(96.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "HOURS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryLight,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            IconButton(
                                onClick = { if (hours < 12) hours++ },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Plus hour", tint = colors.textPrimary)
                            }
                            Text(
                                text = String.format(Locale.US, "%02d", hours),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            IconButton(
                                onClick = { if (hours > 0) hours-- },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minus hour", tint = colors.textPrimary)
                            }
                        }
                    }

                    Text(
                        text = ":",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryLight,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.background,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.width(96.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "MINUTES",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryLight,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            IconButton(
                                onClick = {
                                    if (hours * 60 + minutes < 720) {
                                        if (minutes < 55) minutes += 5
                                        else if (hours < 12) {
                                            hours++
                                            minutes = 0
                                        }
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Plus minutes", tint = colors.textPrimary)
                            }
                            Text(
                                text = String.format(Locale.US, "%02d", minutes),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            IconButton(
                                onClick = {
                                    val currentTotal = hours * 60 + minutes
                                    if (currentTotal > 1) {
                                        if (minutes >= 5) minutes -= 5
                                        else if (hours > 0) {
                                            hours--
                                            minutes = 55
                                        } else {
                                            minutes = 1
                                        }
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minus minutes", tint = colors.textPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 25, 45, 60, 90, 120, 180).forEach { preset ->
                        val pHours = preset / 60
                        val pMins = preset % 60
                        val isSelected = (hours * 60 + minutes) == preset
                        Surface(
                            onClick = {
                                hours = pHours
                                minutes = pMins
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.2f) else colors.surfaceVariant,
                            border = BorderStroke(1.dp, if (isSelected) colors.primary else Color.Transparent),
                            modifier = Modifier.bounceClick()
                        ) {
                            Text(
                                text = "${preset}m",
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) colors.primaryLight else colors.textMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val totalMins = (hours * 60 + minutes).coerceIn(1, 720)
                Text(
                    text = "Total Focus Time: $totalMins minutes",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalTotal = (hours * 60 + minutes).coerceIn(1, 720)
                    onConfirm(finalTotal / 60, finalTotal % 60)
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Set Timer", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textMuted)
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun TimerScreenPreview() {
    TimerScreen()
}
