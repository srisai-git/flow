package com.simats.focusflow.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.focusflow.data.session.FocusStatsStore
import com.simats.focusflow.data.session.TreePartCounts
import com.simats.focusflow.service.FocusTimerService
import com.simats.focusflow.ui.components.ForestBaseCanvas
import com.simats.focusflow.ui.components.drawAdditiveVectorTree
import com.simats.focusflow.ui.theme.FocusFlowTheme
import com.simats.focusflow.ui.viewmodel.TimerMode
import com.simats.focusflow.ui.viewmodel.TimerViewModel
import java.util.Locale
import kotlin.math.PI

private fun formatForestTime(totalMinutes: Int): String {
    val hrs = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
}

private fun formatRemainingTimer(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

@Composable
fun FlowGardenScreen(
    onBack: () -> Unit = {},
    onStartFocus: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = FocusFlowTheme.colors
    val focusStats by FocusStatsStore.statsFlow.collectAsState()
    val activityLogs by FocusStatsStore.activityLogsFlow.collectAsState()
    val timerState by FocusTimerService.timerStateFlow.collectAsState()
    val hasViolation by TimerViewModel.hasSessionViolationFlow.collectAsState()

    LaunchedEffect(Unit) {
        FocusStatsStore.recalculateForToday(context)
    }

    val healthyCount = maxOf(
        focusStats.treesGrown,
        activityLogs.count { it.treeStatus == "grown" || it.status.equals("completed", ignoreCase = true) }
    )
    val witheredCount = maxOf(
        focusStats.treesWithered,
        activityLogs.count { it.treeStatus == "withered" || !it.status.equals("completed", ignoreCase = true) }
    )
    val totalCleanMinutes = maxOf(
        focusStats.totalCompletedMinutes,
        activityLogs.filter { it.status.equals("completed", ignoreCase = true) }.sumOf { it.durationMinutes }
    )

    val isFocusSessionActive = timerState.isRunning && timerState.currentMode == TimerMode.FOCUS
    val elapsedProgress = if (timerState.totalSeconds > 0) {
        ((timerState.totalSeconds - timerState.remainingSeconds).toFloat() / timerState.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val baseParts = TreePartCounts(
        stemsCount = focusStats.todayStemsCount,
        branchesCount = focusStats.todayBranchesCount,
        leavesCount = focusStats.todayLeavesCount,
        fruitsCount = focusStats.todayFruitsCount,
        witheredCount = focusStats.todayWitheredCount
    )
    val displayParts = if (isFocusSessionActive) {
        FocusStatsStore.previewBundledPartsWithSession(baseParts, timerState.focusMinutes, isWithered = hasViolation)
    } else {
        baseParts
    }

    val heroScale by animateFloatAsState(
        targetValue = when {
            hasViolation -> 0.94f
            displayParts.fruitsCount > 0 -> 1.06f
            displayParts.branchesCount > 0 -> 1.02f
            else -> 0.95f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "gardenHeroScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "gardenHeroPulse")
    val blossomPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gardenFruitPulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.surface, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Flow Garden",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Today's Additive Vector Tree & Past Forest",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (isFocusSessionActive && hasViolation) Color(0xFFB45309).copy(alpha = 0.5f)
                    else Color(0xFF10B981).copy(alpha = 0.3f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(206.dp)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (colors.isDark) {
                                        listOf(Color(0xFF121024), Color(0xFF070510))
                                    } else {
                                        listOf(Color(0xFFECFDF5), Color(0xFFF8FAFC))
                                    }
                                ),
                                shape = RoundedCornerShape(18.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            val scale = (minOf(size.width, size.height) * 0.40f) * heroScale
                            drawAdditiveVectorTree(
                                base = Offset(size.width * 0.50f, size.height * 0.88f),
                                scale = scale,
                                stemsCount = displayParts.stemsCount,
                                branchesCount = displayParts.branchesCount,
                                leavesCount = displayParts.leavesCount,
                                fruitsCount = displayParts.fruitsCount,
                                witheredCount = displayParts.witheredCount,
                                blossomPulse = blossomPulse
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isFocusSessionActive) {
                        Text(
                            text = formatRemainingTimer(timerState.remainingSeconds),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (hasViolation) Color(0xFFD97706) else colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (hasViolation) {
                                "Your sprint was interrupted — +1 withered leaf mark pending."
                            } else {
                                "${FocusStatsStore.bundledRewardLabel(timerState.focusMinutes)} • ${(elapsedProgress * 100).toInt()}%"
                            },
                            fontSize = 12.5.sp,
                            color = if (hasViolation) Color(0xFFF59E0B) else Color(0xFF10B981),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = "Today's Live Tree • ${focusStats.todayFocusMinutes}m focused",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Complete clean focus sprints to grow your garden.",
                            fontSize = 11.5.sp,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onStartFocus,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Start Focus to Grow",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GardenSummaryPill(
                    label = "Past Days",
                    value = "${focusStats.pastForestTrees.size}",
                    accent = Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                GardenSummaryPill(
                    label = "Today",
                    value = "${focusStats.todayFocusMinutes}m",
                    accent = colors.primaryLight,
                    modifier = Modifier.weight(1f)
                )
                GardenSummaryPill(
                    label = "Forest Time",
                    value = formatForestTime(totalCleanMinutes),
                    accent = Color(0xFFD97706),
                    modifier = Modifier.weight(1f)
                )
            }

            ForestBaseCanvas(
                trees = activityLogs,
                treesGrown = healthyCount,
                treesWithered = witheredCount,
                title = "Past Days Isometric Forest",
                subtitle = "${focusStats.pastForestTrees.size} previous days planted • Tap any tree to inspect",
                showTodaySlot = false,
                canvasHeightDp = 360
            )
        }
    }
}

@Composable
private fun GardenSummaryPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = FocusFlowTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.5.sp,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
