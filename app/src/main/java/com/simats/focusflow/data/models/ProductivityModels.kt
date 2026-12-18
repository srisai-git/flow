package com.simats.focusflow.data.models

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName



@Immutable
data class TaskItem(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("user_id")
    val userId: Int = 0,

    @SerializedName("title")
    val title: String = "",

    @SerializedName("description")
    val description: String = "",

    @SerializedName("category")
    val category: String = "General",

    @SerializedName("priority")
    val priority: String = "medium",

    @SerializedName("due_date")
    val dueDate: String = "",

    @SerializedName("scheduled_time")
    val scheduledTime: String? = null,

    @SerializedName("deadline_timestamp")
    val deadlineTimestamp: Long? = null,

    @SerializedName("is_completed")
    val isCompleted: Boolean = false,

    @SerializedName("created_at")
    val createdAt: String? = null,

    val isSynced: Boolean = true,
    val clientId: String = ""
)

@Immutable
data class TaskBreakdownRequest(
    @SerializedName("task_title") val taskTitle: String = "",
    @SerializedName("title") val title: String = ""
)

@Immutable
data class TaskBreakdownResponse(
    @SerializedName("status") val status: String = "",
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("task") val task: String = "",
    @SerializedName("subtasks") val subtasks: List<String> = emptyList()
)



@Immutable
data class HabitItem(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("user_id")
    val userId: Int = 0,

    @SerializedName("title")
    val title: String = "",

    @SerializedName("icon")
    val icon: String = "habit",

    @SerializedName("frequency")
    val frequency: String = "daily",

    @SerializedName("streak_count")
    val streakCount: Int = 0,

    @SerializedName("longest_streak")
    val longestStreak: Int = 0,

    @SerializedName("total_completions")
    val totalCompletions: Int = 0,

    @SerializedName("is_completed_today")
    val isCompletedToday: Boolean = false
)

@Immutable
data class HabitWeeklyChartItem(
    @SerializedName("date") val date: String = "",
    @SerializedName("day") val day: String = "",
    @SerializedName("completed_count") val completedCount: Int = 0,
    @SerializedName("total_count") val totalCount: Int = 0,
    @SerializedName("completion_rate") val completionRate: Float = 0f
)

@Immutable
data class HabitMonthlyChartItem(
    @SerializedName("week_label") val weekLabel: String = "",
    @SerializedName("completed_count") val completedCount: Int = 0,
    @SerializedName("completion_rate") val completionRate: Float = 0f
)

@Immutable
data class HabitUserStats(
    @SerializedName("current_streak") val currentStreak: Int = 0,
    @SerializedName("longest_streak") val longestStreak: Int = 0,
    @SerializedName("total_habits_completed") val totalHabitsCompleted: Int = 0,
    @SerializedName("total_focus_minutes") val totalFocusMinutes: Int = 0,
    @SerializedName("avg_consistency_percent") val avgConsistencyPercent: Float = 0f,
    @SerializedName("weekly_chart_data") val weeklyChartData: List<HabitWeeklyChartItem> = emptyList(),
    @SerializedName("monthly_chart_data") val monthlyChartData: List<HabitMonthlyChartItem> = emptyList()
)



@Immutable
data class DashboardData(
    @SerializedName("user_name")
    val userName: String = "",

    @SerializedName("user_avatar")
    val userAvatar: String = "",

    @SerializedName("focus_minutes_today")
    val focusMinutesToday: Int = 0,

    @SerializedName("focus_goal_minutes")
    val focusGoalMinutes: Int = 240,

    @SerializedName("pending_task_count")
    val pendingTaskCount: Int = 0,

    @SerializedName("completed_task_count")
    val completedTaskCount: Int = 0,

    @SerializedName("streak_days")
    val streakDays: Int = 1,

    @SerializedName("longest_streak")
    val longestStreak: Int = 1,

    @SerializedName("total_habits_completed")
    val totalHabitsCompleted: Int = 0,

    @SerializedName("total_focus_minutes")
    val totalFocusMinutes: Int = 0,

    @SerializedName("weekly_focus_minutes")
    val weeklyFocusMinutes: List<Int> = emptyList(),

    @SerializedName("distraction_count_today")
    val distractionCountToday: Int = 0,

    @SerializedName("priority_tasks")
    val priorityTasks: List<TaskItem> = emptyList(),

    @SerializedName("habits")
    val habits: List<HabitItem> = emptyList()
)

