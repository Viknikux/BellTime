package com.viknikux.belltime.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.R
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.util.ProfileRestartManager
import com.viknikux.belltime.util.SchoolDayStatusResolver
import com.viknikux.belltime.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_REMINDER_DUE) return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return
        val offsetIndex = intent.getIntExtra(EXTRA_OFFSET_INDEX, 0)
        val offsetMinutes = intent.getIntExtra(EXTRA_ALERT_OFFSET_MINUTES, 0)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = BellTimeApplication.instance
                val settings = app.database.appSettingsDao().getSettingsSync()
                if (settings?.reminderNotificationsEnabled == false) return@launch
                val reminder = app.database.reminderDao().getReminderById(reminderId)
                    ?.takeUnless { it.isCompleted } ?: return@launch
                // Reminders now fire on ALL days, including weekends and holidays.
                val subject = reminder.subjectId?.let { app.database.subjectDao().getSubjectById(it) }
                showNotification(context, reminder, subject?.name, offsetIndex, offsetMinutes)
            } catch (_: Exception) {
                // An invalidated reminder or unavailable profile should not crash the receiver.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(
        context: Context,
        reminder: Reminder,
        subjectName: String?,
        offsetIndex: Int,
        offsetMinutes: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Study reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "BellTime reminders for tests, homework and other tasks."
                }
            )
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ProfileRestartManager.EXTRA_INITIAL_ROUTE, "study")
        }
        val contentIntent = PendingIntent.getActivity(
            context, (reminder.id * 100 + offsetIndex).toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val offsetLabel = when {
            offsetMinutes <= 0 -> "Due now"
            offsetMinutes % 1440 == 0 -> "In ${offsetMinutes / 1440}d"
            offsetMinutes % 60 == 0 -> "In ${offsetMinutes / 60}h"
            else -> "In ${offsetMinutes}m"
        }
        val association = buildList {
            subjectName?.takeIf(String::isNotBlank)?.let(::add)
            reminder.linkedDayOfWeek?.let { add("${WeekdayNames.getOrElse(it - 1) { "Day $it" }}${reminder.linkedPeriodIndex?.let { period -> " · Period $period" }.orEmpty()}") }
        }.joinToString(" · ")
        val due = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(reminder.dueDateMillis))
        val content = listOfNotNull(offsetLabel, association.takeIf(String::isNotBlank), due).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell_status_bar)
            .setContentTitle(reminder.title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId(reminder.id, offsetIndex), notification)
        } catch (_: SecurityException) {
            // Notifications stay disabled until the user grants Android notification access.
        }
    }

    companion object {
        const val ACTION_REMINDER_DUE = "com.viknikux.belltime.ACTION_REMINDER_DUE"
        const val EXTRA_REMINDER_ID = "com.viknikux.belltime.extra.REMINDER_ID"
        const val EXTRA_OFFSET_INDEX = "com.viknikux.belltime.extra.OFFSET_INDEX"
        const val EXTRA_ALERT_OFFSET_MINUTES = "com.viknikux.belltime.extra.ALERT_OFFSET_MINUTES"
        private const val CHANNEL_ID = "belltime_study_reminders"
        private const val NOTIFICATION_ID_BASE = 30_000
        private val WeekdayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

        fun cancelNotification(context: Context, reminderId: Long) {
            for (i in 0..19) {
                runCatching { NotificationManagerCompat.from(context).cancel(notificationId(reminderId, i)) }
            }
        }

        private fun notificationId(reminderId: Long, offsetIndex: Int) =
            NOTIFICATION_ID_BASE + (reminderId * 20 + offsetIndex).toInt()
    }
}
