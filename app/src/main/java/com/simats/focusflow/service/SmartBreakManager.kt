package com.simats.focusflow.service

import java.util.Calendar

enum class SmartBreakCategory {
    HYDRATION,
    MEAL,
    WALK_STRETCH,
    MINI_MEDITATION
}

data class SmartBreakPrompt(
    val category: SmartBreakCategory,
    val title: String,
    val message: String,
    val reason: String,
    val durationMinutes: Int = 2
)

object SmartBreakManager {

    const val MIN_ELIGIBLE_MINUTES = 30
    const val FIRST_MARK_SECONDS = 25 * 60
    const val SECOND_MARK_SECONDS = 50 * 60
    const val SUBSEQUENT_INTERVAL_SECONDS = 30 * 60
    const val MICRO_BREAK_MINUTES = 2

    fun isEligibleSession(totalFocusMinutes: Int): Boolean {
        return totalFocusMinutes >= MIN_ELIGIBLE_MINUTES
    }

    fun nextBreakMarkSeconds(
        totalFocusMinutes: Int,
        elapsedFocusSeconds: Int,
        lastTriggeredMarkSeconds: Int,
        remainingFocusSeconds: Int
    ): Int? {
        if (!isEligibleSession(totalFocusMinutes)) return null
        if (remainingFocusSeconds < 120) return null

        if (elapsedFocusSeconds >= FIRST_MARK_SECONDS && lastTriggeredMarkSeconds < FIRST_MARK_SECONDS) {
            return FIRST_MARK_SECONDS
        }

        if (elapsedFocusSeconds >= SECOND_MARK_SECONDS && lastTriggeredMarkSeconds < SECOND_MARK_SECONDS) {
            return SECOND_MARK_SECONDS
        }

        if (elapsedFocusSeconds >= SECOND_MARK_SECONDS + SUBSEQUENT_INTERVAL_SECONDS) {
            val stepsBeyondFifty = (elapsedFocusSeconds - SECOND_MARK_SECONDS) / SUBSEQUENT_INTERVAL_SECONDS
            val mark = SECOND_MARK_SECONDS + (stepsBeyondFifty * SUBSEQUENT_INTERVAL_SECONDS)
            if (mark > lastTriggeredMarkSeconds) {
                return mark
            }
        }

        return null
    }

    fun isMealWindow(hourOfDay: Int, minute: Int): Boolean {
        val totalMinutes = hourOfDay * 60 + minute
        val lunchStart = 12 * 60 + 30
        val lunchEnd = 14 * 60
        val dinnerStart = 20 * 60
        val dinnerEnd = 21 * 60 + 30
        return totalMinutes in lunchStart..lunchEnd || totalMinutes in dinnerStart..dinnerEnd
    }

    fun buildPromptForMark(
        markSeconds: Int,
        cycleIndex: Int = 0,
        calendar: Calendar = Calendar.getInstance()
    ): SmartBreakPrompt {
        if (markSeconds <= FIRST_MARK_SECONDS) {
            return SmartBreakPrompt(
                category = SmartBreakCategory.HYDRATION,
                title = "Hydration Break",
                message = "Hydration Check: Take a few sips of water to keep your focus sharp",
                reason = "Attention naturally dips after 25 mins; staying hydrated sustains mental clarity.",
                durationMinutes = MICRO_BREAK_MINUTES
            )
        }

        if (markSeconds == SECOND_MARK_SECONDS) {
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val minute = calendar.get(Calendar.MINUTE)
            if (isMealWindow(hour, minute)) {
                return SmartBreakPrompt(
                    category = SmartBreakCategory.MEAL,
                    title = "Food Break",
                    message = "Meal Window: Refuel with food to avoid cognitive burnout",
                    reason = "You are in a meal window after 50 mins of deep focus—steady energy prevents burnout.",
                    durationMinutes = MICRO_BREAK_MINUTES
                )
            }
            return if (cycleIndex % 2 == 0) {
                SmartBreakPrompt(
                    category = SmartBreakCategory.WALK_STRETCH,
                    title = "Stretch & Walk",
                    message = "Saturation Alert: Stand up, stretch your shoulders, and walk for 2 minutes",
                    reason = "Attention naturally dips after 25–50 mins of continuous focus; brief movement restores alertness.",
                    durationMinutes = MICRO_BREAK_MINUTES
                )
            } else {
                SmartBreakPrompt(
                    category = SmartBreakCategory.MINI_MEDITATION,
                    title = "Mini Meditation",
                    message = "Mental Reset: Close your eyes and take 5 slow deep breaths",
                    reason = "Attention naturally dips after 25–50 mins of continuous focus; slow breathing resets cognitive load.",
                    durationMinutes = MICRO_BREAK_MINUTES
                )
            }
        }

        val cycleStep = ((markSeconds - (SECOND_MARK_SECONDS + SUBSEQUENT_INTERVAL_SECONDS)) / SUBSEQUENT_INTERVAL_SECONDS).coerceAtLeast(0) % 4
        return when (cycleStep) {
            0 -> SmartBreakPrompt(
                category = SmartBreakCategory.HYDRATION,
                title = "Hydration Break",
                message = "Hydration Check: Take a few sips of water to keep your focus sharp",
                reason = "Sustained deep work increases cognitive strain; rehydrating preserves sharp execution.",
                durationMinutes = MICRO_BREAK_MINUTES
            )
            1 -> SmartBreakPrompt(
                category = SmartBreakCategory.WALK_STRETCH,
                title = "Stretch & Walk",
                message = "Saturation Alert: Stand up, stretch your shoulders, and walk for 2 minutes",
                reason = "Long sessions cause muscular stiffness and mental drift; a quick stretch resets posture and focus.",
                durationMinutes = MICRO_BREAK_MINUTES
            )
            2 -> SmartBreakPrompt(
                category = SmartBreakCategory.WALK_STRETCH,
                title = "Walk Break",
                message = "Movement Reset: Step away from the screen and walk around for 2 minutes",
                reason = "Brief physical movement boosts circulation during extended focus intervals.",
                durationMinutes = MICRO_BREAK_MINUTES
            )
            else -> SmartBreakPrompt(
                category = SmartBreakCategory.MINI_MEDITATION,
                title = "Mini Meditation",
                message = "Mental Reset: Close your eyes and take 5 slow deep breaths",
                reason = "Controlled breathing clears working-memory clutter during ultra-long sessions.",
                durationMinutes = MICRO_BREAK_MINUTES
            )
        }
    }
}