data class DashboardResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("data")
    val data: DashboardData? = null
)

data class TasksResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("data")
    val data: List<TaskItem> = emptyList()
)

data class TaskActionResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("message")
    val message: String = "",

    @SerializedName("is_completed")
    val isCompleted: Boolean? = null,

    @SerializedName("data")
    val data: TaskItem? = null
)

data class HabitsResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("data")
    val data: List<HabitItem> = emptyList(),

    @SerializedName("user_stats")
    val userStats: HabitUserStats? = null
)

data class HabitsResult(
    val habits: List<HabitItem> = emptyList(),
    val userStats: HabitUserStats = HabitUserStats()
)

data class HabitActionResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("message")
    val message: String = "",

    @SerializedName("is_completed_today")
    val isCompletedToday: Boolean? = null,

    @SerializedName("streak_count")
    val streakCount: Int? = null,

    @SerializedName("data")
    val data: HabitItem? = null
)

data class LogSessionRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("duration_minutes")
    val durationMinutes: Int,

    @SerializedName("session_type")
    val sessionType: String = "pomodoro",

    @SerializedName("task_id")
    val taskId: Int? = null,

    @SerializedName("tag")
    val tag: String? = null,

    @SerializedName("activity_type")
    val activityType: String? = null,

    @SerializedName("platform_source")
    val platformSource: String = "Android",

    @SerializedName("status_reason")
    val statusReason: String? = null,

    @SerializedName("status")
    val status: String = "completed",

    @SerializedName("started_at")
    val startedAt: String? = null,

    @SerializedName("completed_at")
    val completedAt: String? = null,

    @SerializedName("client_date")
    val clientDate: String? = null,

    @SerializedName("session_uuid")
    val sessionUuid: String? = null,

    @SerializedName("tree_type")
    val treeType: String = "oak"
)

data class LogSessionResponse(
    @SerializedName("status")
    val rawStatus: Any? = false,

    @SerializedName("message")
    val message: String = "",

    @SerializedName("session_id")
    val sessionId: Int? = null,

    @SerializedName("today_total_minutes")
    val todayTotalMinutes: Int? = null,

    @SerializedName("trees_grown")
    val treesGrown: Int? = null,

    @SerializedName("trees_withered")
    val treesWithered: Int? = null,

    @SerializedName("total_completed_minutes")
    val totalCompletedMinutes: Int? = null,

    @SerializedName("stem_segments")
    val stemSegments: Int? = null,

    @SerializedName("leaf_clusters")
    val leafClusters: Int? = null,

    @SerializedName("withered_count")
    val witheredCount: Int? = null,

    @SerializedName("stems_count")
    val stemsCount: Int? = null,

    @SerializedName("branches_count")
    val branchesCount: Int? = null,

    @SerializedName("leaves_count")
    val leavesCount: Int? = null,

    @SerializedName("fruits_count")
    val fruitsCount: Int? = null,

    @SerializedName("today_focus_minutes")
    val todayFocusMinutes: Int? = null,

    @SerializedName("today_tree_stage")
    val todayTreeStage: Int? = null,

    @SerializedName("today_tree_stage_label")
    val todayTreeStageLabel: String? = null,

    @SerializedName("today_stems_count")
    val todayStemsCount: Int? = null,

    @SerializedName("today_branches_count")
    val todayBranchesCount: Int? = null,

    @SerializedName("today_leaves_count")
    val todayLeavesCount: Int? = null,

    @SerializedName("today_fruits_count")
    val todayFruitsCount: Int? = null,

    @SerializedName("today_withered_count")
    val todayWitheredCount: Int? = null,

    @SerializedName("daily_forest")
    val dailyForest: List<DailyForestTree> = emptyList(),

    @SerializedName("tree_status")
    val treeStatus: String? = null
) {
    val status: Boolean
        get() = rawStatus == true || rawStatus == "success" || (sessionId != null && sessionId > 0)
}

