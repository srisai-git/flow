package com.simats.focusflow.data.repository

import android.util.Log
import com.simats.focusflow.data.api.FlowApiService
import com.simats.focusflow.data.api.RetrofitClient
import com.simats.focusflow.data.local.FocusSessionDatabase
import com.simats.focusflow.data.models.StreakData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext



import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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

        fun getInstance(): StreakRepository {
            return instance ?: synchronized(this) {
                instance ?: StreakRepository().also { instance = it }
            }
        }

        fun invalidateCache() {
            cachedStreakTime = 0L
            cachedStreakData = null
            cachedStreakUserId = -1
        }
    }

    suspend fun getStreaks(userId: Int): Result<StreakData> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedStreakUserId == userId && now - cachedStreakTime < 5000L && cachedStreakData != null) {
            return@withContext Result.success(cachedStreakData!!)
        }
        try {
            val clientDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            Log.d(TAG, "Fetching streaks over network for userId: $userId, clientDate: $clientDate")
            val response = apiService.getStreaks(userId, clientDate)
            if (response.isSuccessful && response.body()?.status == "success") {
                val data = response.body()?.data ?: StreakData(userId = userId)
                cachedStreakData = data
                cachedStreakTime = now
                cachedStreakUserId = userId
                Log.d(TAG, "Streaks fetched successfully: current=${data.currentStreak}, longest=${data.longestStreak}")
                Result.success(data)
            } else {
                val fallback = calculateFallbackStreak(userId)
                cachedStreakData = fallback
                cachedStreakTime = now
                cachedStreakUserId = userId
                Log.w(TAG, "Network streaks returned error code: ${response.code()}, falling back to local cache")
                Result.success(fallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network streaks failed: ${e.message}, falling back to local DB cache")
            Result.success(calculateFallbackStreak(userId))
        }
    }

    suspend fun updateStreak(userId: Int, streakCount: Int): Result<StreakData> = withContext(Dispatchers.IO) {
        try {
            val clientDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            Log.d(TAG, "Updating streak on backend for userId: $userId, count: $streakCount, clientDate: $clientDate")
            val response = apiService.updateStreak(userId, streakCount, clientDate)
            if (response.isSuccessful && response.body()?.status == "success") {
                val data = response.body()?.data ?: StreakData(userId = userId, currentStreak = streakCount)
                cachedStreakData = data
                cachedStreakTime = System.currentTimeMillis()
                cachedStreakUserId = userId
                Result.success(data)
            } else {
                Result.success(calculateFallbackStreak(userId))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network updateStreak failed: ${e.message}")
            Result.success(calculateFallbackStreak(userId))
        }
    }

    private suspend fun calculateFallbackStreak(userId: Int): StreakData {
        return try {
            val ctx = ProductivityRepository.appContext
                ?: return StreakData(userId = userId, currentStreak = 0, longestStreak = 0, totalActiveDays = 0)
            val db = FocusSessionDatabase.getInstance(ctx)
            val sessions = db.getRecentSessions(userId, 500).filter {
                it.status.equals("completed", ignoreCase = true) && !it.sessionType.contains("break", ignoreCase = true)
            }
            val activeDates = mutableSetOf<String>()
            for (s in sessions) {
                val d = if (s.completedAt.length >= 10) s.completedAt.take(10) else s.startedAt.take(10)
                if (d.length == 10 && d.contains("-")) activeDates.add(d)
            }
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

            val sortedDates = activeDates.sortedDescending()
            if (sortedDates.isEmpty()) {
                return StreakData(userId = userId, currentStreak = 0, longestStreak = 0, totalActiveDays = 0)
            }

            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val todayDate = cal.time
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterdayDate = cal.time
            val yesterdayStr = sdf.format(yesterdayDate)

            var currentStreak = 0
            if (sortedDates.first() == todayStr) {
                val checkCal = Calendar.getInstance().apply { time = todayDate }
                for (d in sortedDates) {
                    if (d == sdf.format(checkCal.time)) {
                        currentStreak++
                        checkCal.add(Calendar.DAY_OF_YEAR, -1)
                    } else {
                        break
                    }
                }
            } else if (sortedDates.first() == yesterdayStr) {
                val checkCal = Calendar.getInstance().apply { time = yesterdayDate }
                for (d in sortedDates) {
                    if (d == sdf.format(checkCal.time)) {
                        currentStreak++
                        checkCal.add(Calendar.DAY_OF_YEAR, -1)
                    } else {
                        break
                    }
                }
            } else {
                currentStreak = 0
            }

            var longestStreak = 0
            var tempStreak = 0
            var prevDate: Date? = null
            val ascDates = sortedDates.reversed().mapNotNull {
                try { sdf.parse(it) } catch (_: Exception) { null }
            }
            for (cur in ascDates) {
                if (prevDate == null) {
                    tempStreak = 1
                } else {
                    val diff = ((cur.time - prevDate.time) / (1000 * 60 * 60 * 24)).toInt()
                    if (diff == 1) {
                        tempStreak++
                    } else if (diff > 1) {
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
                val firstDt = try { sdf.parse(firstFocusDate) } catch (_: Exception) { null }
                val totalDays = if (firstDt != null) {
                    maxOf(1, ((todayDate.time - firstDt.time) / (1000L * 60 * 60 * 24)).toInt() + 1)
                } else 1
                minOf(100, kotlin.math.round((activeFocusDays.toFloat() / totalDays) * 100f).toInt())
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
