package com.simats.focusflow.ui.components

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.focusflow.data.session.ActivitySessionLog
import com.simats.focusflow.ui.theme.FocusFlowTheme
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private data class DailyFocusBarPoint(
    val dateKey: String,
    val dayLabel: String,
    val minutes: Int,
    val isToday: Boolean
)

private fun resolveActivityIcon(activityType: String): ImageVector {
    val lower = activityType.lowercase(Locale.getDefault())
    return when {
        lower.contains("coding") || lower.contains("project") || lower.contains("dev") -> Icons.Default.Code
        lower.contains("read") || lower.contains("book") -> Icons.AutoMirrored.Filled.MenuBook
        lower.contains("study") || lower.contains("exam") -> Icons.Default.School
        lower.contains("assign") || lower.contains("homework") -> Icons.AutoMirrored.Filled.Assignment
        else -> Icons.Default.HourglassBottom
    }
}

private fun formatAuditTimestamp(millis: Long): String {
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(millis))
}

@SuppressLint("NewApi")
private fun buildSevenDayFocusBars(activityLogs: List<ActivitySessionLog>): List<DailyFocusBarPoint> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val minutesByDate = mutableMapOf<String, Int>()
    activityLogs.forEach { log ->
        if (log.status.equals("completed", ignoreCase = true)) {
            val localDate = Instant.ofEpochMilli(log.timestampMillis).atZone(zone).toLocalDate()
            val key = localDate.toString()
            minutesByDate[key] = (minutesByDate[key] ?: 0) + log.durationMinutes
        }
    }
    return (6 downTo 0).map { offset ->
        val day = today.minusDays(offset.toLong())
        val key = day.toString()
        DailyFocusBarPoint(
            dateKey = key,
            dayLabel = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
            minutes = minutesByDate[key] ?: 0,
            isToday = offset == 0
        )
    }
}

@Composable
fun FocusActivitySection(
    activityLogs: List<ActivitySessionLog>,
    modifier: Modifier = Modifier
) {
    val colors = FocusFlowTheme.colors
    var expanded by remember { mutableStateOf(false) }

    val sevenDayBars = remember(activityLogs) { buildSevenDayFocusBars(activityLogs) }
    val maxDayMinutes = remember(sevenDayBars) { sevenDayBars.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1 }
    val totalWeekMinutes = remember(sevenDayBars) { sevenDayBars.sumOf { it.minutes } }

    val breakdown = remember(activityLogs) {
        activityLogs
            .filter { it.status.equals("completed", ignoreCase = true) }
            .groupBy { it.activityType.ifBlank { "Study / Exam Prep" } }
            .map { (category, list) -> category to list.sumOf { it.durationMinutes } }
            .sortedByDescending { it.second }
    }
    val totalMinutesAll = remember(breakdown) { breakdown.sumOf { it.second }.coerceAtLeast(1) }
    val visibleLogs = remember(activityLogs, expanded) {
        if (expanded) activityLogs.take(25) else activityLogs.take(5)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FOCUS ACTIVITY",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primaryLight,
                letterSpacing = 1.2.sp
            )
            if (activityLogs.size > 5) {
                Text(
                    text = if (expanded) "Show Less" else "View All (${activityLogs.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    modifier = Modifier.clickable { expanded = !expanded }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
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
                        text = "Last 7 Days Focus",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${totalWeekMinutes}m total",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        sevenDayBars.forEach { bar ->
                            val heightFraction = if (bar.minutes > 0) {
                                (bar.minutes.toFloat() / maxDayMinutes.toFloat()).coerceIn(0.14f, 1f)
                            } else {
                                0.06f
                            }
                            val barColor = when {
                                bar.minutes == 0 -> colors.border
                                bar.isToday -> Color(0xFF10B981)
                                else -> colors.primary
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (bar.minutes > 0) "${bar.minutes}m" else "-",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (bar.isToday && bar.minutes > 0) Color(0xFF10B981) else colors.textMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    contentAlignment = Alignment.BottomCenter,
                                    modifier = Modifier
                                        .height(64.dp)
                                        .width(18.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surface)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(heightFraction)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(barColor)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = bar.dayLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = if (bar.isToday) colors.textPrimary else colors.textMuted
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = colors.border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(14.dp))

                if (activityLogs.isEmpty()) {
                    Text(
                        text = "No activity history yet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pick an activity on the Focus Timer and complete a sprint to see your category breakdown and session log.",
                        fontSize = 12.sp,
                        color = colors.textMuted,
                        lineHeight = 17.sp
                    )
                } else {
                    Text(
                        text = "Category Time Breakdown",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (breakdown.isEmpty()) {
                        Text(
                            text = "Complete a clean focus sprint to record category minutes.",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    } else {
                        val palette = listOf(
                            colors.primary,
                            Color(0xFF10B981),
                            Color(0xFF38BDF8),
                            Color(0xFFF59E0B),
                            Color(0xFFEC4899)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            breakdown.forEachIndexed { index, (category, mins) ->
                                val barColor = palette[index % palette.size]
                                val ratio = (mins.toFloat() / totalMinutesAll.toFloat()).coerceIn(0.05f, 1f)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(barColor)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = category,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${mins}m",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(colors.surfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(barColor)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Recent Activity Log",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        visibleLogs.forEach { log ->
                            val isCompleted = log.status.equals("completed", ignoreCase = true)
                            val badgeColor = if (isCompleted) Color(0xFF10B981) else Color(0xFFEF4444)
                            val reasonText = log.statusReason.trim()
                            val badgeText = when {
                                isCompleted -> "Completed"
                                reasonText.isNotEmpty() -> "Interrupted • $reasonText"
                                else -> "Interrupted"
                            }
                            val platformLabel = if (log.platformSource.contains("web", ignoreCase = true)) "Web" else "Android"
                            val iconVec = resolveActivityIcon(log.activityType)

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(colors.primary.copy(alpha = 0.14f))
                                                .border(1.dp, colors.primary.copy(alpha = 0.28f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = iconVec,
                                                contentDescription = log.activityType,
                                                tint = if (colors.isDark) colors.primaryLight else colors.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = log.activityType,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = colors.primary.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f))
                                                ) {
                                                    Text(
                                                        text = platformLabel,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (colors.isDark) colors.primaryLight else colors.primary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = "${log.durationMinutes} mins • ${formatAuditTimestamp(log.timestampMillis)}",
                                                fontSize = 11.5.sp,
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = badgeColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = badgeText,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
}
