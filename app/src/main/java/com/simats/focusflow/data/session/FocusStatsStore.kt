package com.simats.focusflow.data.session

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.simats.focusflow.data.models.FocusSessionRecord
import com.simats.focusflow.data.models.StreakData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

data class DailyFocusStat(
    val date: LocalDate,
    val dayLabel: String,
    val completedMinutes: Int,
    val isToday: Boolean
)

data class ActivitySessionLog(
    val sessionUuid: String,
    val activityType: String,
    val durationMinutes: Int,
    val status: String,
    val timestampMillis: Long,
    val platformSource: String = "Android",
    val statusReason: String = ""
)

data class FocusStats(
    val consistencyScore: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalSessions: Int = 0,
    val activeFocusDays: Int = 0,
    val firstFocusDate: String? = null,
    val lastFocusDate: String? = null,
    val last7DaysActivity: List<DailyFocusStat> = emptyList()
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
    private const val KEY_ACTIVITY_LOGS = "activity_logs_json"
    private const val MAX_STORED_LOGS = 100

    private val _statsFlow = MutableStateFlow(FocusStats())
    val statsFlow: StateFlow<FocusStats> = _statsFlow.asStateFlow()

    private val _activityLogsFlow = MutableStateFlow<List<ActivitySessionLog>>(emptyList())
    val activityLogsFlow: StateFlow<List<ActivitySessionLog>> = _activityLogsFlow.asStateFlow()

    fun init(context: Context): FocusStats {
        return recalculateForToday(context.applicationContext)
    }

    @Synchronized
    fun clear(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        _activityLogsFlow.value = emptyList()
        _statsFlow.value = FocusStats(last7DaysActivity = computeLast7DaysActivity(emptyList()))
    }

    @SuppressLint("NewApi")
    fun computeLast7DaysActivity(logs: List<ActivitySessionLog>): List<DailyFocusStat> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val minutesByDate = mutableMapOf<String, Int>()
        logs.forEach { log ->
            if (log.status.equals("completed", ignoreCase = true)) {
                val localDate = Instant.ofEpochMilli(log.timestampMillis).atZone(zone).toLocalDate()
                val key = localDate.toString()
                minutesByDate[key] = (minutesByDate[key] ?: 0) + log.durationMinutes
            }
        }
        return (6 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            DailyFocusStat(
                date = day,
                dayLabel = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                completedMinutes = minutesByDate[day.toString()] ?: 0,
                isToday = offset == 0
            )
        }
    }

    private fun loadActivityLogs(prefs: SharedPreferences): List<ActivitySessionLog> {
        val raw = prefs.getString(KEY_ACTIVITY_LOGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val items = mutableListOf<ActivitySessionLog>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                items.add(
                    ActivitySessionLog(
                        sessionUuid = obj.optString("sessionUuid", ""),
                        activityType = obj.optString("activityType", "Study / Exam Prep").ifBlank { "Study / Exam Prep" },
                        durationMinutes = obj.optInt("durationMinutes", 0).coerceAtLeast(1),
                        status = obj.optString("status", "completed").ifBlank { "completed" },
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                        platformSource = obj.optString("platformSource", "Android").ifBlank { "Android" },
                        statusReason = obj.optString("statusReason", "")
                    )
                )
            }
            items.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveActivityLogs(prefs: SharedPreferences, logs: List<ActivitySessionLog>) {
        val trimmed = logs.sortedByDescending { it.timestampMillis }.take(MAX_STORED_LOGS)
        val arr = JSONArray()
        trimmed.forEach { item ->
            val obj = JSONObject().apply {
                put("sessionUuid", item.sessionUuid)
                put("activityType", item.activityType)
                put("durationMinutes", item.durationMinutes)
                put("status", item.status)
                put("timestampMillis", item.timestampMillis)
                put("platformSource", item.platformSource)
                put("statusReason", item.statusReason)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_ACTIVITY_LOGS, arr.toString()).apply()
        _activityLogsFlow.value = trimmed
        _statsFlow.value = _statsFlow.value.copy(
            last7DaysActivity = computeLast7DaysActivity(trimmed)
        )
    }

    @Synchronized
    fun recordActivitySession(
        context: Context,
        activityType: String,
        durationMinutes: Int,
        status: String,
        timestampMillis: Long = System.currentTimeMillis(),
        sessionUuid: String = UUID.randomUUID().toString(),
        platformSource: String = "Android",
        statusReason: String = ""
    ): List<ActivitySessionLog> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = loadActivityLogs(prefs).toMutableList()
        val cleanActivity = activityType.trim().ifBlank { "Study / Exam Prep" }
        val cleanStatus = if (status.equals("completed", ignoreCase = true)) "completed" else "incomplete"
        val cleanPlatform = if (platformSource.contains("web", ignoreCase = true)) "Web" else "Android"
        val cleanReason = if (cleanStatus == "completed") "" else statusReason.trim()
        val entry = ActivitySessionLog(
            sessionUuid = sessionUuid,
            activityType = cleanActivity,
            durationMinutes = durationMinutes.coerceAtLeast(1),
            status = cleanStatus,
            timestampMillis = timestampMillis,
            platformSource = cleanPlatform,
            statusReason = cleanReason
        )
        existing.removeAll { it.sessionUuid.isNotBlank() && it.sessionUuid == sessionUuid }
        existing.add(0, entry)
        saveActivityLogs(prefs, existing)
        return _activityLogsFlow.value
    }

    @Synchronized
    fun syncActivityLogsFromServer(context: Context, remoteSessions: List<FocusSessionRecord>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val local = loadActivityLogs(prefs)
        val byUuid = linkedMapOf<String, ActivitySessionLog>()
        local.forEach { item ->
            val key = item.sessionUuid.ifBlank { "${item.timestampMillis}_${item.activityType}" }
            byUuid[key] = item
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        remoteSessions.forEach { rec ->
            if (rec.sessionType.contains("break", ignoreCase = true)) return@forEach
            val key = rec.sessionUuid.ifBlank { "srv_${rec.id}" }
            if (!byUuid.containsKey(key)) {
                val parsedMs = try {
                    val dateStr = rec.completedAt.ifBlank { rec.startedAt }
                    sdf.parse(dateStr)?.time ?: System.currentTimeMillis()
                } catch (_: Exception) {
                    System.currentTimeMillis()
                }
                val label = rec.activityType.ifBlank {
                    rec.taskCategory.ifBlank {
                        rec.tag.ifBlank { "Study / Exam Prep" }
                    }
                }
                val normalizedStatus = if (rec.status.equals("completed", ignoreCase = true)) "completed" else "incomplete"
                val cleanPlatform = if (rec.platformSource.contains("web", ignoreCase = true)) "Web" else "Android"
                val cleanReason = if (normalizedStatus == "completed") "" else (rec.statusReason ?: "")
                byUuid[key] = ActivitySessionLog(
                    sessionUuid = key,
                    activityType = label,
                    durationMinutes = rec.durationMinutes.coerceAtLeast(1),
                    status = normalizedStatus,
                    timestampMillis = parsedMs,
                    platformSource = cleanPlatform,
                    statusReason = cleanReason
                )
            }
        }
        saveActivityLogs(prefs, byUuid.values.toList())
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
        val currentLogs = loadActivityLogs(prefs)
        _activityLogsFlow.value = currentLogs
        val last7Days = computeLast7DaysActivity(currentLogs)

        if (totalSessions <= 0 || activeDays <= 0 || firstDate.isNullOrBlank()) {
            val zeroStats = FocusStats(last7DaysActivity = last7Days)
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
            lastFocusDate = lastDate,
            last7DaysActivity = last7Days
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
        val currentLogs = loadActivityLogs(prefs)
        _activityLogsFlow.value = currentLogs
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
            lastFocusDate = lastDate,
            last7DaysActivity = computeLast7DaysActivity(currentLogs)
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
                lastFocusDate = cleanLastDate,
                last7DaysActivity = _activityLogsFlow.value.let { computeLast7DaysActivity(it) }
            )
        }
    }
}
