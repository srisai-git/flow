package com.simats.focusflow.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simats.focusflow.data.local.FocusSessionDatabase
import com.simats.focusflow.data.models.ProfileData
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.repository.ProfileRepository
import com.simats.focusflow.data.repository.StreakRepository
import com.simats.focusflow.data.session.SessionManager
import com.simats.focusflow.utils.ProfileImageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class ProfileUiState(
    val isLoading: Boolean = false,
    val profile: ProfileData = ProfileData(),
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val showResetDialog: Boolean = false,
    val themeMode: String = "light"
)

class ProfileViewModel(
    private val repository: ProfileRepository = ProfileRepository(),
    private var sessionManager: SessionManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(isLoading = true))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var currentUserId: Int = 1
    private var appContext: Context? = null
    private var themeModeJob: Job? = null
    private var avatarPathJob: Job? = null
    private var userSessionJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            FocusSessionDatabase.sessionTableChangedFlow.collect {
                refreshLocalStats()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            FocusSessionDatabase.taskTableChangedFlow.collect {
                refreshLocalStats()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            ProductivityRepository.habitTableChangedFlow.collect {
                refreshLocalStats()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            ProductivityRepository.sessionLoggedEventFlow.collect {
                refreshLocalStats()
            }
        }
    }

    private fun refreshLocalStats() {
        val ctx = appContext ?: return
        viewModelScope.launch(Dispatchers.IO) {
            StreakRepository.invalidateCache()
            val localTotalMins = try {
                FocusSessionDatabase.getInstance(ctx).getTotalFocusMinutes(currentUserId)
            } catch (_: Exception) { 0 }

            val localCompletedTasks = try {
                FocusSessionDatabase.getInstance(ctx).getCompletedTasksCount(currentUserId)
            } catch (_: Exception) { 0 }

            val streakData = StreakRepository.getInstance().getStreaks(currentUserId).getOrNull()
            if (streakData != null) {
                com.simats.focusflow.data.session.FocusStatsStore.reconcileFromServer(ctx, streakData)
            }
            val effectiveStreak = streakData?.currentStreak ?: 0
            withContext(Dispatchers.Main) {
                _uiState.update { current ->
                    val effectiveMins = maxOf(current.profile.totalFocusMinutes, localTotalMins)
                    val effectiveHours = effectiveMins / 60.0f
                    val finalStreak = if (streakData != null) effectiveStreak else current.profile.currentStreak
                    val finalTasks = maxOf(current.profile.completedTasksCount, localCompletedTasks)
                    current.copy(
                        profile = current.profile.copy(
                            totalFocusMinutes = effectiveMins,
                            totalFocusHours = effectiveHours,
                            currentStreak = finalStreak,
                            completedTasksCount = finalTasks
                        )
                    )
                }
            }
        }
    }

    fun initSessionManager(context: Context, manager: SessionManager) {
        this.appContext = context.applicationContext
        initSessionManager(manager)
    }

    fun initSessionManager(manager: SessionManager) {
        this.sessionManager = manager
        themeModeJob?.cancel()
        avatarPathJob?.cancel()
        userSessionJob?.cancel()

        themeModeJob = viewModelScope.launch(Dispatchers.IO) {
            manager.themeModeFlow.collect { mode ->
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(themeMode = mode) }
                }
            }
        }
        avatarPathJob = viewModelScope.launch(Dispatchers.IO) {
            manager.userAvatarPath.collect { path ->
                if (!path.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        _uiState.update { current ->
                            current.copy(profile = current.profile.copy(avatar = path))
                        }
                    }
                }
            }
        }
        userSessionJob = viewModelScope.launch(Dispatchers.IO) {
            manager.userSessionFlow.collect { session ->
                if (session.userId != null && session.userId > 0) {
                    currentUserId = session.userId
                }
                val av = ProfileImageManager.normalizeAvatarUrl(session.userAvatarUri ?: session.userAvatar ?: "")
                val uid = session.userId ?: currentUserId
                withContext(Dispatchers.Main) {
                    _uiState.update { current ->
                        current.copy(
                            profile = current.profile.copy(
                                id = uid,
                                name = session.userName?.takeIf { it.isNotBlank() } ?: current.profile.name,
                                email = session.userEmail?.takeIf { it.isNotBlank() } ?: current.profile.email,
                                bio = session.userBio ?: current.profile.bio,
                                avatar = if (av.isNotBlank()) av else current.profile.avatar
                            )
                        )
                    }
                }
            }
        }
        loadProfile()
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            sessionManager?.setThemeMode(mode)
            withContext(Dispatchers.Main) {
                _uiState.update { 
                    it.copy(
                        themeMode = mode, 
                        successMessage = if (mode == "light") "Clean Light theme activated." else "Default Dark theme activated."
                    ) 
                }
            }
        }
    }

    fun loadProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            var sName: String? = null
            var sEmail: String? = null
            var sAvatar: String? = null
            var sBio: String? = null
            var localGoalMinutes = 0
            var localIntervalMinutes = 0

            try {
                sessionManager?.let { sm ->
                    val session = sm.userSessionFlow.first()
                    if (session.userId != null && session.userId > 0) {
                        currentUserId = session.userId
                    }
                    sName = session.userName
                    sEmail = session.userEmail
                    sAvatar = ProfileImageManager.normalizeAvatarUrl(session.userAvatarUri ?: session.userAvatar ?: "")
                    sBio = session.userBio
                    localGoalMinutes = sm.dailyFocusGoalMinutesFlow.first()
                    localIntervalMinutes = sm.preferredFocusDurationFlow.first()
                }
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Failed to read user session: ${e.message}")
            }

            val localTotalMinutes = appContext?.let { ctx ->
                try {
                    FocusSessionDatabase.getInstance(ctx).getTotalFocusMinutes(currentUserId)
                } catch (e: Exception) {
                    android.util.Log.e("ProfileViewModel", "Failed to get local focus minutes: ${e.message}")
                    0
                }
            } ?: 0

            val result = try {
                repository.getProfile(currentUserId)
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Failed to fetch profile: ${e.message}")
                Result.failure(e)
            }

            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { data ->
                        val normalizedRemoteAvatar = ProfileImageManager.normalizeAvatarUrl(data.avatar)
                        appContext?.let { ctx ->
                            if (normalizedRemoteAvatar.isNotBlank() && !normalizedRemoteAvatar.startsWith("avatar:") && (normalizedRemoteAvatar.startsWith("http") || normalizedRemoteAvatar.startsWith("data:"))) {
                                if (!ProfileImageManager.isAvatarCachedForUrl(ctx, currentUserId, normalizedRemoteAvatar)) {
                                    viewModelScope.launch(Dispatchers.IO) {
                                        val cached = ProfileImageManager.cacheRemoteAvatarToInternalStorage(ctx, normalizedRemoteAvatar, currentUserId)
                                        if (cached != null) {
                                            sessionManager?.saveAvatarPath(cached, currentUserId)
                                        }
                                    }
                                }
                            }
                        }

                        val localPath = appContext?.let { ProfileImageManager.getAvatarPathIfExists(it, currentUserId) }
                        val effectiveAvatar = when {
                            !sAvatar.isNullOrBlank() -> sAvatar ?: ""
                            normalizedRemoteAvatar.isNotBlank() -> {
                                sessionManager?.saveAvatarPath(normalizedRemoteAvatar, currentUserId)
                                normalizedRemoteAvatar
                            }
                            !localPath.isNullOrBlank() -> localPath ?: ""
                            else -> ""
                        }

                        val effectiveMinutes = maxOf(data.totalFocusMinutes, localTotalMinutes)
                        val effectiveHours = effectiveMinutes / 60.0f
                        val streakData = StreakRepository.getInstance().getStreaks(currentUserId).getOrNull()
                        if (streakData != null) {
                            appContext?.let { ctx ->
                                com.simats.focusflow.data.session.FocusStatsStore.reconcileFromServer(ctx, streakData)
                            }
                        }
                        val effectiveStreak = streakData?.currentStreak ?: data.currentStreak
                        val localTasksCount = appContext?.let { FocusSessionDatabase.getInstance(it).getCompletedTasksCount(currentUserId) } ?: 0
                        val effectiveTasks = maxOf(data.completedTasksCount, localTasksCount)

                        val finalData = data.copy(
                            name = sName?.takeIf { it.isNotBlank() } ?: data.name,
                            email = sEmail?.takeIf { it.isNotBlank() } ?: data.email,
                            avatar = effectiveAvatar,
                            bio = sBio?.takeIf { it.isNotBlank() } ?: data.bio,
                            dailyFocusGoalMinutes = if (localGoalMinutes > 0) localGoalMinutes else data.dailyFocusGoalMinutes,
                            preferredFocusDuration = if (localIntervalMinutes > 0) localIntervalMinutes else data.preferredFocusDuration,
                            totalFocusMinutes = effectiveMinutes,
                            totalFocusHours = effectiveHours,
                            currentStreak = effectiveStreak,
                            completedTasksCount = effectiveTasks
                        )
                        _uiState.update { it.copy(isLoading = false, profile = finalData) }
                    },
                    onFailure = { err ->
                        if (localTotalMinutes > 0) {
                            val effectiveHours = localTotalMinutes / 60.0f
                            _uiState.update { current ->
                                current.copy(
                                    isLoading = false,
                                    profile = current.profile.copy(
                                        totalFocusMinutes = localTotalMinutes,
                                        totalFocusHours = effectiveHours
                                    )
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isLoading = false, errorMessage = err.localizedMessage) }
                        }
                    }
                )
            }
        }
    }

    fun toggleReminders() {
        val updated = !_uiState.value.profile.remindersEnabled
        val updatedProfile = _uiState.value.profile.copy(remindersEnabled = updated)
        _uiState.update {
            it.copy(
                profile = updatedProfile,
                successMessage = if (updated) "Daily focus reminders enabled." else "Daily focus reminders turned off."
            )
        }
    }

    fun setResetDialogOpen(open: Boolean) {
        _uiState.update { it.copy(showResetDialog = open) }
    }

    fun resetStats() {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(showResetDialog = false, isLoading = true) }
            }
            appContext?.let { ctx ->
                try {
                    FocusSessionDatabase.getInstance(ctx).clearUserData(currentUserId)
                    com.simats.focusflow.data.session.FocusStatsStore.clear(ctx)
                } catch (_: Exception) {}
            }
            val result = repository.resetStats(currentUserId)
            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                profile = it.profile.copy(
                                    totalFocusHours = 0f,
                                    totalFocusMinutes = 0,
                                    completedTasksCount = 0,
                                    currentStreak = 0
                                ),
                                successMessage = "Focus history and stats reset successfully."
                            )
                        }
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(isLoading = false, errorMessage = err.localizedMessage) }
                    }
                )
            }
        }
    }

    fun updateFocusPreferences(dailyGoalHours: Int, focusBlockMinutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val totalMinutes = dailyGoalHours * 60
            sessionManager?.saveFocusGoalPreferences(totalMinutes, focusBlockMinutes)
            ProductivityRepository.invalidateDashboardCache()
            val currentProfile = _uiState.value.profile
            val updatedProfile = currentProfile.copy(
                dailyFocusGoalMinutes = totalMinutes,
                preferredFocusDuration = focusBlockMinutes
            )
            withContext(Dispatchers.Main) {
                _uiState.update { 
                    it.copy(
                        profile = updatedProfile,
                        successMessage = "Focus preferences saved: $dailyGoalHours hrs/day, ${focusBlockMinutes}m rhythm."
                    ) 
                }
            }
            repository.updatePreferences(
                userId = currentUserId,
                dailyFocusGoalMinutes = totalMinutes,
                preferredFocusDuration = focusBlockMinutes
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}
