package com.simats.focusflow.data.session

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.simats.focusflow.data.models.DailyForestTree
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
    val statusReason: String = "",
    val treeStatus: String = if (status.equals("completed", ignoreCase = true)) "grown" else "withered",
    val treeType: String = "oak",
    val clientDate: String = ""
)

data class TreePartCounts(
    val stemsCount: Int = 0,
    val branchesCount: Int = 0,
    val leavesCount: Int = 0,
    val fruitsCount: Int = 0,
    val witheredCount: Int = 0
)

data class FocusStats(
    val consistencyScore: Int = 0,
    val treesGrown: Int = 0,
    val treesWithered: Int = 0,
    val totalCompletedMinutes: Int = 0,
    val totalStemLevel: Int = 0,
    val totalLeafCount: Int = 0,
    val totalWitheredLeaves: Int = 0,
    val stemsCount: Int = 0,
    val branchesCount: Int = 0,
    val leavesCount: Int = 0,
    val fruitsCount: Int = 0,
    val todayFocusMinutes: Int = 0,
    val todayTreeStage: Int = 0,
    val todayTreeStageLabel: String = "Ready to Sprout",
    val todayStemsCount: Int = 0,
    val todayBranchesCount: Int = 0,
    val todayLeavesCount: Int = 0,
    val todayFruitsCount: Int = 0,
    val todayWitheredCount: Int = 0,
    val pastForestTrees: List<DailyForestTree> = emptyList(),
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
    private const val KEY_TREES_GROWN = "trees_grown"
    private const val KEY_TREES_WITHERED = "trees_withered"
    private const val KEY_COMPLETED_MINUTES = "total_completed_minutes"
    private const val KEY_STEMS_COUNT = "stems_count"
    private const val KEY_BRANCHES_COUNT = "branches_count"
    private const val KEY_LEAVES_COUNT = "leaves_count"
    private const val KEY_FRUITS_COUNT = "fruits_count"
    private const val KEY_WITHERED_LEAVES = "total_withered_leaves"
    private const val KEY_PAST_FOREST = "past_forest_json"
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

    fun bundledRewardLabel(durationMinutes: Int): String = when {
        durationMinutes <= 5 -> "${durationMinutes}m • +1 Leaf"
        durationMinutes <= 25 -> "${durationMinutes}m • +1 Stem"
        durationMinutes <= 45 -> "${durationMinutes}m • +Branch & Stem"
        durationMinutes <= 60 -> "${durationMinutes}m • +Fruit & Base Tree"
        else -> "${durationMinutes}m • +Stem, Branch, Leaf & Fruit"
    }

    fun previewBundledPartsWithSession(
        base: TreePartCounts,
        durationMinutes: Int,
        isWithered: Boolean = false
    ): TreePartCounts {
        if (isWithered) {
            return base.copy(witheredCount = base.witheredCount + 1)
        }
        return applySessionToParts(base, durationMinutes, isClean = true)
    }

    fun applySessionToParts(
        current: TreePartCounts,
        durationMinutes: Int,
        isClean: Boolean
    ): TreePartCounts {
        if (!isClean) {
            return current.copy(witheredCount = current.witheredCount + 1)
        }
        val d = durationMinutes.coerceAtLeast(1)
        var stems = current.stemsCount
        var branches = current.branchesCount
        var leaves = current.leavesCount
        var fruits = current.fruitsCount

        when {
            d <= 5 -> {
                leaves += 1
            }
            d <= 25 -> {
                stems += 1
            }
            d <= 45 -> {
                branches += 1
                if (stems == 0) stems = 1
            }
            d <= 60 -> {
                fruits += 1
                if (stems == 0) stems = 1
                if (branches == 0) branches = 1
                if (leaves == 0) leaves = 1
            }
            else -> {
                stems += 1
                branches += 1
                leaves += 1
                fruits += 1
            }
        }
        return TreePartCounts(stems, branches, leaves, fruits, current.witheredCount)
    }

    fun stageForDailyMinutes(
        minutes: Int,
        cleanSessions: Int = if (minutes > 0) 1 else 0,
        witheredSessions: Int = 0
    ): Pair<Int, String> {
        return when {
            cleanSessions <= 0 && witheredSessions > 0 -> -1 to "Withered"
            minutes >= 60 -> 5 to "Full Tree with Fruits"
            minutes >= 45 -> 4 to "Branches Growing"
            minutes >= 25 -> 3 to "Leaves Growing"
            minutes >= 10 -> 2 to "Stem Growing"
            minutes >= 1 -> 1 to "Leaf Sprout"
            else -> 0 to "Ready to Sprout"
        }
    }

    @SuppressLint("NewApi")
    private fun resolveLogDate(log: ActivitySessionLog): String {
        val raw = log.clientDate.trim()
        if (raw.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return raw
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(log.timestampMillis).atZone(zone).toLocalDate().toString()
    }

    @SuppressLint("NewApi")
    fun computeLast7DaysActivity(logs: List<ActivitySessionLog>): List<DailyFocusStat> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val minutesByDate = mutableMapOf<String, Int>()
        logs.forEach { log ->
            if (log.status.equals("completed", ignoreCase = true)) {
                val key = resolveLogDate(log)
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

    fun treeTypeForDuration(durationMinutes: Int): String = when {
        durationMinutes < 15 -> "bush"
        durationMinutes < 30 -> "pine"
        durationMinutes < 45 -> "oak"
        durationMinutes < 60 -> "sakura"
        else -> "ancient"
    }

    fun treeVariantTitle(treeType: String): String = when (treeType.lowercase(Locale.US)) {
        "bush" -> "Bonsai Sprout"
        "pine" -> "Emerald Pine"
        "oak" -> "Leafy Oak"
        "sakura" -> "Violet Blossom"
        "ancient" -> "Golden Cedar"
        else -> "Leafy Oak"
    }

    fun resolveTreeType(rawType: String?, durationMinutes: Int): String {
        val clean = rawType?.trim()?.lowercase(Locale.US).orEmpty()
        return if (clean.isBlank() || (clean == "oak" && durationMinutes !in 30..44)) {
            treeTypeForDuration(durationMinutes)
        } else {
            clean
        }
    }

    private fun loadActivityLogs(prefs: SharedPreferences): List<ActivitySessionLog> {
        val raw = prefs.getString(KEY_ACTIVITY_LOGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val items = mutableListOf<ActivitySessionLog>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val durMins = obj.optInt("durationMinutes", 0).coerceAtLeast(1)
                val rawStat = obj.optString("status", "completed").ifBlank { "completed" }
                items.add(
                    ActivitySessionLog(
                        sessionUuid = obj.optString("sessionUuid", ""),
                        activityType = obj.optString("activityType", "Study / Exam Prep").ifBlank { "Study / Exam Prep" },
                        durationMinutes = durMins,
                        status = rawStat,
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                        platformSource = obj.optString("platformSource", "Android").ifBlank { "Android" },
                        statusReason = obj.optString("statusReason", ""),
                        treeStatus = obj.optString("treeStatus", "").ifBlank {
                            if (rawStat.equals("completed", ignoreCase = true)) "grown" else "withered"
                        },
                        treeType = resolveTreeType(obj.optString("treeType", ""), durMins),
                        clientDate = obj.optString("clientDate", "")
                    )
                )
            }
            items.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadCachedPastForest(prefs: SharedPreferences): List<DailyForestTree> {
        val raw = prefs.getString(KEY_PAST_FOREST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<DailyForestTree>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = obj.optString("date", "")
                if (date.isBlank()) continue
                list.add(
                    DailyForestTree(
                        date = date,
                        totalMinutes = obj.optInt("totalMinutes", 0),
                        stage = obj.optInt("stage", 0),
                        stageLabel = obj.optString("stageLabel", "Ready to Sprout"),
                        status = obj.optString("status", "grown"),
                        cleanSessions = obj.optInt("cleanSessions", 0),
                        witheredSessions = obj.optInt("witheredSessions", 0),
                        stemsCount = obj.optInt("stemsCount", 0),
                        branchesCount = obj.optInt("branchesCount", 0),
                        leavesCount = obj.optInt("leavesCount", 0),
                        fruitsCount = obj.optInt("fruitsCount", 0)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePastForest(prefs: SharedPreferences, trees: List<DailyForestTree>) {
        val arr = JSONArray()
        trees.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("date", t.date)
                    put("totalMinutes", t.totalMinutes)
                    put("stage", t.stage)
                    put("stageLabel", t.stageLabel)
                    put("status", t.status)
                    put("cleanSessions", t.cleanSessions)
                    put("witheredSessions", t.witheredSessions)
                    put("stemsCount", t.stemsCount)
                    put("branchesCount", t.branchesCount)
                    put("leavesCount", t.leavesCount)
                    put("fruitsCount", t.fruitsCount)
                }
            )
        }
        prefs.edit().putString(KEY_PAST_FOREST, arr.toString()).apply()
    }

    private fun computeCumulativePartsFromLogs(logs: List<ActivitySessionLog>): TreePartCounts {
        var acc = TreePartCounts()
        logs.sortedBy { it.timestampMillis }.forEach { log ->
            val isClean = log.status.equals("completed", ignoreCase = true)
            acc = applySessionToParts(acc, log.durationMinutes, isClean)
        }
        return acc
    }

    @SuppressLint("NewApi")
    private fun computeDailyForestState(
        logs: List<ActivitySessionLog>,
        cachedOrServerForest: List<DailyForestTree>,
        todayStr: String
    ): Pair<DailyForestTree, List<DailyForestTree>> {
        val mergedByDate = linkedMapOf<String, DailyForestTree>()

        cachedOrServerForest.forEach { srv ->
            if (srv.date.isNotBlank() && srv.date <= todayStr) {
                mergedByDate[srv.date] = srv
            }
        }

        val logsByDate = linkedMapOf<String, Pair<Int, TreePartCounts>>()
        val cleanCountsByDate = linkedMapOf<String, Int>()
        logs.sortedBy { it.timestampMillis }.forEach { log ->
            val d = resolveLogDate(log)
            if (d <= todayStr) {
                val isClean = log.status.equals("completed", ignoreCase = true)
                val (curMins, curParts) = logsByDate[d] ?: (0 to TreePartCounts())
                val nextMins = curMins + if (isClean) log.durationMinutes else 0
                val nextParts = applySessionToParts(curParts, log.durationMinutes, isClean)
                logsByDate[d] = nextMins to nextParts
                cleanCountsByDate[d] = (cleanCountsByDate[d] ?: 0) + if (isClean) 1 else 0
            }
        }

        logsByDate.forEach { (d, pair) ->
            val (locMins, locParts) = pair
            val locClean = cleanCountsByDate[d] ?: 0
            val prev = mergedByDate[d]
            val bestMins = maxOf(prev?.totalMinutes ?: 0, locMins)
            val bestClean = maxOf(prev?.cleanSessions ?: 0, locClean)
            val bestWithered = maxOf(prev?.witheredSessions ?: 0, locParts.witheredCount)
            val bestStems = maxOf(prev?.stemsCount ?: 0, locParts.stemsCount)
            val bestBranches = maxOf(prev?.branchesCount ?: 0, locParts.branchesCount)
            val bestLeaves = maxOf(prev?.leavesCount ?: 0, locParts.leavesCount)
            val bestFruits = maxOf(prev?.fruitsCount ?: 0, locParts.fruitsCount)
            val (stg, label) = stageForDailyMinutes(bestMins, bestClean, bestWithered)
            val statusStr = when {
                stg < 0 -> "withered"
                stg > 0 -> "grown"
                else -> "empty"
            }
            mergedByDate[d] = DailyForestTree(
                date = d,
                totalMinutes = bestMins,
                stage = stg,
                stageLabel = label,
                status = statusStr,
                cleanSessions = bestClean,
                witheredSessions = bestWithered,
                stemsCount = bestStems,
                branchesCount = bestBranches,
                leavesCount = bestLeaves,
                fruitsCount = bestFruits
            )
        }

        val todayTree = mergedByDate[todayStr] ?: DailyForestTree(
            date = todayStr,
            totalMinutes = 0,
            stage = 0,
            stageLabel = "Ready to Sprout",
            status = "empty"
        )

        val pastTrees = mergedByDate.entries
            .filter { it.key < todayStr && (it.value.totalMinutes > 0 || it.value.cleanSessions > 0 || it.value.witheredSessions > 0) }
            .sortedBy { it.key }
            .map { it.value }

        return todayTree to pastTrees
    }

    @SuppressLint("NewApi")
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
                put("treeStatus", item.treeStatus)
                put("treeType", item.treeType)
                put("clientDate", resolveLogDate(item))
            }
            arr.put(obj)
        }
        val grownCount = trimmed.count { it.treeStatus == "grown" || it.status.equals("completed", ignoreCase = true) }
        val witheredCount = trimmed.count { it.treeStatus == "withered" || !it.status.equals("completed", ignoreCase = true) }
        val completedMins = trimmed.filter { it.status.equals("completed", ignoreCase = true) }.sumOf { it.durationMinutes }
        val cumParts = computeCumulativePartsFromLogs(trimmed)

        val nextCompletedMins = maxOf(prefs.getInt(KEY_COMPLETED_MINUTES, 0), completedMins)
        val nextStems = maxOf(prefs.getInt(KEY_STEMS_COUNT, 0), cumParts.stemsCount)
        val nextBranches = maxOf(prefs.getInt(KEY_BRANCHES_COUNT, 0), cumParts.branchesCount)
        val nextLeaves = maxOf(prefs.getInt(KEY_LEAVES_COUNT, 0), cumParts.leavesCount)
        val nextFruits = maxOf(prefs.getInt(KEY_FRUITS_COUNT, 0), cumParts.fruitsCount)
        val nextWitheredLeaves = maxOf(prefs.getInt(KEY_WITHERED_LEAVES, 0), witheredCount)

        val cachedPast = loadCachedPastForest(prefs)
        val (todayTree, pastTrees) = computeDailyForestState(trimmed, cachedPast, todayString())
        savePastForest(prefs, pastTrees)

        prefs.edit()
            .putString(KEY_ACTIVITY_LOGS, arr.toString())
            .putInt(KEY_TREES_GROWN, maxOf(prefs.getInt(KEY_TREES_GROWN, 0), grownCount))
            .putInt(KEY_TREES_WITHERED, maxOf(prefs.getInt(KEY_TREES_WITHERED, 0), witheredCount))
            .putInt(KEY_COMPLETED_MINUTES, nextCompletedMins)
            .putInt(KEY_STEMS_COUNT, nextStems)
            .putInt(KEY_BRANCHES_COUNT, nextBranches)
            .putInt(KEY_LEAVES_COUNT, nextLeaves)
            .putInt(KEY_FRUITS_COUNT, nextFruits)
            .putInt(KEY_WITHERED_LEAVES, nextWitheredLeaves)
            .apply()
        _activityLogsFlow.value = trimmed
        _statsFlow.value = _statsFlow.value.copy(
            treesGrown = maxOf(_statsFlow.value.treesGrown, grownCount),
            treesWithered = maxOf(_statsFlow.value.treesWithered, witheredCount),
            totalCompletedMinutes = nextCompletedMins,
            totalStemLevel = nextStems,
            totalLeafCount = nextLeaves,
            totalWitheredLeaves = nextWitheredLeaves,
            stemsCount = nextStems,
            branchesCount = nextBranches,
            leavesCount = nextLeaves,
            fruitsCount = nextFruits,
            todayFocusMinutes = todayTree.totalMinutes,
            todayTreeStage = todayTree.stage,
            todayTreeStageLabel = todayTree.stageLabel,
            todayStemsCount = todayTree.stemsCount,
            todayBranchesCount = todayTree.branchesCount,
            todayLeavesCount = todayTree.leavesCount,
            todayFruitsCount = todayTree.fruitsCount,
            todayWitheredCount = todayTree.witheredSessions,
            pastForestTrees = pastTrees,
            last7DaysActivity = computeLast7DaysActivity(trimmed)
        )
    }

    @SuppressLint("NewApi")
    @Synchronized
    fun recordActivitySession(
        context: Context,
        activityType: String,
        durationMinutes: Int,
        status: String,
        timestampMillis: Long = System.currentTimeMillis(),
        sessionUuid: String = UUID.randomUUID().toString(),
        platformSource: String = "Android",
        statusReason: String = "",
        treeType: String? = null,
        clientDate: String = todayString()
    ): List<ActivitySessionLog> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = loadActivityLogs(prefs).toMutableList()
        val safeMinutes = durationMinutes.coerceAtLeast(1)
        val cleanActivity = activityType.trim().ifBlank { "Study / Exam Prep" }
        val cleanStatus = if (status.equals("completed", ignoreCase = true)) "completed" else "incomplete"
        val cleanPlatform = if (platformSource.contains("web", ignoreCase = true)) "Web" else "Android"
        val cleanReason = if (cleanStatus == "completed") "" else statusReason.trim()
        val normalizedTreeStatus = if (cleanStatus == "completed") "grown" else "withered"
        val resolvedType = resolveTreeType(treeType, safeMinutes)
        val resolvedDate = clientDate.trim().ifBlank { todayString() }
        val entry = ActivitySessionLog(
            sessionUuid = sessionUuid,
            activityType = cleanActivity,
            durationMinutes = safeMinutes,
            status = cleanStatus,
            timestampMillis = timestampMillis,
            platformSource = cleanPlatform,
            statusReason = cleanReason,
            treeStatus = normalizedTreeStatus,
            treeType = resolvedType,
            clientDate = resolvedDate
        )
        existing.removeAll { it.sessionUuid.isNotBlank() && it.sessionUuid == sessionUuid }
        existing.add(0, entry)
        saveActivityLogs(prefs, existing)
        return _activityLogsFlow.value
    }

    @SuppressLint("NewApi")
    @Synchronized
    fun syncActivityLogsFromServer(context: Context, remoteSessions: List<FocusSessionRecord>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val byUuid = linkedMapOf<String, ActivitySessionLog>()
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
                val safeMins = rec.durationMinutes.coerceAtLeast(1)
                val treeStat = rec.treeStatus.ifBlank { if (normalizedStatus == "completed") "grown" else "withered" }
                val recDate = rec.clientDate.ifBlank {
                    val compStr = rec.completedAt.ifBlank { rec.startedAt }
                    if (compStr.length >= 10) compStr.substring(0, 10) else ""
                }
                byUuid[key] = ActivitySessionLog(
                    sessionUuid = key,
                    activityType = label,
                    durationMinutes = safeMins,
                    status = normalizedStatus,
                    timestampMillis = parsedMs,
                    platformSource = cleanPlatform,
                    statusReason = cleanReason,
                    treeStatus = treeStat,
                    treeType = resolveTreeType(rec.treeType, safeMins),
                    clientDate = recDate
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

        val cachedPast = loadCachedPastForest(prefs)
        val (todayTree, pastTrees) = computeDailyForestState(currentLogs, cachedPast, todayStr)
        savePastForest(prefs, pastTrees)

        val cumParts = computeCumulativePartsFromLogs(currentLogs)
        val grownFromLogs = currentLogs
            .filter { it.treeStatus == "grown" || it.status.equals("completed", ignoreCase = true) }
            .map { it.clientDate }
            .filter { it.isNotBlank() }
            .distinct()
            .size
        val witheredFromLogs = currentLogs.count { it.treeStatus == "withered" || !it.status.equals("completed", ignoreCase = true) }
        val completedMinsFromLogs = currentLogs.filter { it.status.equals("completed", ignoreCase = true) }.sumOf { it.durationMinutes }

        val treesGrown = maxOf(activeDays, grownFromLogs)
        val treesWithered = maxOf(prefs.getInt(KEY_TREES_WITHERED, 0), witheredFromLogs)
        val totalCompletedMins = maxOf(prefs.getInt(KEY_COMPLETED_MINUTES, 0), completedMinsFromLogs)
        val stems = maxOf(prefs.getInt(KEY_STEMS_COUNT, 0), cumParts.stemsCount)
        val branches = maxOf(prefs.getInt(KEY_BRANCHES_COUNT, 0), cumParts.branchesCount)
        val leaves = maxOf(prefs.getInt(KEY_LEAVES_COUNT, 0), cumParts.leavesCount)
        val fruits = maxOf(prefs.getInt(KEY_FRUITS_COUNT, 0), cumParts.fruitsCount)
        val totalWitheredLeaves = maxOf(prefs.getInt(KEY_WITHERED_LEAVES, 0), treesWithered)

        if (totalSessions <= 0 || activeDays <= 0 || firstDate.isNullOrBlank()) {
            val zeroStats = FocusStats(
                treesGrown = treesGrown,
                treesWithered = treesWithered,
                totalCompletedMinutes = totalCompletedMins,
                totalStemLevel = stems,
                totalLeafCount = leaves,
                totalWitheredLeaves = totalWitheredLeaves,
                stemsCount = stems,
                branchesCount = branches,
                leavesCount = leaves,
                fruitsCount = fruits,
                todayFocusMinutes = todayTree.totalMinutes,
                todayTreeStage = todayTree.stage,
                todayTreeStageLabel = todayTree.stageLabel,
                todayStemsCount = todayTree.stemsCount,
                todayBranchesCount = todayTree.branchesCount,
                todayLeavesCount = todayTree.leavesCount,
                todayFruitsCount = todayTree.fruitsCount,
                todayWitheredCount = todayTree.witheredSessions,
                pastForestTrees = pastTrees,
                last7DaysActivity = last7Days
            )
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
            treesGrown = treesGrown,
            treesWithered = treesWithered,
            totalCompletedMinutes = totalCompletedMins,
            totalStemLevel = stems,
            totalLeafCount = leaves,
            totalWitheredLeaves = totalWitheredLeaves,
            stemsCount = stems,
            branchesCount = branches,
            leavesCount = leaves,
            fruitsCount = fruits,
            todayFocusMinutes = todayTree.totalMinutes,
            todayTreeStage = todayTree.stage,
            todayTreeStageLabel = todayTree.stageLabel,
            todayStemsCount = todayTree.stemsCount,
            todayBranchesCount = todayTree.branchesCount,
            todayLeavesCount = todayTree.leavesCount,
            todayFruitsCount = todayTree.fruitsCount,
            todayWitheredCount = todayTree.witheredSessions,
            pastForestTrees = pastTrees,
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

        val updatedTreesGrown = activeDays
        val updatedTreesWithered = prefs.getInt(KEY_TREES_WITHERED, 0)
        val completedMins = prefs.getInt(KEY_COMPLETED_MINUTES, 0)
        val stems = prefs.getInt(KEY_STEMS_COUNT, 0)
        val branches = prefs.getInt(KEY_BRANCHES_COUNT, 0)
        val leaves = prefs.getInt(KEY_LEAVES_COUNT, 0)
        val fruits = prefs.getInt(KEY_FRUITS_COUNT, 0)
        val witheredLeaves = prefs.getInt(KEY_WITHERED_LEAVES, updatedTreesWithered)

        val cachedPast = loadCachedPastForest(prefs)
        val (todayTree, pastTrees) = computeDailyForestState(currentLogs, cachedPast, todayStr)

        prefs.edit()
            .putInt(KEY_TOTAL_SESSIONS, totalSessions)
            .putInt(KEY_ACTIVE_DAYS, activeDays)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .putInt(KEY_LONGEST_STREAK, longestStreak)
            .putInt(KEY_CONSISTENCY_SCORE, consistency)
            .putInt(KEY_TREES_GROWN, updatedTreesGrown)
            .putString(KEY_FIRST_DATE, firstDate)
            .putString(KEY_LAST_DATE, lastDate)
            .apply()

        val updated = FocusStats(
            consistencyScore = consistency,
            treesGrown = updatedTreesGrown,
            treesWithered = updatedTreesWithered,
            totalCompletedMinutes = completedMins,
            totalStemLevel = stems,
            totalLeafCount = leaves,
            totalWitheredLeaves = witheredLeaves,
            stemsCount = stems,
            branchesCount = branches,
            leavesCount = leaves,
            fruitsCount = fruits,
            todayFocusMinutes = todayTree.totalMinutes,
            todayTreeStage = todayTree.stage,
            todayTreeStageLabel = todayTree.stageLabel,
            todayStemsCount = todayTree.stemsCount,
            todayBranchesCount = todayTree.branchesCount,
            todayLeavesCount = todayTree.leavesCount,
            todayFruitsCount = todayTree.fruitsCount,
            todayWitheredCount = todayTree.witheredSessions,
            pastForestTrees = pastTrees,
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
        val today = todayDate()
        val todayStr = today.toString()
        val mergedSessions = server.totalSessionsCompleted
        val mergedActiveDays = server.activeFocusDays
        val effectiveCurrentStreak = server.currentStreak
        val mergedLongestStreak = maxOf(server.longestStreak, effectiveCurrentStreak)
        val cleanFirstDate = server.firstFocusDate?.takeIf { it.isNotBlank() } ?: todayStr
        val cleanLastDate = server.lastActiveDate?.takeIf { it.isNotBlank() } ?: todayStr
        val mergedScore = server.consistencyScore

        val mergedTreesGrown = server.treesGrown
        val mergedTreesWithered = server.treesWithered
        val mergedCompletedMinutes = server.totalCompletedMinutes
        val mergedStems = maxOf(server.stemsCount, server.stemSegments)
        val mergedBranches = server.branchesCount
        val mergedLeaves = maxOf(server.leavesCount, server.leafClusters)
        val mergedFruits = server.fruitsCount
        val mergedWitheredLeaves = maxOf(server.witheredCount, mergedTreesWithered)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentLogs = loadActivityLogs(prefs)
        val combinedSeed = server.dailyForest.distinctBy { it.date }
        val (todayTree, pastTrees) = computeDailyForestState(currentLogs, combinedSeed, todayStr)
        val mergedTodayMins = maxOf(todayTree.totalMinutes, server.todayFocusMinutes)
        val mergedTodayStems = maxOf(todayTree.stemsCount, server.todayStemsCount)
        val mergedTodayBranches = maxOf(todayTree.branchesCount, server.todayBranchesCount)
        val mergedTodayLeaves = maxOf(todayTree.leavesCount, server.todayLeavesCount)
        val mergedTodayFruits = maxOf(todayTree.fruitsCount, server.todayFruitsCount)
        val mergedTodayWithered = maxOf(todayTree.witheredSessions, server.todayWitheredCount)

        val (mergedTodayStg, mergedTodayLabel) = if (mergedTodayMins > todayTree.totalMinutes) {
            stageForDailyMinutes(mergedTodayMins, maxOf(1, todayTree.cleanSessions), mergedTodayWithered)
        } else {
            todayTree.stage to todayTree.stageLabel
        }

        savePastForest(prefs, pastTrees)

        prefs.edit()
            .putInt(KEY_TOTAL_SESSIONS, mergedSessions)
            .putInt(KEY_ACTIVE_DAYS, mergedActiveDays)
            .putInt(KEY_CURRENT_STREAK, effectiveCurrentStreak)
            .putInt(KEY_LONGEST_STREAK, mergedLongestStreak)
            .putInt(KEY_CONSISTENCY_SCORE, mergedScore)
            .putInt(KEY_TREES_GROWN, mergedTreesGrown)
            .putInt(KEY_TREES_WITHERED, mergedTreesWithered)
            .putInt(KEY_COMPLETED_MINUTES, mergedCompletedMinutes)
            .putInt(KEY_STEMS_COUNT, mergedStems)
            .putInt(KEY_BRANCHES_COUNT, mergedBranches)
            .putInt(KEY_LEAVES_COUNT, mergedLeaves)
            .putInt(KEY_FRUITS_COUNT, mergedFruits)
            .putInt(KEY_WITHERED_LEAVES, mergedWitheredLeaves)
            .putString(KEY_FIRST_DATE, cleanFirstDate)
            .putString(KEY_LAST_DATE, cleanLastDate)
            .apply()

        _statsFlow.value = FocusStats(
            consistencyScore = mergedScore,
            treesGrown = mergedTreesGrown,
            treesWithered = mergedTreesWithered,
            totalCompletedMinutes = mergedCompletedMinutes,
            totalStemLevel = mergedStems,
            totalLeafCount = mergedLeaves,
            totalWitheredLeaves = mergedWitheredLeaves,
            stemsCount = mergedStems,
            branchesCount = mergedBranches,
            leavesCount = mergedLeaves,
            fruitsCount = mergedFruits,
            todayFocusMinutes = mergedTodayMins,
            todayTreeStage = mergedTodayStg,
            todayTreeStageLabel = mergedTodayLabel,
            todayStemsCount = mergedTodayStems,
            todayBranchesCount = mergedTodayBranches,
            todayLeavesCount = mergedTodayLeaves,
            todayFruitsCount = mergedTodayFruits,
            todayWitheredCount = mergedTodayWithered,
            pastForestTrees = pastTrees,
            currentStreak = effectiveCurrentStreak,
            longestStreak = mergedLongestStreak,
            totalSessions = mergedSessions,
            activeFocusDays = mergedActiveDays,
            firstFocusDate = cleanFirstDate,
            lastFocusDate = cleanLastDate,
            last7DaysActivity = computeLast7DaysActivity(currentLogs)
        )
        android.util.Log.d(
            "FLOW_SYNC",
            "[SYNC] user_id=${prefs.getInt("user_id", 1)} base_url=${com.simats.focusflow.data.api.RetrofitClient.baseUrl} total_sessions=$mergedSessions today_trees=$mergedTreesGrown"
        )
        android.util.Log.d(
            "STREAK_DEBUG",
            "[STREAK_DEBUG] user_id=${prefs.getInt("user_id", 1)} trees_grown=$mergedTreesGrown current_streak=$effectiveCurrentStreak total_sessions=$mergedSessions distinct_dates=$mergedActiveDays"
        )
    }
}
