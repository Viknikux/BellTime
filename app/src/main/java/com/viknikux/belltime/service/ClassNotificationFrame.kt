package com.viknikux.belltime.service

import com.viknikux.belltime.data.model.PeriodState

/** A timestamped snapshot used to update the native notification without reloading the timetable. */
internal data class ClassNotificationFrame(
    val state: PeriodState,
    val endAtMillis: Long,
    val initialRemainingMillis: Long,
    val initialProgress: Float
) {
    fun stateAt(nowMillis: Long): PeriodState {
        val remaining = (endAtMillis - nowMillis).coerceIn(0L, initialRemainingMillis)
        val seconds = ((remaining + 999L) / 1000L).toInt()
        val progress = (1f - (1f - initialProgress) * remaining / initialRemainingMillis).coerceIn(0f, 1f)
        return when (state) {
            is PeriodState.InClass -> state.copy(remainingMinutes = seconds / 60, remainingSeconds = seconds % 60, elapsedPercentage = progress)
            is PeriodState.InBreak -> state.copy(remainingMinutes = seconds / 60, remainingSeconds = seconds % 60,
                progress = progress, elapsedPercentage = progress)
            else -> state
        }
    }

    companion object {
        fun from(state: PeriodState, nowMillis: Long): ClassNotificationFrame? {
            val (seconds, progress) = when (state) {
                is PeriodState.InClass -> (state.remainingMinutes * 60 + state.remainingSeconds) to state.elapsedPercentage
                is PeriodState.InBreak -> (state.remainingMinutes * 60 + state.remainingSeconds) to state.elapsedPercentage
                else -> return null
            }
            if (seconds <= 0) return null
            val duration = seconds * 1000L
            val end = nowMillis - nowMillis % 1000L + duration
            return ClassNotificationFrame(state, end, duration, progress.coerceIn(0f, 1f))
        }

        fun title(seconds: Int, label: String): String {
            val safe = seconds.coerceAtLeast(0)
            return "${safe / 60} min ${safe % 60}s left • $label"
        }
    }
}