@Immutable
data class FocusSessionRecord(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("user_id")
    val userId: Int = 0,

    @SerializedName("task_id")
    val taskId: Int? = null,

    @SerializedName("duration_minutes")
    val durationMinutes: Int = 25,

    @SerializedName("session_type")
    val sessionType: String = "pomodoro",

    @SerializedName("tag")
    val tag: String = "",

    @SerializedName("activity_type")
    val activityType: String = "",

    @SerializedName("platform_source")
    val platformSource: String = "Android",

    @SerializedName("status_reason")
    val statusReason: String? = null,

    @SerializedName("status")
    val status: String = "completed",

    @SerializedName("started_at")
    val startedAt: String = "",

    @SerializedName("completed_at")
    val completedAt: String = "",

    @SerializedName("task_title")
    val taskTitle: String = "",

    @SerializedName("task_category")
    val taskCategory: String = "",

    @SerializedName("session_uuid")
    val sessionUuid: String = "",

    @SerializedName("tree_status")
    val treeStatus: String = "",

    @SerializedName("tree_type")
    val treeType: String = "oak",

    @SerializedName("client_date")
    val clientDate: String = "",

    val isSynced: Boolean = true
)

data class FocusSessionsResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("data")
    val data: List<FocusSessionRecord> = emptyList()
)

data class CreateTaskRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("title")
    val title: String,

    @SerializedName("description")
    val description: String = "",

    @SerializedName("priority")
    val priority: String = "medium",

    @SerializedName("due_date")
    val dueDate: String = "",

    @SerializedName("scheduled_time")
    val scheduledTime: String? = null,

    @SerializedName("category")
    val category: String = "General",

    @SerializedName("deadline_timestamp")
    val deadlineTimestamp: Long? = null
)

data class UpdateTaskRequest(
    @SerializedName("action")
    val action: String = "update",

    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("task_id")
    val taskId: Int,

    @SerializedName("title")
    val title: String,

    @SerializedName("description")
    val description: String = "",

    @SerializedName("priority")
    val priority: String = "medium",

    @SerializedName("due_date")
    val dueDate: String = "",

    @SerializedName("scheduled_time")
    val scheduledTime: String? = null,

    @SerializedName("category")
    val category: String = "General",

    @SerializedName("deadline_timestamp")
    val deadlineTimestamp: Long? = null
)

data class ToggleTaskRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("task_id")
    val taskId: Int,

    @SerializedName("action")
    val action: String = "toggle",

    @SerializedName("is_completed")
    val isCompleted: Boolean? = null
)

data class DeleteTaskRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("task_id")
    val taskId: Int,

    @SerializedName("action")
    val action: String = "delete"
)

data class ToggleHabitRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("habit_id")
    val habitId: Int,

    @SerializedName("action")
    val action: String = "toggle"
)

data class CreateHabitRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("title")
    val title: String,

    @SerializedName("icon")
    val icon: String = "bolt",

    @SerializedName("frequency")
    val frequency: String = "daily",

    @SerializedName("action")
    val action: String = "create"
)

data class DeleteHabitRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("habit_id")
    val habitId: Int,

    @SerializedName("action")
    val action: String = "delete"
)



@Immutable
data class ProfileData(
    @SerializedName("id")
    val id: Int = 1,

    @SerializedName("name")
    val name: String = "",

    @SerializedName("email")
    val email: String = "",

    @SerializedName("avatar")
    val avatar: String = "",

    @SerializedName("bio")
    val bio: String = "",

    @SerializedName("created_at")
    val createdAt: String = "",

    @SerializedName("member_since")
    val memberSince: String = "Member since October 2026",

    @SerializedName("total_focus_hours")
    val totalFocusHours: Float = 0f,

    @SerializedName("total_focus_minutes")
    val totalFocusMinutes: Int = 0,

    @SerializedName("completed_tasks_count")
    val completedTasksCount: Int = 0,

    @SerializedName("current_streak")
    val currentStreak: Int = 0,

    @SerializedName("daily_focus_goal_minutes")
    val dailyFocusGoalMinutes: Int = 240,

    @SerializedName("preferred_focus_duration")
    val preferredFocusDuration: Int = 45,

    @SerializedName("reminders_enabled")
    val remindersEnabled: Boolean = true
)

data class GetProfileResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("message")
    val message: String = "",

    @SerializedName("data")
    val data: ProfileData? = null
)

