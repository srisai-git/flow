package com.simats.focusflow.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import com.simats.focusflow.MainActivity
import com.simats.focusflow.R
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.ui.viewmodel.TimerMode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Immutable
data class TreeCelebrationEvent(
    val id: Long,
    val durationMinutes: Int,
    val isDisqualified: Boolean
)

@Immutable
data class TimerServiceState(
    val currentMode: TimerMode = TimerMode.FOCUS,
    val isBreak: Boolean = false,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isStrictFocus: Boolean = false,
    val completedSessions: Int = 0,
    val targetEndTimeMillis: Long = 0L,
    val activeUserId: Int = 1,
    val toastMessage: String? = null,
    val smartMidBreaksEnabled: Boolean = true,
    val smartBreakPromptVisible: Boolean = false,
    val smartBreakCategory: SmartBreakCategory = SmartBreakCategory.HYDRATION,
    val smartBreakTitle: String = "Hydration Break",
    val smartBreakSuggestion: String? = null,
    val smartBreakReason: String = "Attention naturally dips after 25–50 mins of continuous focus",
    val smartBreakDurationMinutes: Int = SmartBreakManager.MICRO_BREAK_MINUTES,
    val isMidSessionBreakActive: Boolean = false,
    val pausedFocusRemainingSeconds: Int = 0,
    val pausedFocusTotalSeconds: Int = 0,
    val pausedStrictFocus: Boolean = false,
    val elapsedFocusSeconds: Int = 0,
    val lastTriggeredBreakMarkSeconds: Int = -1,
    val deepCycleCount: Int = 0,
    val selectedActivity: String = "Study / Exam Prep",
    val lastTreeCelebration: TreeCelebrationEvent? = null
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



class FocusTimerService : Service() {

    companion object {
        const val RUNNING_CHANNEL_ID = "focus_timer_clean_v4"
        const val COMPLETE_CHANNEL_ID = "focus_complete_clean_v4"
        const val NOTIFICATION_ID = 1001
        const val COMPLETE_NOTIFICATION_ID = 1002
        const val MID_BREAK_NOTIFICATION_ID = 1003

        const val ACTION_START = "com.simats.focusflow.action.START"
        const val ACTION_PAUSE = "com.simats.focusflow.action.PAUSE"
        const val ACTION_RESUME = "com.simats.focusflow.action.RESUME"
        const val ACTION_RESET = "com.simats.focusflow.action.RESET"
        const val ACTION_SKIP = "com.simats.focusflow.action.SKIP"
        const val ACTION_SKIP_BREAK = "com.simats.focusflow.action.SKIP_BREAK"
        const val ACTION_SELECT_MODE = "com.simats.focusflow.action.SELECT_MODE"
        const val ACTION_SET_DURATIONS = "com.simats.focusflow.action.SET_DURATIONS"
        const val ACTION_SET_STRICT_FOCUS = "com.simats.focusflow.action.SET_STRICT_FOCUS"
        const val ACTION_STOP_SERVICE = "com.simats.focusflow.action.STOP_SERVICE"
        const val ACTION_REQUEST_SMART_BREAK = "com.simats.focusflow.action.REQUEST_SMART_BREAK"
        const val ACTION_START_MID_BREAK = "com.simats.focusflow.action.START_MID_BREAK"
        const val ACTION_SKIP_MID_BREAK = "com.simats.focusflow.action.SKIP_MID_BREAK"
        const val ACTION_SET_SMART_MID_BREAKS = "com.simats.focusflow.action.SET_SMART_MID_BREAKS"
        const val ACTION_SET_ACTIVITY = "com.simats.focusflow.action.SET_ACTIVITY"

        const val EXTRA_SMART_MID_BREAKS = "extra_smart_mid_breaks"
        const val EXTRA_ACTIVITY = "extra_activity"

        const val EXTRA_USER_ID = "extra_user_id"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_STRICT_FOCUS = "extra_strict_focus"
        const val EXTRA_FOCUS_MINUTES = "extra_focus_minutes"
        const val EXTRA_SHORT_BREAK_MINUTES = "extra_short_break_minutes"
        const val EXTRA_LONG_BREAK_MINUTES = "extra_long_break_minutes"

        private val _timerStateFlow = MutableStateFlow(TimerServiceState())
        val timerStateFlow: StateFlow<TimerServiceState> = _timerStateFlow.asStateFlow()

        fun startTimer(context: Context, userId: Int, activityType: String? = null) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_USER_ID, userId)
                if (!activityType.isNullOrBlank()) {
                    putExtra(EXTRA_ACTIVITY, activityType.trim())
                }
            }
            startServiceCompat(context, intent)
        }

        fun pauseTimer(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PAUSE
            }
            startServiceCompat(context, intent)
        }

        fun resumeTimer(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESUME
            }
            startServiceCompat(context, intent)
        }

        fun resetTimer(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESET
            }
            startServiceCompat(context, intent)
        }

        fun resetService(context: Context) {
            _timerStateFlow.value = TimerServiceState()
            try {
                val intent = Intent(context, FocusTimerService::class.java)
                context.stopService(intent)
            } catch (_: Exception) {}
        }

        fun skipBreak(context: Context? = null) {
            if (context != null) {
                val intent = Intent(context, FocusTimerService::class.java).apply {
                    action = ACTION_SKIP_BREAK
                }
                startServiceCompat(context, intent)
            } else {
                val current = _timerStateFlow.value
                val isCurrentBreak = current.currentMode != TimerMode.FOCUS
                val nextMode = if (isCurrentBreak) {
                    TimerMode.FOCUS
                } else {
                    if ((current.completedSessions + 1) % 4 == 0) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
                }
                val nextSecs = current.getDurationMinutes(nextMode) * 60
                _timerStateFlow.update {
                    it.copy(
                        currentMode = nextMode,
                        isBreak = nextMode != TimerMode.FOCUS,
                        isRunning = false,
                        isPaused = false,
                        isStrictFocus = false,
                        totalSeconds = nextSecs,
                        remainingSeconds = nextSecs,
                        targetEndTimeMillis = 0L,
                        toastMessage = "Switched to ${nextMode.title}"
                    )
                }
            }
        }

        fun skipSession(context: Context? = null) {
            skipBreak(context)
        }

        fun selectMode(context: Context, mode: TimerMode) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SELECT_MODE
                putExtra(EXTRA_MODE, mode.name)
            }
            startServiceCompat(context, intent)
        }

        fun setDurations(context: Context, focus: Int, shortBreak: Int, longBreak: Int) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SET_DURATIONS
                putExtra(EXTRA_FOCUS_MINUTES, focus)
                putExtra(EXTRA_SHORT_BREAK_MINUTES, shortBreak)
                putExtra(EXTRA_LONG_BREAK_MINUTES, longBreak)
            }
            startServiceCompat(context, intent)
        }

        fun setStrictFocus(context: Context, enabled: Boolean) {
            _timerStateFlow.update { it.copy(isStrictFocus = enabled) }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SET_STRICT_FOCUS
                putExtra(EXTRA_STRICT_FOCUS, enabled)
            }
            startServiceCompat(context, intent)
        }

        fun requestSmartBreak(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_REQUEST_SMART_BREAK
            }
            startServiceCompat(context, intent)
        }

        fun startMidSessionBreak(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_MID_BREAK
            }
            startServiceCompat(context, intent)
        }

        fun skipMidSessionBreak(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SKIP_MID_BREAK
            }
            startServiceCompat(context, intent)
        }

        fun setSmartMidBreaksEnabled(context: Context, enabled: Boolean) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SET_SMART_MID_BREAKS
                putExtra(EXTRA_SMART_MID_BREAKS, enabled)
            }
            startServiceCompat(context, intent)
        }

        fun setSelectedActivity(context: Context, activity: String) {
            val clean = activity.trim().ifBlank { "Study / Exam Prep" }
            _timerStateFlow.update { it.copy(selectedActivity = clean) }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SET_ACTIVITY
                putExtra(EXTRA_ACTIVITY, clean)
            }
            startServiceCompat(context, intent)
        }

        fun clearTreeCelebration() {
            _timerStateFlow.update { it.copy(lastTreeCelebration = null) }
        }

        private fun startServiceCompat(context: Context, intent: Intent) {
            try {
                if (intent.action == ACTION_START || intent.action == ACTION_RESUME) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } else {
                    try {
                        context.startService(intent)
                    } catch (_: Exception) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(intent)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)
    private var tickerJob: Job? = null
    private val repository = ProductivityRepository()
    private var isForegroundActive = false
    private var lastDistractionLogTime = 0L

    override fun onCreate() {
        super.onCreate()
        ProductivityRepository.init(applicationContext)
        createNotificationChannels()
        serviceScope.launch(Dispatchers.IO) {
            try {
                val manager = SessionManager.getInstance(applicationContext)
                val session = manager.userSessionFlow.first()
                val smartEnabled = manager.smartMidBreaksEnabledFlow.first()
                _timerStateFlow.update { current ->
                    current.copy(
                        activeUserId = if (session.userId != null && session.userId > 0) session.userId else current.activeUserId,
                        smartMidBreaksEnabled = smartEnabled
                    )
                }
            } catch (e: Exception) {
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_STICKY

        val userId = intent.getIntExtra(EXTRA_USER_ID, _timerStateFlow.value.activeUserId)
        if (userId > 0 && userId != _timerStateFlow.value.activeUserId) {
            _timerStateFlow.update { it.copy(activeUserId = userId) }
        }

        val extraActivity = intent.getStringExtra(EXTRA_ACTIVITY)?.trim()
        if (!extraActivity.isNullOrBlank()) {
            _timerStateFlow.update { it.copy(selectedActivity = extraActivity) }
        }

        when (action) {
            ACTION_START -> handleStart()
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_RESET -> handleReset()
            ACTION_SKIP, ACTION_SKIP_BREAK -> handleSkip()
            ACTION_SELECT_MODE -> {
                val modeName = intent.getStringExtra(EXTRA_MODE)
                val mode = try {
                    TimerMode.valueOf(modeName ?: TimerMode.FOCUS.name)
                } catch (e: Exception) {
                    TimerMode.FOCUS
                }
                handleSelectMode(mode)
            }
            ACTION_SET_DURATIONS -> {
                val focus = intent.getIntExtra(EXTRA_FOCUS_MINUTES, 25)
                val shortBreak = intent.getIntExtra(EXTRA_SHORT_BREAK_MINUTES, 5)
                val longBreak = intent.getIntExtra(EXTRA_LONG_BREAK_MINUTES, 15)
                handleSetDurations(focus, shortBreak, longBreak)
            }
            ACTION_SET_STRICT_FOCUS -> {
                val enabled = intent.getBooleanExtra(EXTRA_STRICT_FOCUS, false)
                _timerStateFlow.update { it.copy(isStrictFocus = enabled) }
            }
            ACTION_STOP_SERVICE -> handleStopService()
            ACTION_REQUEST_SMART_BREAK -> handleRequestSmartBreak()
            ACTION_START_MID_BREAK -> handleStartMidSessionBreak()
            ACTION_SKIP_MID_BREAK -> handleSkipMidSessionBreak()
            ACTION_SET_SMART_MID_BREAKS -> {
                val enabled = intent.getBooleanExtra(EXTRA_SMART_MID_BREAKS, true)
                _timerStateFlow.update {
                    it.copy(
                        smartMidBreaksEnabled = enabled,
                        smartBreakPromptVisible = if (!enabled) false else it.smartBreakPromptVisible
                    )
                }
            }
            ACTION_SET_ACTIVITY -> {
                val act = intent.getStringExtra(EXTRA_ACTIVITY)?.trim()
                if (!act.isNullOrBlank()) {
                    _timerStateFlow.update { it.copy(selectedActivity = act) }
                }
            }
        }

        return START_STICKY
    }

    private fun handleStart() {
        var state = _timerStateFlow.value
        val isFreshStart = !state.isPaused || state.remainingSeconds <= 0 || state.remainingSeconds == state.totalSeconds
        if (isFreshStart) {
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation = false
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolationFlow.value = false
            com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason = ""
        }
        if (state.remainingSeconds <= 0) {
            val secs = state.getDurationMinutes() * 60
            _timerStateFlow.update { it.copy(totalSeconds = secs, remainingSeconds = secs) }
            state = _timerStateFlow.value
        }

        val targetEnd = SystemClock.elapsedRealtime() + (state.remainingSeconds * 1000L)
        _timerStateFlow.update {
            it.copy(
                isRunning = true,
                isPaused = false,
                isBreak = state.currentMode != TimerMode.FOCUS,
                targetEndTimeMillis = targetEnd,
                elapsedFocusSeconds = if (isFreshStart) 0 else it.elapsedFocusSeconds,
                lastTriggeredBreakMarkSeconds = if (isFreshStart) -1 else it.lastTriggeredBreakMarkSeconds,
                deepCycleCount = if (isFreshStart) 0 else it.deepCycleCount,
                smartBreakPromptVisible = if (isFreshStart) false else it.smartBreakPromptVisible,
                toastMessage = null
            )
        }

        startForegroundWithNotification()
        startTickerLoop()
    }

    private fun handleResume() {
        val state = _timerStateFlow.value
        if (state.remainingSeconds <= 0) {
            val secs = state.getDurationMinutes() * 60
            _timerStateFlow.update { it.copy(totalSeconds = secs, remainingSeconds = secs) }
        }

        val targetEnd = SystemClock.elapsedRealtime() + (_timerStateFlow.value.remainingSeconds * 1000L)
        _timerStateFlow.update {
            it.copy(
                isRunning = true,
                isPaused = false,
                isBreak = _timerStateFlow.value.currentMode != TimerMode.FOCUS,
                targetEndTimeMillis = targetEnd,
                toastMessage = null
            )
        }

        startForegroundWithNotification()
        startTickerLoop()
    }

    private fun handlePause() {
        tickerJob?.cancel()
        _timerStateFlow.update { it.copy(isRunning = false, isPaused = true) }
        updateOngoingNotification()
    }

    private fun handleReset() {
        tickerJob?.cancel()
        val current = _timerStateFlow.value
        val elapsedSeconds = current.totalSeconds - current.remainingSeconds
        val elapsedMinutes = elapsedSeconds / 60

        if (current.currentMode == TimerMode.FOCUS && elapsedMinutes >= 1) {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val now = Date()
            val endTime = sdf.format(now)
            val cal = Calendar.getInstance().apply {
                time = now
                add(Calendar.MINUTE, -elapsedMinutes)
            }
            val startTime = sdf.format(cal.time)
            val sessionUuid = java.util.UUID.randomUUID().toString()
            val activityLabel = current.selectedActivity.ifBlank { "Study / Exam Prep" }
            val clientDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)

            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation = false
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolationFlow.value = false
            com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason = ""
            com.simats.focusflow.data.session.FocusStatsStore.recordActivitySession(
                context = applicationContext,
                activityType = activityLabel,
                durationMinutes = elapsedMinutes,
                status = "incomplete",
                timestampMillis = now.time,
                sessionUuid = sessionUuid,
                platformSource = "Android",
                statusReason = "Ended early before completion"
            )

            serviceScope.launch {
                repository.logSession(
                    userId = current.activeUserId,
                    durationMinutes = elapsedMinutes,
                    sessionType = "pomodoro",
                    durationSeconds = elapsedSeconds,
                    startTime = startTime,
                    endTime = endTime,
                    tag = activityLabel,
                    activityType = activityLabel,
                    platformSource = "Android",
                    statusReason = "Ended early before completion",
                    clientDate = clientDate,
                    status = "incomplete",
                    sessionUuid = sessionUuid
                )
            }
        }

        val secs = current.getDurationMinutes() * 60
        _timerStateFlow.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                isBreak = false,
                isStrictFocus = false,
                isMidSessionBreakActive = false,
                pausedFocusRemainingSeconds = 0,
                pausedFocusTotalSeconds = 0,
                pausedStrictFocus = false,
                smartBreakPromptVisible = false,
                smartBreakSuggestion = null,
                elapsedFocusSeconds = 0,
                lastTriggeredBreakMarkSeconds = -1,
                deepCycleCount = 0,
                totalSeconds = secs,
                remainingSeconds = secs,
                targetEndTimeMillis = 0L,
                toastMessage = "Timer reset to ${current.getDurationMinutes()}m"
            )
        }
        dismissOngoingNotificationAndStop()
    }

    private fun handleSkip() {
        tickerJob?.cancel()
        val current = _timerStateFlow.value
        if (current.isMidSessionBreakActive) {
            val resumeSecs = if (current.pausedFocusRemainingSeconds > 0) current.pausedFocusRemainingSeconds else current.focusMinutes * 60
            val resumeTotal = if (current.pausedFocusTotalSeconds > 0) current.pausedFocusTotalSeconds else current.focusMinutes * 60
            val targetEnd = SystemClock.elapsedRealtime() + (resumeSecs * 1000L)
            _timerStateFlow.update {
                it.copy(
                    currentMode = TimerMode.FOCUS,
                    isBreak = false,
                    isRunning = true,
                    isPaused = false,
                    isStrictFocus = current.isStrictFocus || current.pausedStrictFocus,
                    isMidSessionBreakActive = false,
                    pausedStrictFocus = false,
                    totalSeconds = resumeTotal,
                    remainingSeconds = resumeSecs,
                    pausedFocusRemainingSeconds = 0,
                    pausedFocusTotalSeconds = 0,
                    targetEndTimeMillis = targetEnd,
                    toastMessage = "Micro-break ended. Focus resumed."
                )
            }
            startTickerLoop()
            updateOngoingNotification()
            return
        }
        val isCurrentBreak = current.currentMode != TimerMode.FOCUS
        val nextMode = if (isCurrentBreak) {
            TimerMode.FOCUS
        } else {
            if ((current.completedSessions + 1) % 4 == 0) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
        }
        val nextSecs = current.getDurationMinutes(nextMode) * 60
        _timerStateFlow.update {
            it.copy(
                currentMode = nextMode,
                isBreak = nextMode != TimerMode.FOCUS,
                isRunning = false,
                isPaused = false,
                isStrictFocus = false,
                isMidSessionBreakActive = false,
                pausedFocusRemainingSeconds = 0,
                pausedFocusTotalSeconds = 0,
                pausedStrictFocus = false,
                smartBreakPromptVisible = false,
                smartBreakSuggestion = null,
                elapsedFocusSeconds = 0,
                lastTriggeredBreakMarkSeconds = -1,
                deepCycleCount = 0,
                totalSeconds = nextSecs,
                remainingSeconds = nextSecs,
                targetEndTimeMillis = 0L,
                toastMessage = "Switched to ${nextMode.title}"
            )
        }
        dismissOngoingNotificationAndStop()
    }

    private fun handleSelectMode(mode: TimerMode) {
        tickerJob?.cancel()
        val secs = _timerStateFlow.value.getDurationMinutes(mode) * 60
        _timerStateFlow.update {
            it.copy(
                currentMode = mode,
                isBreak = mode != TimerMode.FOCUS,
                isRunning = false,
                isPaused = false,
                isStrictFocus = false,
                isMidSessionBreakActive = false,
                pausedFocusRemainingSeconds = 0,
                pausedFocusTotalSeconds = 0,
                pausedStrictFocus = false,
                smartBreakPromptVisible = false,
                smartBreakSuggestion = null,
                elapsedFocusSeconds = 0,
                lastTriggeredBreakMarkSeconds = -1,
                deepCycleCount = 0,
                totalSeconds = secs,
                remainingSeconds = secs,
                targetEndTimeMillis = 0L,
                toastMessage = null
            )
        }
        if (isForegroundActive) {
            dismissOngoingNotificationAndStop()
        }
    }

    private fun handleSetDurations(focus: Int, shortBreak: Int, longBreak: Int) {
        val f = focus.coerceIn(1, 720)
        val sb = shortBreak.coerceIn(1, 60)
        val lb = longBreak.coerceIn(1, 90)

        tickerJob?.cancel()
        _timerStateFlow.update { current ->
            val activeMins = when (current.currentMode) {
                TimerMode.FOCUS -> f
                TimerMode.SHORT_BREAK -> sb
                TimerMode.LONG_BREAK -> lb
            }
            val secs = activeMins * 60
            current.copy(
                focusMinutes = f,
                shortBreakMinutes = sb,
                longBreakMinutes = lb,
                totalSeconds = secs,
                remainingSeconds = secs,
                isRunning = false,
                isPaused = false,
                isBreak = current.currentMode != TimerMode.FOCUS,
                isMidSessionBreakActive = false,
                pausedFocusRemainingSeconds = 0,
                pausedFocusTotalSeconds = 0,
                pausedStrictFocus = false,
                smartBreakPromptVisible = false,
                smartBreakSuggestion = null,
                elapsedFocusSeconds = 0,
                lastTriggeredBreakMarkSeconds = -1,
                deepCycleCount = 0,
                toastMessage = "Durations saved: $f min focus / $sb min break"
            )
        }
        if (isForegroundActive) {
            dismissOngoingNotificationAndStop()
        }
    }

    private fun handleStopService() {
        _timerStateFlow.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                isBreak = false,
                isStrictFocus = false
            )
        }
        dismissOngoingNotificationAndStop()
    }

    private fun dismissOngoingNotificationAndStop() {
        tickerJob?.cancel()
        try {
            if (isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                isForegroundActive = false
            }
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID)
            stopSelf()
        } catch (_: Exception) {}
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive && _timerStateFlow.value.isRunning) {
                val now = SystemClock.elapsedRealtime()
                val target = _timerStateFlow.value.targetEndTimeMillis
                val remainingSecs = max(0, ((target - now + 500) / 1000).toInt())

                _timerStateFlow.update { it.copy(remainingSeconds = remainingSecs) }
                updateOngoingNotification()

                val activeStrictState = _timerStateFlow.value
                if (activeStrictState.isStrictFocus && (activeStrictState.currentMode == TimerMode.FOCUS || activeStrictState.isMidSessionBreakActive)) {
                    checkStrictFocusForegroundApp()
                }

                val st = _timerStateFlow.value
                if (st.currentMode == TimerMode.FOCUS && !st.isMidSessionBreakActive) {
                    val elapsedSecs = (st.totalSeconds - remainingSecs).coerceAtLeast(0)
                    if (elapsedSecs != st.elapsedFocusSeconds) {
                        _timerStateFlow.update { it.copy(elapsedFocusSeconds = elapsedSecs) }
                    }
                    if (st.smartMidBreaksEnabled && !st.smartBreakPromptVisible) {
                        val markToTrigger = SmartBreakManager.nextBreakMarkSeconds(
                            totalFocusMinutes = st.focusMinutes,
                            elapsedFocusSeconds = elapsedSecs,
                            lastTriggeredMarkSeconds = st.lastTriggeredBreakMarkSeconds,
                            remainingFocusSeconds = remainingSecs
                        )
                        if (markToTrigger != null) {
                            triggerMidSessionBreakSuggestion(markToTrigger)
                        }
                    }
                }

                if (remainingSecs <= 0) {
                    onTimerFinished()
                    break
                }
                delay(1000)
            }
        }
    }

    private fun checkStrictFocusForegroundApp() {
        val fgPkg = com.simats.focusflow.utils.UsageStatsHelper.getForegroundPackageName(applicationContext) ?: return
        if (com.simats.focusflow.utils.UsageStatsHelper.isBlockedDistractingApp(applicationContext, fgPkg)) {
            val appLabel = com.simats.focusflow.utils.UsageStatsHelper.getAppLabel(applicationContext, fgPkg)
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation = true
            com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason = "Blocked app opened: $appLabel"
            val currentTimestamp = System.currentTimeMillis()
            if (currentTimestamp - lastDistractionLogTime > 15000L) {
                lastDistractionLogTime = currentTimestamp
                val activeUid = _timerStateFlow.value.activeUserId
                val cat = com.simats.focusflow.utils.UsageStatsHelper.categorizePackage(fgPkg, appLabel, applicationContext)
                serviceScope.launch {
                    repository.logDistraction(
                        userId = activeUid,
                        reason = "Opened $appLabel during strict focus",
                        category = cat,
                        durationSeconds = 0
                    )
                }
            }
        }
    }

    private fun onTimerFinished() {
        triggerCompletionAlert()

        val current = _timerStateFlow.value
        val completedMode = current.currentMode
        val sessionDuration = current.getDurationMinutes(completedMode)

        if (completedMode == TimerMode.FOCUS) {
            val newCompletedCount = current.completedSessions + 1
            val nextMode = if (newCompletedCount % 4 == 0) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
            val nextSecs = current.getDurationMinutes(nextMode) * 60

            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val now = Date()
            val endTime = sdf.format(now)
            val cal = Calendar.getInstance()
            cal.time = now
            cal.add(Calendar.MINUTE, -sessionDuration)
            val startTime = sdf.format(cal.time)

            val targetEnd = SystemClock.elapsedRealtime() + (nextSecs * 1000L)
            _timerStateFlow.update {
                it.copy(
                    isRunning = true,
                    isPaused = false,
                    isBreak = true,
                    isStrictFocus = false,
                    pausedStrictFocus = false,
                    smartBreakPromptVisible = false,
                    smartBreakSuggestion = null,
                    elapsedFocusSeconds = 0,
                    lastTriggeredBreakMarkSeconds = -1,
                    deepCycleCount = 0,
                    completedSessions = newCompletedCount,
                    currentMode = nextMode,
                    totalSeconds = nextSecs,
                    remainingSeconds = nextSecs,
                    targetEndTimeMillis = targetEnd,
                    toastMessage = "Focus completed! Break started automatically."
                )
            }
            startTickerLoop()
            updateOngoingNotification()

            val rawViolation = com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation
            val rawReason = com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason
            android.util.Log.d("FLOW_SCORE", "onTimerFinished pre-check: hasSessionViolation=$rawViolation, isStrictFocus=${current.isStrictFocus}, duration=$sessionDuration")
            val isDisqualified = current.isStrictFocus && rawViolation
            val effectiveReason = if (isDisqualified) rawReason.ifBlank { "Blocked app opened" } else ""
            com.simats.focusflow.ui.viewmodel.TimerViewModel.hasSessionViolation = false
            com.simats.focusflow.ui.viewmodel.TimerViewModel.sessionViolationReason = ""
            val sessionStatus = if (isDisqualified) "incomplete" else "completed"
            android.util.Log.d("FLOW_SCORE", "onTimerFinished post-check: isDisqualified=$isDisqualified, status=$sessionStatus")

            val sessionUuid = java.util.UUID.randomUUID().toString()
            val activityLabel = current.selectedActivity.ifBlank { "Study / Exam Prep" }
            val clientDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
            val computedTreeType = com.simats.focusflow.data.session.FocusStatsStore.treeTypeForDuration(sessionDuration)

            com.simats.focusflow.data.session.FocusStatsStore.recordActivitySession(
                context = applicationContext,
                activityType = activityLabel,
                durationMinutes = sessionDuration,
                status = sessionStatus,
                timestampMillis = now.time,
                sessionUuid = sessionUuid,
                platformSource = "Android",
                statusReason = effectiveReason,
                treeType = computedTreeType,
                clientDate = clientDate
            )

            if (!isDisqualified) {
                com.simats.focusflow.data.session.FocusStatsStore.recordCleanFocusSession(applicationContext)
            }

            _timerStateFlow.update {
                it.copy(
                    lastTreeCelebration = TreeCelebrationEvent(
                        id = now.time,
                        durationMinutes = sessionDuration,
                        isDisqualified = isDisqualified
                    )
                )
            }

            serviceScope.launch {
                repository.logSession(
                    userId = current.activeUserId,
                    durationMinutes = sessionDuration,
                    sessionType = "pomodoro",
                    durationSeconds = sessionDuration * 60,
                    startTime = startTime,
                    endTime = endTime,
                    tag = activityLabel,
                    activityType = activityLabel,
                    platformSource = "Android",
                    statusReason = effectiveReason.ifBlank { null },
                    clientDate = clientDate,
                    status = sessionStatus,
                    sessionUuid = sessionUuid,
                    treeType = computedTreeType
                )
                com.simats.focusflow.data.repository.StreakRepository.invalidateCache()
                val serverRes = com.simats.focusflow.data.repository.StreakRepository.getInstance().getStreaks(current.activeUserId)
                serverRes.getOrNull()?.let { serverData ->
                    android.util.Log.d("FLOW_SCORE", "API response: consistencyScore=${serverData.consistencyScore}, currentStreak=${serverData.currentStreak}")
                    com.simats.focusflow.data.session.FocusStatsStore.reconcileFromServer(applicationContext, serverData)
                }
            }
        } else if (current.isMidSessionBreakActive) {
            val resumeSecs = if (current.pausedFocusRemainingSeconds > 0) current.pausedFocusRemainingSeconds else current.focusMinutes * 60
            val resumeTotal = if (current.pausedFocusTotalSeconds > 0) current.pausedFocusTotalSeconds else current.focusMinutes * 60
            val targetEnd = SystemClock.elapsedRealtime() + (resumeSecs * 1000L)
            _timerStateFlow.update {
                it.copy(
                    isRunning = true,
                    isPaused = false,
                    isBreak = false,
                    isStrictFocus = current.isStrictFocus || current.pausedStrictFocus,
                    pausedStrictFocus = false,
                    isMidSessionBreakActive = false,
                    currentMode = TimerMode.FOCUS,
                    totalSeconds = resumeTotal,
                    remainingSeconds = resumeSecs,
                    pausedFocusRemainingSeconds = 0,
                    pausedFocusTotalSeconds = 0,
                    targetEndTimeMillis = targetEnd,
                    toastMessage = "Break over! Back to Flow."
                )
            }
            fireHighPriorityBreakNotification(
                title = "Break over! Back to Flow",
                body = "Your mid-session break finished. Resuming your focus timer cleanly."
            )
            startTickerLoop()
            updateOngoingNotification()
        } else {
            val nextSecs = current.focusMinutes * 60
            _timerStateFlow.update {
                it.copy(
                    isRunning = false,
                    isPaused = false,
                    isBreak = false,
                    isStrictFocus = false,
                    currentMode = TimerMode.FOCUS,
                    totalSeconds = nextSecs,
                    remainingSeconds = nextSecs,
                    targetEndTimeMillis = 0L,
                    toastMessage = "Break completed. Ready to focus again?"
                )
            }
            dismissOngoingNotificationAndStop()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        tickerJob?.cancel()
        serviceJob.cancel()
        try {
            if (isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                isForegroundActive = false
            }
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val runningChannel = NotificationChannel(
                RUNNING_CHANNEL_ID,
                "Focus Timer Running",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows ongoing focus timer countdown"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }

            val completeChannel = NotificationChannel(
                COMPLETE_CHANNEL_ID,
                "Focus Timer Completed",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when a focus or break session finishes"
                enableVibration(true)
            }

            manager.createNotificationChannel(runningChannel)
            manager.createNotificationChannel(completeChannel)
        }
    }

    private fun handleRequestSmartBreak() {
        val st = _timerStateFlow.value
        if (st.currentMode != TimerMode.FOCUS || st.isMidSessionBreakActive) return
        val elapsedSecs = (st.totalSeconds - st.remainingSeconds).coerceAtLeast(0)
        val markSecs = if (elapsedSecs >= SmartBreakManager.SECOND_MARK_SECONDS) {
            elapsedSecs
        } else {
            SmartBreakManager.FIRST_MARK_SECONDS
        }
        triggerMidSessionBreakSuggestion(markSecs)
    }

    private fun triggerMidSessionBreakSuggestion(markSeconds: Int) {
        val current = _timerStateFlow.value
        val nextCycle = if (markSeconds >= SmartBreakManager.SECOND_MARK_SECONDS) {
            current.deepCycleCount + 1
        } else {
            current.deepCycleCount
        }
        val prompt = SmartBreakManager.buildPromptForMark(
            markSeconds = markSeconds,
            cycleIndex = (nextCycle - 1).coerceAtLeast(0)
        )
        _timerStateFlow.update {
            it.copy(
                smartBreakPromptVisible = true,
                smartBreakCategory = prompt.category,
                smartBreakTitle = prompt.title,
                smartBreakSuggestion = prompt.message,
                smartBreakReason = prompt.reason,
                smartBreakDurationMinutes = prompt.durationMinutes,
                lastTriggeredBreakMarkSeconds = markSeconds,
                deepCycleCount = nextCycle
            )
        }
        fireHighPriorityBreakNotification(
            title = "${prompt.title} (${prompt.durationMinutes}m)",
            body = prompt.message
        )
    }

    private fun handleStartMidSessionBreak() {
        val st = _timerStateFlow.value
        if (st.isMidSessionBreakActive) return
        val breakMinutes = SmartBreakManager.MICRO_BREAK_MINUTES
        val breakSecs = breakMinutes * 60
        val targetEnd = SystemClock.elapsedRealtime() + (breakSecs * 1000L)
        _timerStateFlow.update {
            it.copy(
                isRunning = true,
                isPaused = false,
                isBreak = true,
                isStrictFocus = st.isStrictFocus,
                pausedStrictFocus = st.isStrictFocus,
                isMidSessionBreakActive = true,
                smartBreakPromptVisible = false,
                pausedFocusRemainingSeconds = st.remainingSeconds,
                pausedFocusTotalSeconds = st.totalSeconds,
                currentMode = TimerMode.SHORT_BREAK,
                totalSeconds = breakSecs,
                remainingSeconds = breakSecs,
                targetEndTimeMillis = targetEnd,
                toastMessage = "Micro-break started (${breakMinutes}m)"
            )
        }
        startForegroundWithNotification()
        startTickerLoop()
    }

    private fun handleSkipMidSessionBreak() {
        _timerStateFlow.update {
            it.copy(
                smartBreakPromptVisible = false,
                smartBreakSuggestion = null
            )
        }
    }

    private fun fireHighPriorityBreakNotification(title: String, body: String) {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("navigate_to", "focus_timer")
                putExtra("route", "timer")
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                4,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, COMPLETE_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setSmallIcon(R.drawable.ic_notification_flow)
                .setColor(0xFF8B5CF6.toInt())
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .build()
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(MID_BREAK_NOTIFICATION_ID, notification)
        } catch (_: Exception) {}
    }

    private fun startForegroundWithNotification() {
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } catch (e: Exception) {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForegroundActive = true
    }

    private fun updateOngoingNotification() {
        if (!isForegroundActive) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildOngoingNotification())
    }

    private fun buildOngoingNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "focus_timer")
            putExtra("route", "timer")
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val state = _timerStateFlow.value
        val title = "${state.currentMode.title}: ${state.formattedTime}"
        val contentText = if (state.isRunning) "Session in progress" else "Paused"

        val toggleActionIntent = Intent(this, FocusTimerService::class.java).apply {
            action = if (state.isRunning) ACTION_PAUSE else ACTION_RESUME
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleTitle = if (state.isRunning) "Pause" else "Resume"

        val resetActionIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_RESET
        }
        val resetPendingIntent = PendingIntent.getService(
            this,
            2,
            resetActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipActionIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_SKIP
        }
        val skipPendingIntent = PendingIntent.getService(
            this,
            3,
            skipActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, RUNNING_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_flow)
            .setLargeIcon(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888))
            .setColor(0xFF8B5CF6.toInt())
            .setContentIntent(pendingIntent)
            .setOngoing(state.isRunning)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, toggleTitle, togglePendingIntent)
            .addAction(0, "Reset", resetPendingIntent)
            .addAction(0, "Skip", skipPendingIntent)
            .build()
    }

    private fun triggerCompletionAlert() {
        val state = _timerStateFlow.value
        val completedTitle = "${state.currentMode.title} Completed!"
        val completedText = if (state.currentMode == TimerMode.FOCUS) {
            "Great work! Time for a break."
        } else {
            "Break finished! Ready to focus?"
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "focus_timer")
            putExtra("route", "timer")
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, COMPLETE_CHANNEL_ID)
            .setContentTitle(completedTitle)
            .setContentText(completedText)
            .setSmallIcon(R.drawable.ic_notification_flow)
            .setColor(0xFF8B5CF6.toInt())
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(COMPLETE_NOTIFICATION_ID, notification)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(500L)
            }
        } catch (e: Exception) {
        }
    }
}