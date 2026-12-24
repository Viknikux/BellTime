package com.viknikux.belltime.service

internal data class FocusNotificationTiming(val remainingMillis: Long, val progress: Float) {
    val remainingSeconds: Long get() = (remainingMillis + 999L) / 1000L

    companion object {
        fun calculate(status: String?, endMillis: Long, pausedMillis: Long, durationMillis: Long, nowMillis: Long): FocusNotificationTiming {
            val total = durationMillis.coerceAtLeast(1L)
            val remaining = when (status) {
                "RUNNING" -> (endMillis - nowMillis).coerceIn(0L, total)
                "PAUSED" -> pausedMillis.coerceIn(0L, total)
                else -> 0L
            }
            return FocusNotificationTiming(remaining, (total - remaining).toFloat() / total.toFloat())
        }
    }
}