data class UpdateProfileRequest(
    @SerializedName("user_id")
    val userId: Int,

    @SerializedName("name")
    val name: String,

    @SerializedName("email")
    val email: String,

    @SerializedName("bio")
    val bio: String = "",

    @SerializedName("avatar")
    val avatar: String = "",

    @SerializedName("reminders_enabled")
    val remindersEnabled: Boolean? = null,

    @SerializedName("daily_focus_goal_minutes")
    val dailyFocusGoalMinutes: Int? = null,

    @SerializedName("preferred_focus_duration")
    val preferredFocusDuration: Int? = null
)

data class UpdateProfileResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("message")
    val message: String = "",

    @SerializedName("data")
    val data: ProfileData? = null
)

@Immutable
data class DailyChartItem(
    @SerializedName("date") val date: String = "",
    @SerializedName("day") val day: String = "",
    @SerializedName("focus_minutes") val focusMinutes: Int = 0
)

@Immutable
data class TasksSummary(
    @SerializedName("total_tasks") val totalTasks: Int = 0,
    @SerializedName("pending_tasks") val pendingTasks: Int = 0,
    @SerializedName("completed_tasks") val completedTasks: Int = 0,
    @SerializedName("completion_rate_percent") val completionRatePercent: Float = 0f
)

@Immutable
data class HourlyFocusItem(
    @SerializedName("hour") val hour: String = "",
    @SerializedName("minutes") val minutes: Int = 0
)

@Immutable
data class DistractionCategoryItem(
    @SerializedName("category") val category: String = "",
    @SerializedName("count") val count: Int = 0,
    @SerializedName("percent") val percent: Int = 0
)

@Immutable
data class DistractionsSummary(
    @SerializedName("total_events") val totalEvents: Int = 0,
    @SerializedName("per_session_rate") val perSessionRate: Float = 0f,
    @SerializedName("top_category") val topCategory: String = "Social Media",
    @SerializedName("categories") val categories: List<DistractionCategoryItem> = emptyList()
)

@Immutable
data class WeeklyActiveDayItem(
    @SerializedName("week_label") val weekLabel: String = "",
    @SerializedName("active_days") val activeDays: Int = 0
)

@Immutable
data class MonthlySummary(
    @SerializedName("four_week_focus_hours") val fourWeekFocusHours: Float = 0f,
    @SerializedName("four_week_tasks_done") val fourWeekTasksDone: Int = 0,
    @SerializedName("active_days_count") val activeDaysCount: Int = 0,
    @SerializedName("weekly_active_days") val weeklyActiveDays: List<WeeklyActiveDayItem> = emptyList()
)

@Immutable
data class InsightsData(
    @SerializedName("today_focus_minutes") val todayFocusMinutes: Int = 0,
    @SerializedName("week_focus_minutes") val weekFocusMinutes: Int = 0,
    @SerializedName("daily_focus_goal_minutes") val dailyFocusGoalMinutes: Int = 210,
    @SerializedName("daily_goal_progress_percent") val dailyGoalProgressPercent: Float = 0f,
    @SerializedName("current_streak_days") val currentStreakDays: Int = 0,
    @SerializedName("longest_streak_days") val longestStreakDays: Int = 1,
    @SerializedName("total_sessions") val totalSessions: Int = 0,
    @SerializedName("best_window") val bestWindow: String = "09:00–11:00",
    @SerializedName("tasks_summary") val tasksSummary: TasksSummary = TasksSummary(),
    @SerializedName("daily_chart_data") val dailyChartData: List<DailyChartItem> = emptyList(),
    @SerializedName("hourly_focus_data") val hourlyFocusData: List<HourlyFocusItem> = emptyList(),
    @SerializedName("distractions_summary") val distractionsSummary: DistractionsSummary = DistractionsSummary(),
    @SerializedName("monthly_summary") val monthlySummary: MonthlySummary = MonthlySummary()
)

data class InsightsResponse(
    @SerializedName("status") val status: Boolean = false,
    @SerializedName("message") val message: String = "",
    @SerializedName("data") val data: InsightsData? = null
)

data class GrootRequest(
    @SerializedName("message") val message: String = "",
    @SerializedName("prompt") val prompt: String = message,
    @SerializedName("query") val query: String = message,
    @SerializedName("text") val text: String = message
)

