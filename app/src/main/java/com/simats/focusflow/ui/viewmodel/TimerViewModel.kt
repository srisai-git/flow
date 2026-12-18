package com.simats.focusflow.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simats.focusflow.data.local.FocusSessionDatabase
import com.simats.focusflow.data.models.FocusSessionRecord
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.service.FocusTimerService
import com.simats.focusflow.service.SmartBreakCategory
import com.simats.focusflow.service.SmartBreakManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Immutable
enum class TimerMode(val title: String) {
    FOCUS("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break")
}

@Immutable
data class TimerUiState(
    val currentMode: TimerMode = TimerMode.FOCUS,
    val isBreak: Boolean = false,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val completedSessions: Int = 0,
    val recentSessions: List<FocusSessionRecord> = emptyList(),
    val toastMessage: String? = null,
    val isSettingsOpen: Boolean = false,
    val isHistoryOpen: Boolean = false,
    val smartMidBreaksEnabled: Boolean = true,
    val smartBreakPromptVisible: Boolean = false,
    val smartBreakCategory: SmartBreakCategory = SmartBreakCategory.HYDRATION,
    val smartBreakTitle: String = "Hydration Break",
    val smartBreakSuggestion: String? = null,
    val smartBreakReason: String = "Attention naturally dips after 25–50 mins of continuous focus",
    val smartBreakDurationMinutes: Int = SmartBreakManager.MICRO_BREAK_MINUTES,
    val isMidSessionBreakActive: Boolean = false,
    val selectedActivity: String = "Study / Exam Prep"
) {
    val progress: Float
        get() = if (totalSeconds > 0) remainingSeconds.toFloat() / totalSeconds.toFloat() else 0f

    val formattedTime: String
        get() {
            val mins = remainingSeconds / 60
            val secs = remainingSeconds % 60
            return String.format("%02d:%02d", mins, secs)
        }

    fun getDurationMinutes(mode: TimerMode = currentMode): Int {
        return when (mode) {
            TimerMode.FOCUS -> focusMinutes
            TimerMode.SHORT_BREAK -> shortBreakMinutes
            TimerMode.LONG_BREAK -> longBreakMinutes
        }
    }
}

