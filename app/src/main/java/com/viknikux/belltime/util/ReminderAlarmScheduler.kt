package com.viknikux.belltime.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.receiver.ReminderAlarmReceiver

object ReminderAlarmScheduler {
    fun sync(
        context: Context,
        reminders: List<Reminder>,
        settings: AppSettings?,
        dateOverrides: List<CalendarDateOverride> = emptyList()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val explicitOffDates = dateOverrides
            .filter { SchoolDayStatusResolver.isExplicitNonSchoolOverride(it) }
            .mapTo(mutableSetOf()) { it.dateIso }

        reminders.forEach { reminder ->
            // Cancel all potential alarms for this reminder (indices 0 to 19)
            for (i in 0..19) {
                val pi = pendingIntentForOffset(context, reminder.id, i, 0)
                alarmManager.cancel(pi)
            }

            // Show reminders on ALL days (including weekends, holidays, and non-school days)
            if (settings?.reminderNotificationsEnabled != false && !reminder.isCompleted) {
                val offsets = reminder.getAlertOffsetsMinutes()
                val targetOffsets = (if (offsets.isNotEmpty()) offsets else listOf(reminder.remindBeforeMinutes))
                    .map { it.coerceIn(0, 10_080) }
                    .distinct()
                targetOffsets.forEachIndexed { index, offset ->
                    val alertAt = reminder.dueDateMillis - offset * 60_000L
                    if (alertAt > System.currentTimeMillis()) {
                        val pi = pendingIntentForOffset(context, reminder.id, index, offset)
                        try {
                            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
                            if (exactAllowed) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alertAt, pi)
                            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alertAt, pi)
                        } catch (_: SecurityException) {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alertAt, pi)
                        }
                    }
                }
            }
        }
    }

    private fun pendingIntentForOffset(
        context: Context,
        reminderId: Long,
        offsetIndex: Int,
        offsetMinutes: Int
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        (reminderId * 100 + offsetIndex).toInt(),
        Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER_DUE
            putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderAlarmReceiver.EXTRA_OFFSET_INDEX, offsetIndex)
            putExtra(ReminderAlarmReceiver.EXTRA_ALERT_OFFSET_MINUTES, offsetMinutes)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun pendingIntent(context: Context, reminderId: Long): PendingIntent = pendingIntentForOffset(context, reminderId, 0, 0)
}