data class GrootResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("status") val status: String? = null,
    @SerializedName("message") val message: String = "",
    @SerializedName("response") val response: String? = null,
    @SerializedName("reply") val reply: String? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("insight") val insight: String? = null,
    @SerializedName("actions") val actions: List<AiAction> = emptyList(),
    @SerializedName("action") val action: AiAction? = null
)

@Immutable
data class DistractionLogItem(
    @SerializedName("id") val id: Int = 0,
    @SerializedName("user_id") val userId: Int = 0,
    @SerializedName("reason") val reason: String = "",
    @SerializedName("category") val category: String = "Other",
    @SerializedName("duration_seconds") val durationSeconds: Int = 0,
    @SerializedName("created_at") val createdAt: String = "",
    val isSynced: Boolean = true,
    val clientId: String = ""
)

data class LogDistractionRequest(
    @SerializedName("user_id") val userId: Int,
    @SerializedName("reason") val reason: String,
    @SerializedName("category") val category: String = "Other",
    @SerializedName("duration_seconds") val durationSeconds: Int = 0
)

data class DistractionsResponse(
    @SerializedName("status") val status: Boolean = false,
    @SerializedName("message") val message: String = "",
    @SerializedName("data") val data: List<DistractionLogItem> = emptyList()
)

data class LogDistractionResponse(
    @SerializedName("status") val status: Boolean = false,
    @SerializedName("message") val message: String = "",
    @SerializedName("id") val id: Int? = null
)

@Immutable
data class ChatHistoryMessage(
    @SerializedName("role") val role: String = "user",
    @SerializedName("content") val content: String = ""
)

@Immutable
data class AiRequest(
    @SerializedName("user_id") val userId: Int = 1,
    @SerializedName("prompt") val prompt: String = "",
    @SerializedName("message") val message: String = prompt,
    @SerializedName("query") val query: String = prompt,
    @SerializedName("text") val text: String = prompt,
    @SerializedName("history") val history: List<ChatHistoryMessage> = emptyList(),
    @SerializedName("query_type") val queryType: String = "chat",
    @SerializedName("max_tokens") val maxTokens: Int = 400,
    @SerializedName("temperature") val temperature: Float = 0.3f,
    @SerializedName("app_context") val appContext: String? = null,
    @SerializedName("app_knowledge") val appKnowledge: String? = null
)

@Immutable
data class AiAction(
    @SerializedName("type") val type: String = "",
    @SerializedName("duration") val duration: Int = 25,
    @SerializedName("mode") val mode: String = "FOCUS",
    @SerializedName("title") val title: String = "",
    @SerializedName("priority") val priority: String = "medium",
    @SerializedName("category") val category: String = "General",
    @SerializedName("route") val route: String = "",
    @SerializedName("screen_name") val screenName: String = "",
    @SerializedName("daily_minutes") val dailyMinutes: Int = 240,
    @SerializedName("id") val id: Int = 0,
    @SerializedName("deadlineTimestamp") val deadlineTimestamp: Long? = null,
    @SerializedName("payload") val payload: Map<String, Any?> = emptyMap()
) {
    val resolvedTitle: String
        get() = title.ifBlank { payload["title"]?.toString() ?: "" }

    val resolvedPriority: String
        get() = priority.ifBlank { payload["priority"]?.toString() ?: "medium" }

    val resolvedDuration: Int
        get() = if (duration > 0 && duration != 25) duration else ((payload["duration"] as? Number)?.toInt() ?: (payload["duration"]?.toString()?.toIntOrNull() ?: duration))

    val resolvedMode: String
        get() = if (mode.isNotBlank() && mode != "FOCUS") mode else (payload["mode"]?.toString() ?: mode)

    val resolvedRoute: String
        get() = route.ifBlank { payload["route"]?.toString() ?: (payload["tab"]?.toString() ?: "") }

    val resolvedId: Int
        get() = if (id > 0) id else ((payload["id"] as? Number)?.toInt() ?: (payload["id"]?.toString()?.toIntOrNull() ?: 0))

    val resolvedDeadlineTimestamp: Long?
        get() = deadlineTimestamp ?: (payload["deadlineTimestamp"] as? Number)?.toLong() ?: (payload["deadline_timestamp"] as? Number)?.toLong()
}

