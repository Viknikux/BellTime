package com.viknikux.belltime.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.glance.appwidget.updateAll
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.SchoolDayStatusResolver
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.widget.BellTimeWidget
import com.viknikux.belltime.widget.FocusTimerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GlanceUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Notifications retain their minute refresh. The widgets themselves
                // use system Chronometers and rebuild on schedule transitions plus a
                // five-minute health refresh while the app's alarm loop is active.
                when (intent?.action) {
                    ACTION_NOTIFICATION_TICK -> {
                        if (System.currentTimeMillis() / 60_000L % 5L == 0L) {
                            runCatching { BellTimeWidget().updateAll(context) }
                                .onFailure { it.printStackTrace() }
                        }
                    }
                    ACTION_WIDGET_PROGRESS -> runCatching { BellTimeWidget().updateAll(context) }
                        .onFailure { it.printStackTrace() }
                    else -> {
                        runCatching { BellTimeWidget().updateAll(context) }
                            .onFailure { it.printStackTrace() }
                        runCatching { FocusTimerWidget.refresh(context) }
                            .onFailure { it.printStackTrace() }
                    }
                }

                // Progress-only ticks refresh the widget snapshot without restarting the
                // foreground notification service.
                if (intent?.action != ACTION_WIDGET_PROGRESS) {
                    val suppressClassNotification = runCatching {
                        val app = context.applicationContext as? BellTimeApplication
                        val db = app?.database ?: com.viknikux.belltime.data.database.BellTimeDatabase.getDatabase(context.applicationContext)
                        val override = db.calendarDateOverrideDao()
                            .getForDate(TimeUtils.getTodayIsoDate(DeveloperClock.nowMillis()))
                        SchoolDayStatusResolver.isExplicitNonSchoolOverride(override)
                    }.getOrDefault(false)

                    if (suppressClassNotification) {
                        cancelPeriodBoundary(context)
                        LiveGlanceForegroundService.stop(context)
                        NotificationManagerCompat.from(context)
                            .cancel(LiveGlanceForegroundService.NOTIFICATION_ID)
                    } else {
                        try {
                            LiveGlanceForegroundService.startOrUpdate(context)
                        } catch (t: Throwable) {
                            t.printStackTrace()
                        }
                    }
                }

                // Keep the notification refreshed without rebuilding the Glance widgets.
                scheduleNextAlarm(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_UPDATE_GLANCE = "com.viknikux.belltime.ACTION_UPDATE_GLANCE"
        const val ACTION_UPDATE_GLANCE_BOUNDARY = "com.viknikux.belltime.ACTION_UPDATE_GLANCE_BOUNDARY"
        const val ACTION_WIDGET_PREFETCH = "com.viknikux.belltime.ACTION_WIDGET_PREFETCH"
        const val ACTION_WIDGET_TRANSITION = "com.viknikux.belltime.ACTION_WIDGET_TRANSITION"
        const val ACTION_WIDGET_PROGRESS = "com.viknikux.belltime.ACTION_WIDGET_PROGRESS"
        private const val ACTION_NOTIFICATION_TICK = "com.viknikux.belltime.ACTION_NOTIFICATION_TICK"
        private const val NOTIFICATION_TICK_REQUEST_CODE = 9001
        private const val BOUNDARY_REQUEST_CODE = 9002
        private const val WIDGET_PREFETCH_REQUEST_CODE = 9003
        private const val WIDGET_TRANSITION_REQUEST_CODE = 9004
        private const val WIDGET_PROGRESS_REQUEST_CODE = 9005

        fun scheduleNextAlarm(context: Context) {
            scheduleAlarm(
                context = context,
                requestCode = NOTIFICATION_TICK_REQUEST_CODE,
                action = ACTION_NOTIFICATION_TICK,
                triggerAtMillis = System.currentTimeMillis() + (60_000L - System.currentTimeMillis() % 60_000L)
            )
        }

        fun scheduleWidgetTransition(context: Context, endAtMillis: Long?) {
            val plan = com.viknikux.belltime.widget.WidgetTransitionPlanner.plan(
                endAtMillis = endAtMillis,
                nowMillis = System.currentTimeMillis()
            )
            scheduleOrCancel(
                context,
                WIDGET_PREFETCH_REQUEST_CODE,
                ACTION_WIDGET_PREFETCH,
                plan.prefetchAtMillis
            )
            scheduleOrCancel(
                context,
                WIDGET_TRANSITION_REQUEST_CODE,
                ACTION_WIDGET_TRANSITION,
                plan.transitionAtMillis
            )
        }

        fun scheduleWidgetProgressTick(context: Context, active: Boolean) {
            val now = System.currentTimeMillis()
            val nextMinute = now + (60_000L - now % 60_000L)
            scheduleOrCancel(
                context,
                WIDGET_PROGRESS_REQUEST_CODE,
                ACTION_WIDGET_PROGRESS,
                nextMinute.takeIf { active }
            )
        }

        fun schedulePeriodBoundary(context: Context, remainingSeconds: Int) {
            val delayMillis = remainingSeconds.coerceAtLeast(0) * 1_000L + 750L
            scheduleAlarm(
                context = context,
                requestCode = BOUNDARY_REQUEST_CODE,
                action = ACTION_UPDATE_GLANCE_BOUNDARY,
                triggerAtMillis = System.currentTimeMillis() + delayMillis
            )
        }

        fun cancelPeriodBoundary(context: Context) {
            cancelAlarm(context, BOUNDARY_REQUEST_CODE, ACTION_UPDATE_GLANCE_BOUNDARY)
        }

        private fun scheduleAlarm(context: Context, requestCode: Int, action: String, triggerAtMillis: Long) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, GlanceUpdateReceiver::class.java).apply {
                this.action = action
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
                if (exactAllowed) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }

        fun cancelAlarms(context: Context) {
            cancelAlarm(context, NOTIFICATION_TICK_REQUEST_CODE, ACTION_NOTIFICATION_TICK)
            cancelPeriodBoundary(context)
            cancelAlarm(context, WIDGET_PREFETCH_REQUEST_CODE, ACTION_WIDGET_PREFETCH)
            cancelAlarm(context, WIDGET_TRANSITION_REQUEST_CODE, ACTION_WIDGET_TRANSITION)
            cancelAlarm(context, WIDGET_PROGRESS_REQUEST_CODE, ACTION_WIDGET_PROGRESS)
        }

        private fun cancelAlarm(context: Context, requestCode: Int, action: String) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, GlanceUpdateReceiver::class.java).apply { this.action = action }
            val pendingIntent = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }

        private fun scheduleOrCancel(
            context: Context,
            requestCode: Int,
            action: String,
            triggerAtMillis: Long?
        ) {
            if (triggerAtMillis == null) cancelAlarm(context, requestCode, action)
            else scheduleAlarm(context, requestCode, action, triggerAtMillis)
        }

        fun enqueueUpdate(context: Context) {
            val intent = Intent(context, GlanceUpdateReceiver::class.java).apply {
                action = ACTION_UPDATE_GLANCE
            }
            context.sendBroadcast(intent)
        }
    }
}
