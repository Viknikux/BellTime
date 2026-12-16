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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LiveGlanceForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())

    override fun onCreate() {
        super.onCreate()
        try {
            createNotificationChannel()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // CRITICAL FIX: Call startForeground IMMEDIATELY on the very first line of onStartCommand(), before any database lookup, coroutine, or profile check.
        val initialNotification = buildInitialNotification()
        promoteToForeground(initialNotification)

        updateForegroundState()
        return START_STICKY
    }

    private fun buildInitialNotification(): Notification {
        try {
            createNotificationChannel()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return buildNotification(PeriodState.NoScheduleConfigured)
    }

    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            e.printStackTrace()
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

                val dateOverride = database.calendarDateOverrideDao()
                    .getForDate(TimeUtils.getTodayIsoDate(simulatedNow))
                val isExplicitNonSchoolDay = com.viknikux.belltime.util.SchoolDayStatusResolver
                    .isExplicitNonSchoolOverride(dateOverride)
                val isSchoolActive = !isExplicitNonSchoolDay &&
                    (periodState is PeriodState.InClass || periodState is PeriodState.InBreak)
                if (isExplicitNonSchoolDay) {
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
                    val updatedNotification = buildNotification(periodState)
                    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.notify(NOTIFICATION_ID, updatedNotification)
                } else {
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
                try {
                    stopForegroundCompat(remove = true)
                } catch (stEx: Exception) {
                    stEx.printStackTrace()
                }
                stopSelf()
            }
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

    private fun buildNotification(periodState: PeriodState): Notification {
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
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val t = "${mins}m ${secs}s left • $subjectName"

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
                val mins = totalSecs / 60
                val secs = totalSecs % 60
                val t = "${mins}m ${secs}s left • Break"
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
        val endTimeMillis = System.currentTimeMillis() + safeRemainingSeconds * 1000L
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.belltime_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setWhen(endTimeMillis)
            .setUsesChronometer(safeRemainingSeconds > 0)
            .also { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) it.setChronometerCountDown(true) }
            .setProgress(1000, progressValue, false)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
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
