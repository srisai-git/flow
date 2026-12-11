package com.simats.focusflow.data.repository

import android.annotation.SuppressLint
import android.util.Log
import com.simats.focusflow.data.api.FlowApiService
import com.simats.focusflow.data.api.RetrofitClient
import com.simats.focusflow.data.local.FocusSessionDatabase
import com.simats.focusflow.data.models.StreakData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class StreakRepository(
    private val apiService: FlowApiService = RetrofitClient.flowApiService
) {
    companion object {
        private const val TAG = "StreakRepository"

        @Volatile
        private var instance: StreakRepository? = null

        @Volatile
        private var cachedStreakData: StreakData? = null
        @Volatile
        private var cachedStreakTime = 0L
        @Volatile
        private var cachedStreakUserId = -1
        @Volatile
        private var cachedStreakDate = ""

        fun getInstance(): StreakRepository {
            return instance ?: synchronized(this) {
                instance ?: StreakRepository().also { instance = it }
            }
        }

        fun invalidateCache() {
            cachedStreakTime = 0L
            cachedStreakData = null
            cachedStreakUserId = -1
            cachedStreakDate = ""
        }
    }

    @SuppressLint("NewApi")
    suspend fun getStreaks(userId: Int): Result<StreakData> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val clientDate = LocalDate.now().toString()
        if (cachedStreakUserId == userId && cachedStreakDate == clientDate && now - cachedStreakTime < 5000L && cachedStreakData != null) {
            return@withContext Result.success(cachedStreakData!!)
        }
        try {
            Log.d(TAG, "Fetching streaks over network for userId: $userId, clientDate: $clientDate")
            val response = apiService.getStreaks(userId, clientDate)
            if (response.isSuccessful && response.body()?.status == "success") {
                val data = response.body()?.data ?: StreakData(userId = userId)
                cachedStreakData = data
                cachedStreakTime = now
                cachedStreakUserId = userId
                cachedStreakDate = clientDate
                Log.d(TAG, "Streaks fetched successfully: current=${data.currentStreak}, longest=${data.longestStreak}, consistency=${data.consistencyScore}")
                Result.success(data)
            } else {
                val fallback = calculateFallbackStreak(userId)
                cachedStreakData = fallback
                cachedStreakTime = now
                cachedStreakUserId = userId
                cachedStreakDate = clientDate
                Log.w(TAG, "Network streaks returned error code: ${response.code()}, falling back to local cache")
                Result.success(fallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network streaks failed: ${e.message}, falling back to local DB cache")
            Result.success(calculateFallbackStreak(userId))
        }
    }

    @SuppressLint("NewApi")
    suspend fun updateStreak(userId: Int, streakCount: Int): Result<StreakData> = withContext(Dispatchers.IO) {
        try {
            val clientDate = LocalDate.now().toString()
            Log.d(TAG, "Updating streak on backend for userId: $userId, count: $streakCount, clientDate: $clientDate")
            val response = apiService.updateStreak(userId, streakCount, clientDate)
            if (response.isSuccessful && response.body()?.status == "success") {
                val data = response.body()?.data ?: StreakData(userId = userId, currentStreak = streakCount)
                cachedStreakData = data
                cachedStreakTime = System.currentTimeMillis()
                cachedStreakUserId = userId
                cachedStreakDate = clientDate
                Result.success(data)
            } else {
                Result.success(calculateFallbackStreak(userId))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network updateStreak failed: ${e.message}")
            Result.success(calculateFallbackStreak(userId))
        }
    }

    @SuppressLint("NewApi")
    private suspend fun calculateFallbackStreak(userId: Int): StreakData {
        return try {
            val ctx = ProductivityRepository.appContext
                ?: return StreakData(userId = userId, currentStreak = 0, longestStreak = 0, totalActiveDays = 0)
            val db = FocusSessionDatabase.getInstance(ctx)
            val sessions = db.getRecentSessions(userId, 500).filter {
                it.status.equals("completed", ignoreCase = true) && !it.sessionType.contains("break", ignoreCase = true)
            }
            val today = LocalDate.now()
            val todayStr = today.toString()
            val yesterday = today.minusDays(1)
            val yesterdayStr = yesterday.toString()
            val activeDates = mutableSetOf<String>()
            for (s in sessions) {
                val d = if (s.completedAt.length >= 10) s.completedAt.take(10) else s.startedAt.take(10)
                if (d.length == 10 && d.contains("-") && d <= todayStr) activeDates.add(d)
            }

            val sortedDates = activeDates.sortedDescending()
            if (sortedDates.isEmpty()) {
                return StreakData(userId = userId, currentStreak = 0, longestStreak = 0, totalActiveDays = 0)
            }

            var currentStreak = 0
            if (sortedDates.first() == todayStr) {
                var checkDate = today
                for (d in sortedDates) {
                    if (d == checkDate.toString()) {
                        currentStreak++
                        checkDate = checkDate.minusDays(1)
                    } else {
                        break
                    }
                }
            } else if (sortedDates.first() == yesterdayStr) {
                var checkDate = yesterday
                for (d in sortedDates) {
                    if (d == checkDate.toString()) {
                        currentStreak++
                        checkDate = checkDate.minusDays(1)
                    } else {
                        break
                    }
                }
            }

            var longestStreak = 0
            var tempStreak = 0
            var prevDate: LocalDate? = null
            val ascDates = sortedDates.reversed().mapNotNull {
                try { LocalDate.parse(it) } catch (_: Exception) { null }
            }
            for (cur in ascDates) {
                if (prevDate == null) {
                    tempStreak = 1
                } else {
                    val diff = ChronoUnit.DAYS.between(prevDate, cur)
                    if (diff == 1L) {
                        tempStreak++
                    } else if (diff > 1L) {
                        tempStreak = 1
                    }
                }
                prevDate = cur
                if (tempStreak > longestStreak) {
                    longestStreak = tempStreak
                }
            }
            if (longestStreak < currentStreak) {
                longestStreak = currentStreak
            }

            val firstFocusDate = sortedDates.lastOrNull()
            val activeFocusDays = sortedDates.size
            val totalSessionsCompleted = sessions.size
            val consistencyScore = if (firstFocusDate != null && activeFocusDays > 0) {
                val firstDt = try { LocalDate.parse(firstFocusDate) } catch (_: Exception) { today }
                val totalDays = maxOf(1L, ChronoUnit.DAYS.between(firstDt, today) + 1L)
                minOf(100, kotlin.math.round((activeFocusDays.toFloat() / totalDays.toFloat()) * 100f).toInt())
            } else 0

            StreakData(
                userId = userId,
                currentStreak = currentStreak,
                longestStreak = longestStreak,
                focusScore = totalSessionsCompleted * 10,
                consistencyScore = consistencyScore,
                totalSessionsCompleted = totalSessionsCompleted,
                activeFocusDays = activeFocusDays,
                firstFocusDate = firstFocusDate,
                totalActiveDays = activeFocusDays,
                lastActiveDate = sortedDates.firstOrNull()
            )
        } catch (e: Exception) {
            StreakData(userId = userId, currentStreak = 0, longestStreak = 0, totalActiveDays = 0)
        }
    }
}
