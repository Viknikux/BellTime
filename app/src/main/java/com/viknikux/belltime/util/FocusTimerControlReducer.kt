package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.FocusSession

internal enum class FocusTimerControl {
    RECONCILE,
    PAUSE,
    RESUME,
    TOGGLE,
    SKIP
}

/** Applies one explicit, idempotent control to the latest persisted timer state. */
internal fun reduceFocusTimerControl(
    session: FocusSession,
    control: FocusTimerControl,
    nowMillis: Long
): FocusSession {
    val current = PomodoroEngine.advance(session, nowMillis)
    return when (control) {
        FocusTimerControl.RECONCILE -> current
        FocusTimerControl.PAUSE -> PomodoroEngine.pause(current, nowMillis)
        FocusTimerControl.RESUME -> PomodoroEngine.resume(current, nowMillis)
        FocusTimerControl.TOGGLE -> if (current.status == "RUNNING") {
            PomodoroEngine.pause(current, nowMillis)
        } else {
            PomodoroEngine.resume(current, nowMillis)
        }
        FocusTimerControl.SKIP -> if (current.status == "COMPLETE") {
            current
        } else {
            PomodoroEngine.advance(current, nowMillis, force = true)
        }
    }
}
