package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.FocusSession

object PomodoroEngine {
    fun remainingMillis(session: FocusSession, nowMillis: Long): Long = when (session.status) {
        "RUNNING" -> (session.phaseEndsAtMillis - nowMillis).coerceAtLeast(0L)
        "PAUSED" -> session.pausedRemainingMillis.coerceAtLeast(0L)
        else -> 0L
    }

    fun pause(session: FocusSession, nowMillis: Long): FocusSession = if (session.status == "RUNNING") {
        session.copy(status = "PAUSED", pausedRemainingMillis = remainingMillis(session, nowMillis))
    } else session

    fun resume(session: FocusSession, nowMillis: Long): FocusSession = if (session.status == "PAUSED") {
        val remaining = session.pausedRemainingMillis.coerceAtLeast(1L)
        session.copy(status = "RUNNING", phaseEndsAtMillis = nowMillis + remaining, pausedRemainingMillis = 0L)
    } else session

    /** Processes elapsed phases from absolute timestamps, including delays while the app was stopped. */
    fun advance(session: FocusSession, nowMillis: Long, force: Boolean = false): FocusSession {
        if (session.status != "RUNNING" && !force) return session
        var current = session
        var transitions = 0
        while (transitions < 100 && (force && transitions == 0 || current.status == "RUNNING" && current.phaseEndsAtMillis <= nowMillis)) {
            val boundary = if (force) nowMillis else current.phaseEndsAtMillis
            val next = nextPhase(current, boundary)
            current = next
            transitions++
            if (current.status != "RUNNING") break
        }
        return current
    }

    private fun nextPhase(session: FocusSession, boundaryMillis: Long): FocusSession {
        if (session.phase == "FOCUS") {
            val completedRounds = session.focusRoundsCompleted + 1
            val isLongBreakRound = completedRounds % session.intervalsBeforeLongBreak.coerceAtLeast(1) == 0
            if (session.targetRounds > 0 && completedRounds >= session.targetRounds && !isLongBreakRound) {
                return session.copy(status = "COMPLETE", focusRoundsCompleted = completedRounds, pausedRemainingMillis = 0L)
            }
            val longBreak = isLongBreakRound
            val phase = if (longBreak) "LONG_BREAK" else "SHORT_BREAK"
            val duration = (if (longBreak) session.longBreakMinutes else session.shortBreakMinutes).coerceAtLeast(1) * 60_000L
            val autoStart = session.autoStartBreaks
            return session.copy(
                status = if (autoStart) "RUNNING" else "PAUSED",
                phase = phase,
                phaseDurationMillis = duration,
                phaseEndsAtMillis = if (autoStart) boundaryMillis + duration else 0L,
                pausedRemainingMillis = if (autoStart) 0L else duration,
                focusRoundsCompleted = completedRounds
            )
        }
        if (session.targetRounds > 0 && session.focusRoundsCompleted >= session.targetRounds) {
            return session.copy(status = "COMPLETE", pausedRemainingMillis = 0L)
        }
        val duration = session.workMinutes.coerceAtLeast(1) * 60_000L
        val autoStart = session.autoStartWork
        return session.copy(
            status = if (autoStart) "RUNNING" else "PAUSED",
            phase = "FOCUS",
            phaseDurationMillis = duration,
            phaseEndsAtMillis = if (autoStart) boundaryMillis + duration else 0L,
            pausedRemainingMillis = if (autoStart) 0L else duration
        )
    }
}