@Immutable
data class AiResponse(
    @SerializedName("status") val status: String = "success",
    @SerializedName("insight") val insight: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("reply") val reply: String? = null,
    @SerializedName("response") val response: String? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("action") val action: AiAction? = null,
    @SerializedName("actions") val actions: List<AiAction> = emptyList(),
    @SerializedName("timestamp") val timestamp: String? = null
) {
    val resolvedText: String
        get() = reply?.ifBlank { null }
            ?: response?.ifBlank { null }
            ?: text?.ifBlank { null }
            ?: insight?.ifBlank { null }
            ?: message?.ifBlank { null }
            ?: ""
}

data class ResetStatsRequest(
    @SerializedName("user_id")
    val userId: Int
)

data class ResetStatsResponse(
    @SerializedName("status")
    val status: Boolean = false,

    @SerializedName("message")
    val message: String = ""
)

@Immutable
data class DailyForestTree(
    @SerializedName("date") val date: String = "",
    @SerializedName("total_minutes") val totalMinutes: Int = 0,
    @SerializedName("stage") val stage: Int = 1,
    @SerializedName("stage_label") val stageLabel: String = "Leaf Sprout",
    @SerializedName("status") val status: String = "grown",
    @SerializedName("clean_sessions") val cleanSessions: Int = 0,
    @SerializedName("withered_sessions") val witheredSessions: Int = 0,
    @SerializedName("stems_count") val stemsCount: Int = 0,
    @SerializedName("branches_count") val branchesCount: Int = 0,
    @SerializedName("leaves_count") val leavesCount: Int = 0,
    @SerializedName("fruits_count") val fruitsCount: Int = 0
)

@Immutable
data class StreakData(
    @SerializedName("user_id") val userId: Int = 1,
    @SerializedName("current_streak") val currentStreak: Int = 0,
    @SerializedName("longest_streak") val longestStreak: Int = 0,
    @SerializedName("focus_score") val focusScore: Int = 0,
    @SerializedName("consistency_score") val consistencyScore: Int = 0,
    @SerializedName("trees_grown") val treesGrown: Int = 0,
    @SerializedName("trees_withered") val treesWithered: Int = 0,
    @SerializedName("total_completed_minutes") val totalCompletedMinutes: Int = 0,
    @SerializedName("stem_segments") val stemSegments: Int = 0,
    @SerializedName("leaf_clusters") val leafClusters: Int = 0,
    @SerializedName("stems_count") val stemsCount: Int = 0,
    @SerializedName("branches_count") val branchesCount: Int = 0,
    @SerializedName("leaves_count") val leavesCount: Int = 0,
    @SerializedName("fruits_count") val fruitsCount: Int = 0,
    @SerializedName("withered_count") val witheredCount: Int = 0,
    @SerializedName("today_focus_minutes") val todayFocusMinutes: Int = 0,
    @SerializedName("today_tree_stage") val todayTreeStage: Int = 0,
    @SerializedName("today_tree_stage_label") val todayTreeStageLabel: String = "Ready to Sprout",
    @SerializedName("today_stems_count") val todayStemsCount: Int = 0,
    @SerializedName("today_branches_count") val todayBranchesCount: Int = 0,
    @SerializedName("today_leaves_count") val todayLeavesCount: Int = 0,
    @SerializedName("today_fruits_count") val todayFruitsCount: Int = 0,
    @SerializedName("today_withered_count") val todayWitheredCount: Int = 0,
    @SerializedName("daily_forest") val dailyForest: List<DailyForestTree> = emptyList(),
    @SerializedName("total_sessions_completed") val totalSessionsCompleted: Int = 0,
    @SerializedName("active_focus_days") val activeFocusDays: Int = 0,
    @SerializedName("first_focus_date") val firstFocusDate: String? = null,
    @SerializedName("total_active_days") val totalActiveDays: Int = 0,
    @SerializedName("last_active_date") val lastActiveDate: String? = null
)

@Immutable
data class StreakResponse(
    @SerializedName("status") val status: String = "success",
    @SerializedName("data") val data: StreakData? = null,
    @SerializedName("message") val message: String? = null
)