class TimerViewModel(
    private val repository: ProductivityRepository = ProductivityRepository(),
    private var sessionManager: SessionManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TimerUiState())
    val uiState: StateFlow<TimerUiState> = _uiState.asStateFlow()

    private var appContext: Context? = null
    private var currentUserId: Int = 1
    private var activeSessionId: String = java.util.UUID.randomUUID().toString()
    private val isSessionPersisted = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var isSavingSession = false

    init {
        viewModelScope.launch {
            try {
                FocusTimerService.timerStateFlow.collect { serviceState ->
                    _uiState.update { current ->
                        current.copy(
                            currentMode = serviceState.currentMode,
                            isBreak = serviceState.currentMode != TimerMode.FOCUS,
                            focusMinutes = serviceState.focusMinutes,
                            shortBreakMinutes = serviceState.shortBreakMinutes,
                            longBreakMinutes = serviceState.longBreakMinutes,
                            totalSeconds = serviceState.totalSeconds,
                            remainingSeconds = serviceState.remainingSeconds,
                            isRunning = serviceState.isRunning,
                            isPaused = !serviceState.isRunning && serviceState.remainingSeconds > 0 && serviceState.remainingSeconds < serviceState.totalSeconds,
                            completedSessions = serviceState.completedSessions,
                            toastMessage = serviceState.toastMessage,
                            smartMidBreaksEnabled = serviceState.smartMidBreaksEnabled,
                            smartBreakPromptVisible = serviceState.smartBreakPromptVisible,
                            smartBreakCategory = serviceState.smartBreakCategory,
                            smartBreakTitle = serviceState.smartBreakTitle,
                            smartBreakSuggestion = serviceState.smartBreakSuggestion,
                            smartBreakReason = serviceState.smartBreakReason,
                            smartBreakDurationMinutes = serviceState.smartBreakDurationMinutes,
                            isMidSessionBreakActive = serviceState.isMidSessionBreakActive,
                            selectedActivity = serviceState.selectedActivity
                        )
                    }
                }
            } catch (_: Exception) {}
        }
        viewModelScope.launch(Dispatchers.IO) {
            ProductivityRepository.sessionLoggedEventFlow.collect {
                loadSessionHistory()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            FocusSessionDatabase.sessionTableChangedFlow.collect {
                loadSessionHistory()
            }
        }
    }

    fun initSessionManager(context: Context, manager: SessionManager) {
        this.appContext = context.applicationContext
        this.sessionManager = manager
        ProductivityRepository.init(context)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val smartEnabled = manager.smartMidBreaksEnabledFlow.first()
                _uiState.update { it.copy(smartMidBreaksEnabled = smartEnabled) }
                FocusTimerService.setSmartMidBreaksEnabled(context.applicationContext, smartEnabled)
            } catch (_: Exception) {
            }
            try {
                val session = manager.userSessionFlow.first()
                if (session.userId != null && session.userId > 0) {
                    currentUserId = session.userId
                }
            } catch (e: Exception) {
                android.util.Log.e("TimerViewModel", "Failed to get user session: ${e.message}")
            }
            loadSessionHistory()
        }
    }

    fun initSessionManager(manager: SessionManager) {
        this.sessionManager = manager
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val smartEnabled = manager.smartMidBreaksEnabledFlow.first()
                _uiState.update { it.copy(smartMidBreaksEnabled = smartEnabled) }
                appContext?.let { FocusTimerService.setSmartMidBreaksEnabled(it, smartEnabled) }
            } catch (_: Exception) {
            }
            try {
                val session = manager.userSessionFlow.first()
                if (session.userId != null && session.userId > 0) {
                    currentUserId = session.userId
                }
            } catch (e: Exception) {
                android.util.Log.e("TimerViewModel", "Failed to get user session: ${e.message}")
            }
            loadSessionHistory()
        }
    }

    fun loadSessionHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val rawLocalSessions = appContext?.let { ctx ->
                try {
                    FocusSessionDatabase.getInstance(ctx).getRecentSessions(currentUserId, 50)
                } catch (e: Exception) {
                    android.util.Log.e("TimerViewModel", "Failed to get local sessions: ${e.message}")
                    emptyList()
                }
            } ?: emptyList()

            val todayPrefix = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

            val distinctLocal = deduplicateSessionRecords(
                rawLocalSessions.filter { it.userId == currentUserId && !it.sessionType.contains("break", ignoreCase = true) }
            ).sortedByDescending { it.completedAt.ifBlank { it.startedAt } }

            if (distinctLocal.isNotEmpty()) {
                val localTodayCount = distinctLocal.count {
                    it.completedAt.startsWith(todayPrefix) || it.startedAt.startsWith(todayPrefix)
                }
                withContext(Dispatchers.Main) {
                    _uiState.update { current ->
                        current.copy(
                            recentSessions = distinctLocal,
                            completedSessions = localTodayCount
                        )
                    }
                }
            }

            val result = try {
                repository.getRecentSessions(currentUserId)
            } catch (e: Exception) {
                android.util.Log.e("TimerViewModel", "Failed to get recent sessions: ${e.message}")
                Result.failure(e)
            }
            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { list ->
                        val distinct = deduplicateSessionRecords(
                            (distinctLocal + list).filter { it.userId == currentUserId && !it.sessionType.contains("break", ignoreCase = true) }
                        ).sortedByDescending { it.completedAt.ifBlank { it.startedAt } }

                        val todayCount = distinct.count {
                            it.completedAt.startsWith(todayPrefix) || it.startedAt.startsWith(todayPrefix)
                        }
                        _uiState.update { current ->
                            current.copy(
                                recentSessions = distinct,
                                completedSessions = todayCount
                            )
                        }
                    },
                    onFailure = {  }
                )
            }
        }
    }

    private fun deduplicateSessionRecords(sessions: List<FocusSessionRecord>): List<FocusSessionRecord> {
        val result = mutableListOf<FocusSessionRecord>()
        for (session in sessions) {
            val isDuplicate = result.any { existing ->
                if (session.sessionUuid.isNotBlank() && existing.sessionUuid.isNotBlank()) {
                    session.sessionUuid == existing.sessionUuid
                } else if (session.durationMinutes == existing.durationMinutes) {
                    val sStart = session.startedAt.take(16)
                    val eStart = existing.startedAt.take(16)
                    val sEnd = session.completedAt.take(16)
                    val eEnd = existing.completedAt.take(16)
                    sStart == eStart || (sEnd.isNotBlank() && eEnd.isNotBlank() && sEnd == eEnd)
                } else {
                    false
                }
            }
            if (!isDuplicate) {
                result.add(session)
            }
        }
        return result.sortedByDescending { it.id }
    }

    fun resetSessionState() {
        _uiState.value = TimerUiState(
            currentMode = TimerMode.FOCUS,
            focusMinutes = 25,
            shortBreakMinutes = 5,
            longBreakMinutes = 15,
            totalSeconds = 25 * 60,
            remainingSeconds = 25 * 60,
            isRunning = false,
            completedSessions = 0,
            recentSessions = emptyList(),
            toastMessage = null,
            isSettingsOpen = false,
            isHistoryOpen = false
        )
        currentUserId = -1
    }

    fun setSettingsOpen(isOpen: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = isOpen) }
    }

    fun setHistoryOpen(isOpen: Boolean) {
        _uiState.update { it.copy(isHistoryOpen = isOpen) }
        if (isOpen) {
            loadSessionHistory()
        }
    }

    fun updateCustomDurations(focus: Int, shortBreak: Int, longBreak: Int) {
        val f = focus.coerceIn(1, 720)
        val sb = shortBreak.coerceIn(1, 60)
        val lb = longBreak.coerceIn(1, 90)

        _uiState.update { it.copy(isSettingsOpen = false) }
        appContext?.let { ctx ->
            FocusTimerService.setDurations(ctx, f, sb, lb)
        }
    }

    fun setCustomFocusDuration(hours: Int, minutes: Int) {
        val totalMinutes = (hours * 60 + minutes).coerceIn(1, 720)
        val sb = _uiState.value.shortBreakMinutes
        val lb = _uiState.value.longBreakMinutes
        _uiState.update { current ->
            val secs = totalMinutes * 60
            current.copy(
                focusMinutes = totalMinutes,
                totalSeconds = if (current.currentMode == TimerMode.FOCUS) secs else current.totalSeconds,
                remainingSeconds = if (current.currentMode == TimerMode.FOCUS && !current.isRunning) secs else current.remainingSeconds
            )
        }
        appContext?.let { ctx ->
            FocusTimerService.setDurations(ctx, totalMinutes, sb, lb)
        }
    }

    fun selectMode(mode: TimerMode) {
        appContext?.let { ctx ->
            FocusTimerService.selectMode(ctx, mode)
        }
    }

    fun toggleStartPause() {
        appContext?.let { ctx ->
            if (_uiState.value.isRunning) {
                FocusTimerService.pauseTimer(ctx)
            } else {
                activeSessionId = java.util.UUID.randomUUID().toString()
                isSessionPersisted.set(false)
                FocusTimerService.startTimer(ctx, currentUserId, _uiState.value.selectedActivity)
            }
        }
    }

    companion object {
        @Volatile
        var hasSessionViolation: Boolean = false

        val hasSessionViolationFlow = kotlinx.coroutines.flow.MutableStateFlow(false)

        @Volatile
        var sessionViolationReason: String = ""

        @Volatile
        var hasPromptedAccessibilityThisSession: Boolean = false
    }

    @Volatile
    var isStrictClean: Boolean = true
        private set

    fun markStrictViolation() {
        isStrictClean = false
        hasSessionViolation = true
        hasSessionViolationFlow.value = true
        if (sessionViolationReason.isBlank()) {
            sessionViolationReason = "Blocked app opened"
        }
    }

    fun startTimer() {
        isStrictClean = true
        hasSessionViolation = false
        hasSessionViolationFlow.value = false
        sessionViolationReason = ""
        activeSessionId = java.util.UUID.randomUUID().toString()
        isSessionPersisted.set(false)
        appContext?.let { ctx ->
            FocusTimerService.startTimer(ctx, currentUserId, _uiState.value.selectedActivity)
        }
    }

    fun requestSmartBreak() {
        appContext?.let { ctx ->
            FocusTimerService.requestSmartBreak(ctx)
        }
    }

    fun startMidSessionBreak() {
        appContext?.let { ctx ->
            FocusTimerService.startMidSessionBreak(ctx)
        }
    }

    fun skipMidSessionBreak() {
        appContext?.let { ctx ->
            FocusTimerService.skipMidSessionBreak(ctx)
        }
    }

    fun setSmartMidBreaksEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                smartMidBreaksEnabled = enabled,
                smartBreakPromptVisible = if (!enabled) false else it.smartBreakPromptVisible
            )
        }
        appContext?.let { ctx ->
            FocusTimerService.setSmartMidBreaksEnabled(ctx, enabled)
        }
        viewModelScope.launch(Dispatchers.IO) {
            sessionManager?.setSmartMidBreaksEnabled(enabled)
        }
    }

    fun setSelectedActivity(activity: String) {
        appContext?.let { ctx ->
            FocusTimerService.setSelectedActivity(ctx, activity)
        }
    }

    fun pauseTimer() {
        appContext?.let { ctx ->
            FocusTimerService.pauseTimer(ctx)
        }
    }

    fun resetTimer() {
        appContext?.let { ctx ->
            FocusTimerService.resetTimer(ctx)
        }
    }

    fun skipBreak() {
        try {
            appContext?.let { ctx ->
                FocusTimerService.skipBreak(ctx)
            } ?: run {
                FocusTimerService.skipBreak(null)
            }
        } catch (_: Exception) {}
    }

    fun skipSession() {
        try {
            appContext?.let { ctx ->
                FocusTimerService.skipSession(ctx)
            } ?: run {
                FocusTimerService.skipSession(null)
            }
        } catch (_: Exception) {}
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    

    fun recordCompletedSession(
        durationMinutes: Int,
        sessionType: String = "pomodoro",
        taskId: Int? = null,
        taskTitle: String? = null,
        taskCategory: String? = null
    ) {
        if (!isSessionPersisted.compareAndSet(false, true)) return
        if (isSavingSession) return
        isSavingSession = true

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val now = Date()
        val endTime = sdf.format(now)
        val cal = Calendar.getInstance()
        cal.time = now
        cal.add(Calendar.MINUTE, -durationMinutes)
        val startTime = sdf.format(cal.time)
        val sessionUuid = activeSessionId

        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.logSession(
                    userId = currentUserId,
                    durationMinutes = durationMinutes,
                    sessionType = sessionType,
                    taskId = taskId,
                    durationSeconds = durationMinutes * 60,
                    startTime = startTime,
                    endTime = endTime,
                    taskTitle = taskTitle,
                    taskCategory = taskCategory,
                    sessionUuid = sessionUuid
                )
                loadSessionHistory()
            } finally {
                isSavingSession = false
            }
        }
    }
}
