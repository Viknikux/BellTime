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
import com.viknikux.belltime.automation.DndAutomationManager
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.SchoolDayStatusResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.widget.BellTimeWidget
import com.viknikux.belltime.widget.FocusTimerWidget
import com.viknikux.belltime.widget.WidgetSyncGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GlanceUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Notifications retain their minute refresh only during active school hours.
                // Off-hours stay lightweight so we never call startForegroundService() in standby.
                when (intent?.action) {
                    ACTION_NOTIFICATION_TICK -> {
                        if (System.currentTimeMillis() / 60_000L % 5L == 0L ||
                            WidgetSyncGuard.missedBoundary(context, System.currentTimeMillis())
                        ) {
                            runCatching { BellTimeWidget().updateAll(context) }
                                .onFailure { WidgetSyncGuard.hideAndNotify(context); it.printStackTrace() }
                        }
                    }
                    ACTION_WIDGET_PROGRESS -> runCatching { BellTimeWidget().updateAll(context) }
                        .onFailure { it.printStackTrace() }
                    ACTION_WIDGET_WATCHDOG -> {
                        val updated = runCatching { BellTimeWidget().updateAll(context) }.isSuccess
                        if (!updated || WidgetSyncGuard.missedBoundary(context, System.currentTimeMillis())) {
                            WidgetSyncGuard.hideAndNotify(context)
                        }
                    }
                    else -> {
                        runCatching { BellTimeWidget().updateAll(context) }
                            .onFailure { WidgetSyncGuard.hideAndNotify(context); it.printStackTrace() }
                        runCatching { FocusTimerWidget.refresh(context) }
                            .onFailure { it.printStackTrace() }
                    }
                }

                // Resolve whether school is actually in session before ever touching
                // LiveGlanceForegroundService. Calling startForegroundService() during off-hours
                // standby triggers Android 12+ background FGS restrictions / RemoteServiceException,
                // which Samsung Device Care flags as "Constantly crashing".
                if (intent?.action != ACTION_WIDGET_PROGRESS) {
                    val evaluation = runCatching { evaluateSchoolState(context) }.getOrNull()
                    val isSchoolActive = evaluation?.isSchoolActive == true

                    if (evaluation != null && !DeveloperClock.state.value.enabled) {
                        runCatching {
                            DndAutomationManager.applyAutomation(context, isSchoolActive, evaluation.settings)
                        }.onFailure { it.printStackTrace() }
                    }

                    if (isSchoolActive) {
                        try {
                            LiveGlanceForegroundService.startOrUpdate(context)
                        } catch (t: Throwable) {
                            t.printStackTrace()
                        }
                        scheduleNextAlarm(context)
                    } else {
                        cancelPeriodBoundary(context)
                        LiveGlanceForegroundService.stop(context)
                        runCatching {
                            NotificationManagerCompat.from(context)
                                .cancel(LiveGlanceForegroundService.NOTIFICATION_ID)
                        }
                        scheduleNextOffHoursAlarm(context, evaluation?.periodState)
                    }
                } else {
                    scheduleNextAlarm(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private data class SchoolStateEvaluation(
        val settings: AppSettings,
        val periodState: PeriodState,
        val isSchoolActive: Boolean
    )

    private suspend fun evaluateSchoolState(context: Context): SchoolStateEvaluation {
        val app = context.applicationContext as? BellTimeApplication
        val db = app?.database ?: com.viknikux.belltime.data.database.BellTimeDatabase.getDatabase(context.applicationContext)
        val simulatedNow = DeveloperClock.nowMillis()
        val todayIso = TimeUtils.getTodayIsoDate(simulatedNow)
        val override = db.calendarDateOverrideDao().getForDate(todayIso)
        val settings = db.appSettingsDao().getSettingsSync() ?: AppSettings()

        val todayDow = TimeUtils.getBellTimeDayOfWeekAt(simulatedNow)
        val schoolDays = settings.activeSchoolDays.split(',')
            .mapNotNull(String::toIntOrNull)
            .filter { it in 1..7 }
            .toSet()
            .ifEmpty { setOf(1, 2, 3, 4, 5) }
        val nonSchoolStatus = SchoolDayStatusResolver.resolve(
            dayOfWeek = todayDow,
            activeDays = schoolDays,
            override = override,
            dateIso = todayIso,
            winterBreakStartIso = settings.winterBreakStartIso,
            winterBreakEndIso = settings.winterBreakEndIso,
            summerBreakStartIso = settings.summerBreakStartIso,
            summerBreakEndIso = settings.summerBreakEndIso,
            permanentHolidays = settings.permanentHolidays
        )
        if (nonSchoolStatus != null) {
            return SchoolStateEvaluation(settings, PeriodState.OffDay, false)
        }
        val activeRotation = db.shiftRotationDao().getShiftRotationSync()
        val currentShift = ShiftRotationEngine.calculateActiveShift(simulatedNow, activeRotation)
        val itemsWithSubject = db.scheduleDao().getScheduleForDayAndShiftWithSubjectSync(todayDow, currentShift)
        val periodConfigs = db.periodConfigDao().getAllPeriodConfigsSync()
        val quickShift = db.quickShiftDao().getQuickShiftForDateSync(todayIso)
        val resolvedItems = QuickShiftScheduleResolver.resolveItems(
            baseItems = itemsWithSubject,
            periodConfigs = periodConfigs,
            quickShift = quickShift,
            activeShiftType = currentShift
        )
        val periodState = TimeUtils.determineDetailedPeriodStateResolved(
            resolvedItems = resolvedItems,
            isDatabaseEmpty = itemsWithSubject.isEmpty() && resolvedItems.isEmpty()
        )
        val isSchoolActive = periodState is PeriodState.InClass || periodState is PeriodState.InBreak
        return SchoolStateEvaluation(settings, periodState, isSchoolActive)
    }

    companion object {
        const val ACTION_UPDATE_GLANCE = "com.viknikux.belltime.ACTION_UPDATE_GLANCE"
        const val ACTION_UPDATE_GLANCE_BOUNDARY = "com.viknikux.belltime.ACTION_UPDATE_GLANCE_BOUNDARY"
        const val ACTION_WIDGET_PREFETCH = "com.viknikux.belltime.ACTION_WIDGET_PREFETCH"
        const val ACTION_WIDGET_TRANSITION = "com.viknikux.belltime.ACTION_WIDGET_TRANSITION"
        const val ACTION_WIDGET_PROGRESS = "com.viknikux.belltime.ACTION_WIDGET_PROGRESS"
        const val ACTION_WIDGET_WATCHDOG = "com.viknikux.belltime.ACTION_WIDGET_WATCHDOG"
        private const val ACTION_NOTIFICATION_TICK = "com.viknikux.belltime.ACTION_NOTIFICATION_TICK"
        private const val NOTIFICATION_TICK_REQUEST_CODE = 9001
        private const val BOUNDARY_REQUEST_CODE = 9002
        private const val WIDGET_PREFETCH_REQUEST_CODE = 9003
        private const val WIDGET_TRANSITION_REQUEST_CODE = 9004
        private const val WIDGET_PROGRESS_REQUEST_CODE = 9005
        private const val WIDGET_WATCHDOG_REQUEST_CODE = 9006
        private const val OFF_HOURS_CHECK_INTERVAL_MS = 15L * 60_000L

        fun scheduleNextAlarm(context: Context) {
            scheduleAlarm(
                context = context,
                requestCode = NOTIFICATION_TICK_REQUEST_CODE,
                action = ACTION_NOTIFICATION_TICK,
                triggerAtMillis = System.currentTimeMillis() + (60_000L - System.currentTimeMillis() % 60_000L)
            )
        }

        private fun scheduleNextOffHoursAlarm(context: Context, periodState: PeriodState?) {
            val now = System.currentTimeMillis()
            val minutesUntilStart = (periodState as? PeriodState.OffHours)
                ?.takeIf { it.isBeforeSchool && it.minutesUntilStart in 1..15 }
                ?.minutesUntilStart
            val delayMillis = if (minutesUntilStart != null) {
                (minutesUntilStart * 60_000L).coerceAtLeast(60_000L)
            } else {
                OFF_HOURS_CHECK_INTERVAL_MS
            }
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, GlanceUpdateReceiver::class.java).apply {
                action = ACTION_NOTIFICATION_TICK
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                NOTIFICATION_TICK_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Use inexact allow-while-idle off-hours to avoid waking Doze every minute.
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + delayMillis, pendingIntent)
            } catch (_: SecurityException) {
                // Ignore if alarms are restricted by the OS.
            }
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
            scheduleOrCancel(context, WIDGET_WATCHDOG_REQUEST_CODE, ACTION_WIDGET_WATCHDOG,
                plan.transitionAtMillis?.plus(WidgetSyncGuard.GRACE_MILLIS))
            WidgetSyncGuard.recordBoundary(context, plan.transitionAtMillis)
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
            cancelAlarm(context, WIDGET_WATCHDOG_REQUEST_CODE, ACTION_WIDGET_WATCHDOG)
            WidgetSyncGuard.recordBoundary(context, null)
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
