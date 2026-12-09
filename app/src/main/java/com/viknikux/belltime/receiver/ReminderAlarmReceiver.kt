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
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = BellTimeApplication.instance
                val settings = app.database.appSettingsDao().getSettingsSync()
                if (settings?.reminderNotificationsEnabled == false) return@launch
                val reminder = app.database.reminderDao().getReminderById(reminderId)
                    ?.takeUnless { it.isCompleted } ?: return@launch
                val dateOverride = app.database.calendarDateOverrideDao()
                    .getForDate(TimeUtils.getTodayIsoDate(reminder.dueDateMillis))
                if (SchoolDayStatusResolver.isExplicitNonSchoolOverride(dateOverride)) {
                    cancelNotification(context, reminder.id)
                    return@launch
                }
                val subject = reminder.subjectId?.let { app.database.subjectDao().getSubjectById(it) }
                showNotification(context, reminder, subject?.name)
            } catch (_: Exception) {
                // An invalidated reminder or unavailable profile should not crash the receiver.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(context: Context, reminder: Reminder, subjectName: String?) {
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
            context, reminder.id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val association = buildList {
            subjectName?.takeIf(String::isNotBlank)?.let(::add)
            reminder.linkedDayOfWeek?.let { add("${WeekdayNames.getOrElse(it - 1) { "Day $it" }}${reminder.linkedPeriodIndex?.let { period -> " · Period $period" }.orEmpty()}") }
        }.joinToString(" · ")
        val due = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(reminder.dueDateMillis))
        val content = listOfNotNull(association.takeIf(String::isNotBlank), due).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            .setContentTitle(reminder.title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId(reminder.id), notification)
        } catch (_: SecurityException) {
            // Notifications stay disabled until the user grants Android notification access.
        }
    }

    companion object {
        const val ACTION_REMINDER_DUE = "com.viknikux.belltime.ACTION_REMINDER_DUE"
        const val EXTRA_REMINDER_ID = "com.viknikux.belltime.extra.REMINDER_ID"
        private const val CHANNEL_ID = "belltime_study_reminders"
        private const val NOTIFICATION_ID_BASE = 30_000
        private val WeekdayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

        fun cancelNotification(context: Context, reminderId: Long) {
            runCatching { NotificationManagerCompat.from(context).cancel(notificationId(reminderId)) }
        }

        private fun notificationId(reminderId: Long) = NOTIFICATION_ID_BASE + reminderId.toInt()
    }
}
