package com.simats.focusflow.data.session

import android.annotation.SuppressLint
import android.content.Context
import com.simats.focusflow.data.models.StreakData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.temporal.ChronoUnit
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
    private const val KEY_CONSISTENCY_SCORE = "consistency_score"

    private val _statsFlow = MutableStateFlow(FocusStats())
    val statsFlow: StateFlow<FocusStats> = _statsFlow.asStateFlow()

    fun init(context: Context): FocusStats {
        return recalculateForToday(context.applicationContext)
    }

    @Synchronized
    fun clear(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        _statsFlow.value = FocusStats()
    }

    @SuppressLint("NewApi")
    private fun todayDate(): LocalDate = LocalDate.now()

    @SuppressLint("NewApi")
    private fun todayString(): String = todayDate().toString()

    @SuppressLint("NewApi")
    private fun yesterdayString(): String = todayDate().minusDays(1).toString()

    @SuppressLint("NewApi")
    private fun daysBetween(startStr: String?, today: LocalDate): Long {
        if (startStr.isNullOrBlank()) return 0L
        return try {
            ChronoUnit.DAYS.between(LocalDate.parse(startStr), today)
        } catch (_: Exception) {
            0L
        }
    }

    @SuppressLint("NewApi")
    private fun computeConsistency(activeDays: Int, firstDate: String?, today: LocalDate): Int {
        if (activeDays <= 0 || firstDate.isNullOrBlank()) return 0
        val totalDays = maxOf(1L, daysBetween(firstDate, today) + 1L)
        return minOf(100, ((activeDays.toFloat() / totalDays.toFloat()) * 100f).roundToInt()).coerceIn(0, 100)
    }

    @SuppressLint("NewApi")
    @Synchronized
    fun recalculateForToday(context: Context): FocusStats {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        val activeDays = prefs.getInt(KEY_ACTIVE_DAYS, 0)
        var currentStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        val longestStreak = prefs.getInt(KEY_LONGEST_STREAK, 0)
        var firstDate = prefs.getString(KEY_FIRST_DATE, null)
        val lastDate = prefs.getString(KEY_LAST_DATE, null)

        val today = todayDate()
        val todayStr = today.toString()

        if (totalSessions <= 0 || activeDays <= 0 || firstDate.isNullOrBlank()) {
            val zeroStats = FocusStats()
            _statsFlow.value = zeroStats
            return zeroStats
        }

        if (activeDays == 1 && lastDate == todayStr && firstDate != todayStr) {
            firstDate = todayStr
            prefs.edit().putString(KEY_FIRST_DATE, todayStr).apply()
        }

        if (lastDate.isNullOrBlank() || daysBetween(lastDate, today) > 1L) {
            currentStreak = 0
            prefs.edit().putInt(KEY_CURRENT_STREAK, 0).apply()
        }

        val consistency = computeConsistency(activeDays, firstDate, today)
        prefs.edit()
            .putInt(KEY_CONSISTENCY_SCORE, consistency)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .apply()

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

    @SuppressLint("NewApi")
    @Synchronized
    fun recordCleanFocusSession(context: Context): FocusStats {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = todayDate()
        val todayStr = today.toString()
        val yesterdayStr = yesterdayString()

        var totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        var activeDays = prefs.getInt(KEY_ACTIVE_DAYS, 0)
        var currentStreak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        var longestStreak = prefs.getInt(KEY_LONGEST_STREAK, 0)
        var firstDate = prefs.getString(KEY_FIRST_DATE, null)
        var lastDate = prefs.getString(KEY_LAST_DATE, null)

        if (firstDate.isNullOrBlank() || activeDays == 0) {
            firstDate = todayStr
        }

        if (lastDate != todayStr) {
            activeDays += 1
            currentStreak = if (lastDate == yesterdayStr) currentStreak + 1 else 1
            longestStreak = maxOf(longestStreak, currentStreak)
            lastDate = todayStr
        }

        if (activeDays == 1 && lastDate == todayStr) {
            firstDate = todayStr
        }

        totalSessions += 1
        val consistency = computeConsistency(activeDays, firstDate, today)
        android.util.Log.d("FLOW_SCORE", "Saved to SharedPreferences: consistency_score=$consistency, totalSessions=$totalSessions, currentStreak=$currentStreak")

        prefs.edit()
            .putInt(KEY_TOTAL_SESSIONS, totalSessions)
            .putInt(KEY_ACTIVE_DAYS, activeDays)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .putInt(KEY_LONGEST_STREAK, longestStreak)
            .putInt(KEY_CONSISTENCY_SCORE, consistency)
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

    @SuppressLint("NewApi")
    @Synchronized
    fun reconcileFromServer(context: Context, server: StreakData) {
        val local = recalculateForToday(context)
        val hasServerProgress = server.totalSessionsCompleted > 0 ||
            server.activeFocusDays > 0 ||
            server.currentStreak > 0 ||
            server.longestStreak > 0 ||
            server.consistencyScore > 0
        if (!hasServerProgress) {
            return
        }

        val today = todayDate()
        val todayStr = today.toString()
        val mergedSessions = maxOf(local.totalSessions, server.totalSessionsCompleted)
        val mergedActiveDays = maxOf(local.activeFocusDays, server.activeFocusDays)
        val mergedCurrentStreak = maxOf(local.currentStreak, server.currentStreak)
        val mergedLongestStreak = maxOf(local.longestStreak, server.longestStreak, mergedCurrentStreak)
        val cleanFirstDate = when {
            !local.firstFocusDate.isNullOrBlank() && !server.firstFocusDate.isNullOrBlank() ->
                minOf(local.firstFocusDate, server.firstFocusDate)
            !local.firstFocusDate.isNullOrBlank() -> local.firstFocusDate
            !server.firstFocusDate.isNullOrBlank() -> server.firstFocusDate
            else -> if (mergedActiveDays <= 1 && server.lastActiveDate == todayStr) todayStr else todayStr
        }
        val cleanLastDate = when {
            !local.lastFocusDate.isNullOrBlank() && !server.lastActiveDate.isNullOrBlank() ->
                maxOf(local.lastFocusDate, server.lastActiveDate)
            !local.lastFocusDate.isNullOrBlank() -> local.lastFocusDate
            else -> server.lastActiveDate ?: todayStr
        }
        val effectiveCurrentStreak = if (daysBetween(cleanLastDate, today) > 1L) 0 else mergedCurrentStreak
        val recomputedScore = computeConsistency(mergedActiveDays, cleanFirstDate, today)
        val mergedScore = if (recomputedScore > 0) recomputedScore else maxOf(local.consistencyScore, server.consistencyScore)

        val changed = mergedSessions != local.totalSessions ||
            mergedActiveDays != local.activeFocusDays ||
            effectiveCurrentStreak != local.currentStreak ||
            mergedLongestStreak != local.longestStreak ||
            mergedScore != local.consistencyScore ||
            cleanFirstDate != local.firstFocusDate ||
            cleanLastDate != local.lastFocusDate

        if (changed) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(KEY_TOTAL_SESSIONS, mergedSessions)
                .putInt(KEY_ACTIVE_DAYS, mergedActiveDays)
                .putInt(KEY_CURRENT_STREAK, effectiveCurrentStreak)
                .putInt(KEY_LONGEST_STREAK, mergedLongestStreak)
                .putInt(KEY_CONSISTENCY_SCORE, mergedScore)
                .putString(KEY_FIRST_DATE, cleanFirstDate)
                .putString(KEY_LAST_DATE, cleanLastDate)
                .apply()
            _statsFlow.value = FocusStats(
                consistencyScore = mergedScore,
                currentStreak = effectiveCurrentStreak,
                longestStreak = mergedLongestStreak,
                totalSessions = mergedSessions,
                activeFocusDays = mergedActiveDays,
                firstFocusDate = cleanFirstDate,
                lastFocusDate = cleanLastDate
            )
        }
    }
}
