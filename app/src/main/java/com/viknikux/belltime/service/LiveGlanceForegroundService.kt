package com.viknikux.belltime.service

import android.app.Notification
import android.annotation.SuppressLint

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.glance.appwidget.updateAll
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.R
import com.viknikux.belltime.automation.DndAutomationManager
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.widget.BellTimeWidget
import com.viknikux.belltime.widget.WidgetSyncGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveGlanceForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private val notificationLock = Any()
    private var notificationFrame: ClassNotificationFrame? = null
    private var lastNotification: Notification? = null

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                var needsRefresh = false
                val now = System.currentTimeMillis()
                synchronized(notificationLock) {
                    val frame = notificationFrame
                    if (frame == null) {
                        if (WidgetSyncGuard.missedBoundary(this@LiveGlanceForegroundService, now)) {
                            needsRefresh = true
                        }
                    } else if (now >= frame.endAtMillis) {
                        notificationFrame = null
                        needsRefresh = true
                    } else {
                        if (WidgetSyncGuard.missedBoundary(this@LiveGlanceForegroundService, now)) {
                            needsRefresh = true
                        }
                        val notification = buildNotification(frame.stateAt(now), frame.endAtMillis)
                        lastNotification = notification
                        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                            .notify(NOTIFICATION_ID, notification)
                    }
                }
                if (needsRefresh) updateForegroundState()
            }
        }
        try {
            createNotificationChannel()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Call startForeground immediately on the first line before any database work.
        val initialNotification = synchronized(notificationLock) { lastNotification } ?: buildInitialNotification()
        if (!promoteToForeground(initialNotification)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        updateForegroundState()
        // Use START_NOT_STICKY so Android/Samsung does not resurrect the service in standby
        // during off-hours. GlanceUpdateReceiver explicitly starts it during active school hours.
        return START_NOT_STICKY
    }

    private fun buildInitialNotification(): Notification {
        try {
            createNotificationChannel()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return buildNotification(PeriodState.NoScheduleConfigured)
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun updateForegroundState() {
        serviceScope.launch {
            try {
                val database = BellTimeApplication.instance.database
                val settings = database.appSettingsDao().getSettingsSync() ?: AppSettings()
                val todayDow = TimeUtils.getBellTimeDayOfWeek()

                val activeRotation = database.shiftRotationDao().getShiftRotationSync()
                val simulatedNow = DeveloperClock.nowMillis()
                val currentShift = ShiftRotationEngine.calculateActiveShift(simulatedNow, activeRotation)

                val itemsWithSubject = database.scheduleDao().getScheduleForDayAndShiftWithSubjectSync(todayDow, currentShift)
                val periodConfigs = database.periodConfigDao().getAllPeriodConfigsSync()
                val quickShift = database.quickShiftDao().getQuickShiftForDateSync(TimeUtils.getTodayIsoDate(simulatedNow))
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

                val todayIso = TimeUtils.getTodayIsoDate(simulatedNow)
                val dateOverride = database.calendarDateOverrideDao().getForDate(todayIso)
                val schoolDays = settings.activeSchoolDays.split(',')
                    .mapNotNull(String::toIntOrNull)
                    .filter { it in 1..7 }
                    .toSet()
                    .ifEmpty { setOf(1, 2, 3, 4, 5) }
                val nonSchoolStatus = com.viknikux.belltime.util.SchoolDayStatusResolver.resolve(
                    dayOfWeek = todayDow,
                    activeDays = schoolDays,
                    override = dateOverride,
                    dateIso = todayIso,
                    winterBreakStartIso = settings.winterBreakStartIso,
                    winterBreakEndIso = settings.winterBreakEndIso,
                    summerBreakStartIso = settings.summerBreakStartIso,
                    summerBreakEndIso = settings.summerBreakEndIso,
                    permanentHolidays = settings.permanentHolidays
                )
                val isNonSchoolDay = nonSchoolStatus != null
                val isSchoolActive = !isNonSchoolDay &&
                    (periodState is PeriodState.InClass || periodState is PeriodState.InBreak)
                if (isNonSchoolDay) {
                    GlanceUpdateReceiver.cancelPeriodBoundary(this@LiveGlanceForegroundService)
                } else when (periodState) {
                    is PeriodState.InClass -> GlanceUpdateReceiver.schedulePeriodBoundary(
                        this@LiveGlanceForegroundService,
                        periodState.remainingMinutes * 60 + periodState.remainingSeconds
                    )
                    is PeriodState.InBreak -> GlanceUpdateReceiver.schedulePeriodBoundary(
                        this@LiveGlanceForegroundService,
                        periodState.remainingMinutes * 60 + periodState.remainingSeconds
                    )
                    else -> GlanceUpdateReceiver.cancelPeriodBoundary(this@LiveGlanceForegroundService)
                }
                try {
                    if (!DeveloperClock.state.value.enabled) {
                        DndAutomationManager.applyAutomation(this@LiveGlanceForegroundService, isSchoolActive, settings)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                if (isSchoolActive) {
                    synchronized(notificationLock) {
                        val frame = ClassNotificationFrame.from(periodState, System.currentTimeMillis())
                        notificationFrame = frame
                        val updatedNotification = buildNotification(periodState, frame?.endAtMillis)
                        lastNotification = updatedNotification
                        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, updatedNotification)
                    }
                    syncWidgets()
                } else {
                    synchronized(notificationLock) { notificationFrame = null; lastNotification = null }
                    syncWidgets()
                    // Off-hours: clean stop after startForeground was already executed
                    try {
                        stopForegroundCompat(remove = true)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    stopSelf()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                if (WidgetSyncGuard.missedBoundary(this@LiveGlanceForegroundService, System.currentTimeMillis())) {
                    WidgetSyncGuard.hideAndNotify(this@LiveGlanceForegroundService)
                }
                try {
                    stopForegroundCompat(remove = true)
                } catch (stEx: Exception) {
                    stEx.printStackTrace()
                }
                stopSelf()
            }
        }
    }

    private suspend fun syncWidgets() {
        try {
            BellTimeWidget().updateAll(this@LiveGlanceForegroundService)
            WidgetSyncGuard.recovered(this@LiveGlanceForegroundService)
        } catch (t: Throwable) {
            t.printStackTrace()
            WidgetSyncGuard.hideAndNotify(this@LiveGlanceForegroundService)
        }
    }

    /** stopForeground(int flags) is API 24+; below that only the legacy boolean form exists. */
    @SuppressLint("InlinedApi")
    private fun stopForegroundCompat(remove: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (remove) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(remove)
        }
    }

    private fun buildNotification(periodState: PeriodState, endAtMillis: Long? = null): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val (title, text, remainingSeconds, progress) = when (periodState) {
            is PeriodState.InClass -> {
                val subjectName = periodState.subject?.name ?: "Current Period"
                val totalSecs = (periodState.remainingMinutes * 60 + periodState.remainingSeconds).coerceAtLeast(0)
                val t = ClassNotificationFrame.title(totalSecs, subjectName)

                val nextSub = periodState.nextSubjectName
                val nextLoc = periodState.nextClassroom
                val nextText = if (nextSub != null) {
                    "Next: $nextSub${if (!nextLoc.isNull_or_empty()) " $nextLoc" else ""}"
                } else {
                    "Last class of the day"
                }
                NotificationDetails(t, nextText, totalSecs, periodState.elapsedPercentage)
            }
            is PeriodState.InBreak -> {
                val totalSecs = (periodState.remainingMinutes * 60 + periodState.remainingSeconds).coerceAtLeast(0)
                val t = ClassNotificationFrame.title(totalSecs, "Break")
                val nextSub = periodState.nextSubjectName
                val nextLoc = periodState.nextClassroom
                val nextText = if (nextSub != null) {
                    "Next: $nextSub${if (!nextLoc.isNull_or_empty()) " $nextLoc" else ""}"
                } else {
                    "Classes finished"
                }
                NotificationDetails(t, nextText, totalSecs, periodState.elapsedPercentage)
            }
            else -> NotificationDetails("BellTime", "Live Timetable & Countdown", 0, 0f)
        }

        val safeRemainingSeconds = remainingSeconds.coerceAtLeast(0)
        val progressValue = (progress.coerceIn(0f, 1f) * 1000).toInt()
        val endTimeMillis = endAtMillis ?: (System.currentTimeMillis() + safeRemainingSeconds * 1000L)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.belltime_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setWhen(endTimeMillis)
            .setShowWhen(safeRemainingSeconds > 0)
            .setUsesChronometer(false)
            .setProgress(1000, progressValue, false)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Live Timetable & Countdown",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows live school class countdown and timetable info."
                    setShowBadge(false)
                }
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val CHANNEL_ID = "belltime_live_service"
        const val NOTIFICATION_ID = 1001

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, LiveGlanceForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    context.startForegroundService(intent)
                } catch (t: Throwable) {
                    t.printStackTrace()
                }
            } else {
                try {
                    context.startService(intent)
                } catch (t: Throwable) {
                    t.printStackTrace()
                }
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, LiveGlanceForegroundService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private data class NotificationDetails(
        val title: String,
        val text: String,
        val remainingSeconds: Int,
        val progress: Float
    )
}

private fun String?.isNull_or_empty(): Boolean = this.isNullOrEmpty()
