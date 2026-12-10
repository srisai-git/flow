package com.simats.focusflow.data.session

import android.content.Context
import com.simats.focusflow.data.models.StreakData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class FocusStats(
    val consistencyScore: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalSessions: Int = 0,
    val activeFocusDays: Int = 0,
    val firstFocusDate: String? = null,
    val lastFocusDate: String? = null
)

object FocusStatsStore {
    private const val PREFS_NAME = "focus_stats_store_prefs"
    private const val KEY_TOTAL_SESSIONS = "total_sessions"
    private const val KEY_ACTIVE_DAYS = "active_focus_days"
    private const val KEY_CURRENT_STREAK = "current_streak"
    private const val KEY_LONGEST_STREAK = "longest_streak"
    private const val KEY_FIRST_DATE = "first_focus_date"
    private const val KEY_LAST_DATE = "last_focus_date"

    private val _statsFlow = MutableStateFlow(FocusStats())
    val statsFlow: StateFlow<FocusStats> = _statsFlow.asStateFlow()

    private fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayString(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun daysBetween(startStr: String?, endStr: String): Int {
        if (startStr.isNullOrBlank()) return 0
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val s = sdf.parse(startStr) ?: return 0
            val e = sdf.parse(endStr) ?: return 0
            ((e.time - s.time) / (1000L * 60 * 60 * 24)).toInt()
        } catch (_: Exception) {
            0
        }
    }

    private fun computeConsistency(activeDays: Int, firstDate: String?, todayStr: String): Int {
        if (activeDays <= 0 || firstDate.isNullOrBlank()) return 0
        val totalDays = maxOf(1, daysBetween(firstDate, todayStr) + 1)
        return ((activeDays.toFloat() / totalDays.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    @Synchronized
    fun recalculateForToday(context: Context): FocusStats {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        val activeDays = prefs.getInt(KEY_ACTIVE_DAYS, 0)
        var currentStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        val longestStreak = prefs.getInt(KEY_LONGEST_STREAK, 0)
        val firstDate = prefs.getString(KEY_FIRST_DATE, null)
        val lastDate = prefs.getString(KEY_LAST_DATE, null)

        val todayStr = todayString()
        val yesterdayStr = yesterdayString()

        if (totalSessions <= 0 || activeDays <= 0 || firstDate.isNullOrBlank()) {
            val zeroStats = FocusStats()
            _statsFlow.value = zeroStats
            return zeroStats
        }

        if (lastDate != todayStr && lastDate != yesterdayStr) {
            currentStreak = 0
            prefs.edit().putInt(KEY_CURRENT_STREAK, 0).apply()
        }

        val consistency = computeConsistency(activeDays, firstDate, todayStr)
        val stats = FocusStats(
            consistencyScore = consistency,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            totalSessions = totalSessions,
            activeFocusDays = activeDays,
            firstFocusDate = firstDate,
            lastFocusDate = lastDate
        )
        _statsFlow.value = stats
        return stats
    }

    @Synchronized
    fun recordCleanFocusSession(context: Context): FocusStats {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayStr = todayString()
        val yesterdayStr = yesterdayString()

        var totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        var activeDays = prefs.getInt(KEY_ACTIVE_DAYS, 0)
        var currentStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        var longestStreak = prefs.getInt(KEY_LONGEST_STREAK, 0)
        var firstDate = prefs.getString(KEY_FIRST_DATE, null)
        var lastDate = prefs.getString(KEY_LAST_DATE, null)

        if (firstDate.isNullOrBlank()) {
            firstDate = todayStr
        }

        if (lastDate != todayStr) {
            activeDays += 1
            currentStreak = if (lastDate == yesterdayStr) currentStreak + 1 else 1
            longestStreak = maxOf(longestStreak, currentStreak)
            lastDate = todayStr
        }

        totalSessions += 1
        val consistency = computeConsistency(activeDays, firstDate, todayStr)

        prefs.edit()
            .putInt(KEY_TOTAL_SESSIONS, totalSessions)
            .putInt(KEY_ACTIVE_DAYS, activeDays)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .putInt(KEY_LONGEST_STREAK, longestStreak)
            .putString(KEY_FIRST_DATE, firstDate)
            .putString(KEY_LAST_DATE, lastDate)
            .apply()

        val updated = FocusStats(
            consistencyScore = consistency,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            totalSessions = totalSessions,
            activeFocusDays = activeDays,
            firstFocusDate = firstDate,
            lastFocusDate = lastDate
        )
        _statsFlow.value = updated
        return updated
    }

    @Synchronized
    fun reconcileFromServer(context: Context, server: StreakData) {
        val local = recalculateForToday(context)
        if (server.totalSessionsCompleted <= 0 && local.totalSessions > 0) {
            return
        }
        if (server.totalSessionsCompleted > local.totalSessions) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(KEY_TOTAL_SESSIONS, server.totalSessionsCompleted)
                .putInt(KEY_ACTIVE_DAYS, server.activeFocusDays)
                .putInt(KEY_CURRENT_STREAK, server.currentStreak)
                .putInt(KEY_LONGEST_STREAK, maxOf(server.longestStreak, local.longestStreak))
                .putString(KEY_FIRST_DATE, server.firstFocusDate)
                .putString(KEY_LAST_DATE, server.lastActiveDate)
                .apply()
            _statsFlow.value = FocusStats(
                consistencyScore = server.consistencyScore,
                currentStreak = server.currentStreak,
                longestStreak = maxOf(server.longestStreak, local.longestStreak),
                totalSessions = server.totalSessionsCompleted,
                activeFocusDays = server.activeFocusDays,
                firstFocusDate = server.firstFocusDate,
                lastFocusDate = server.lastActiveDate
            )
        }
    }
}
