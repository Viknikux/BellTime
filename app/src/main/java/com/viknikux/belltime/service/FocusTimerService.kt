package com.viknikux.belltime.service

import android.app.Notification
import android.annotation.SuppressLint

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.R
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.data.entity.FocusSessionHistory
import com.viknikux.belltime.util.ProfileRestartManager
import com.viknikux.belltime.util.PomodoroEngine
import com.viknikux.belltime.util.FocusTimerControl
import com.viknikux.belltime.util.reduceFocusTimerControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

class FocusTimerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commands = Channel<ServiceCommand>(Channel.UNLIMITED)
    private var commandLoopJob: Job? = null
    private data class ServiceCommand(val action: String, val startId: Int)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val notification = buildNotification(null, alert = false)
        // Let Android use the foregroundServiceType declared in the manifest (specialUse).
        // Passing DATA_SYNC here conflicts with that declaration and crashes service startup.
        startForeground(NOTIFICATION_ID, notification)
        commands.trySend(ServiceCommand(action, startId))
        if (commandLoopJob?.isActive != true) {
            commandLoopJob = serviceScope.launch { runCommandLoop() }
        }
        return START_STICKY
    }

    private suspend fun runCommandLoop() {
        val repository = BellTimeApplication.instance.focusSessionRepository
        var latestStartId = 0
        while (serviceScope.isActive) {
            val current = repository.get()
            val millisUntilPhaseEnd = current
                ?.takeIf { it.status == "RUNNING" }
                ?.let { (it.phaseEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(1L) }
            val command = if (millisUntilPhaseEnd == null) {
                commands.receive()
            } else {
                withTimeoutOrNull(millisUntilPhaseEnd.coerceAtMost(60_000L)) { commands.receive() }
            }

            if (command != null) {
                latestStartId = command.startId
                if (processCommand(command)) return
            } else if (latestStartId > 0 && processTimerTick(latestStartId)) {
                return
            }
        }
    }

    /** All timer commands and phase advances pass through this single consumer. */
    private suspend fun processCommand(command: ServiceCommand): Boolean {
        val repository = BellTimeApplication.instance.focusSessionRepository
        val now = System.currentTimeMillis()
        val stored = repository.get()
        if (command.action == ACTION_STOP || command.action == "STOP") {
            stored?.let { session ->
                if (session.status != "IDLE") recordSession(session, now)
                repository.save(session.copy(status = "IDLE", pausedRemainingMillis = 0L))
            }
            refreshFocusWidget()
            cancelPhaseAlarm()
            stopForegroundCompat(remove = true)
            return stopSelfResult(command.startId)
        }

        if (stored == null || stored.status == "IDLE") {
            refreshFocusWidget()
            cancelPhaseAlarm()
            stopForegroundCompat(remove = true)
            return stopSelfResult(command.startId)
        }

        val control = when (command.action) {
            ACTION_PAUSE, "PAUSE" -> FocusTimerControl.PAUSE
            ACTION_RESUME, "RESUME" -> FocusTimerControl.RESUME
            ACTION_TOGGLE, "TOGGLE" -> FocusTimerControl.TOGGLE
            ACTION_SKIP, "SKIP" -> FocusTimerControl.SKIP
            else -> FocusTimerControl.RECONCILE // START and PHASE_ALARM reconcile against the timestamp.
        }
        val updated = reduceFocusTimerControl(stored, control, now)
        val phaseChanged = stored.phase != updated.phase || (stored.status != "COMPLETE" && updated.status == "COMPLETE")
        if (updated != stored) repository.save(updated)
        if (updated.status == "COMPLETE" && stored.status != "COMPLETE") recordSession(updated, now)
        updateNotification(updated, now, phaseChanged)
        refreshFocusWidget()
        syncPhaseAlarm(updated)

        if (updated.status == "COMPLETE") {
            stopForegroundCompat(remove = false)
            return stopSelfResult(command.startId)
        }
        return false
    }

    /** Handles the timer's minute progress refresh and exact phase deadline without button races. */
    private suspend fun processTimerTick(startId: Int): Boolean {
        val repository = BellTimeApplication.instance.focusSessionRepository
        val now = System.currentTimeMillis()
        val current = repository.get()
        if (current == null || current.status == "IDLE") {
            cancelPhaseAlarm()
            stopForegroundCompat(remove = true)
            return stopSelfResult(startId)
        }
        if (current.status != "RUNNING") return false

        val updated = PomodoroEngine.advance(current, now)
        val changedPhase = updated.phase != current.phase || updated.status == "COMPLETE"
        if (updated != current) {
            repository.save(updated)
            if (updated.status == "COMPLETE" && current.status != "COMPLETE") recordSession(updated, now)
            updateNotification(updated, now, changedPhase)
            refreshFocusWidget()
            syncPhaseAlarm(updated)
        } else {
            // The native Chronometer ticks on its own. Refresh only the progress bar snapshot.
            refreshFocusWidget()
        }
        if (updated.status == "COMPLETE") {
            stopForegroundCompat(remove = false)
            return stopSelfResult(startId)
        }
        return false
    }

    private fun syncPhaseAlarm(session: FocusSession) {
        if (session.status == "RUNNING") schedulePhaseAlarm(session.phaseEndsAtMillis)
        else cancelPhaseAlarm()
    }

    private fun updateNotification(session: FocusSession, nowMillis: Long, alert: Boolean) {
        if (alert && session.alertMethod == "VIBRATION") vibrate()
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION_ID,
            buildNotification(session, alert)
        )
    }

    private suspend fun recordSession(session: FocusSession, endedAtMillis: Long) {
        val remaining = PomodoroEngine.remainingMillis(session, endedAtMillis)
        val partialFocusMinutes = if (session.phase == "FOCUS" && session.status in setOf("RUNNING", "PAUSED")) {
            ((session.phaseDurationMillis - remaining).coerceAtLeast(0L) / 60_000L).toInt()
        } else 0
        val sessionToken = session.sessionToken.ifBlank {
            "legacy-${session.startedAtMillis}-${session.taskTitle.hashCode()}-$endedAtMillis"
        }
        BellTimeApplication.instance.database.focusSessionHistoryDao().insertIfMissing(
            FocusSessionHistory(
                sessionToken = sessionToken,
                startedAtMillis = session.startedAtMillis,
                endedAtMillis = endedAtMillis,
                subjectName = session.subjectName,
                taskTitle = session.taskTitle,
                reminderId = session.reminderId,
                focusMinutes = session.focusRoundsCompleted * session.workMinutes + partialFocusMinutes
            )
        )
    }

    private suspend fun refreshFocusWidget() {
        runCatching {
            com.viknikux.belltime.widget.FocusTimerWidget.refresh(this@FocusTimerService)
        }.onFailure { it.printStackTrace() }
    }

    private fun buildNotification(session: FocusSession?, alert: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val method = session?.alertMethod ?: "NOTIFICATION"
        val tone = session?.alertTone ?: "DEFAULT"
        val channelId = channelId(method, tone)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(channelId, "Focus timer", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pomodoro phase alerts and timer controls"
                val sound = when {
                    method == "VISUAL" || method == "VIBRATION" -> null
                    tone == "ALARM" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    tone == "CHIME" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java)
                .putExtra(ProfileRestartManager.EXTRA_INITIAL_ROUTE, "focus")
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val phase = when (session?.phase) {
            "SHORT_BREAK" -> "Short Break"
            "LONG_BREAK" -> "Long Break"
            else -> "Focus"
        }
        val title = if (session == null) "BellTime Focus Timer" else "$phase · ${session.subjectName}".trimEnd(' ', '·')
        val task = session?.taskTitle.orEmpty()
        
        val remainingMillis = when (session?.status) {
            "RUNNING" -> (session.phaseEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            "PAUSED" -> session.pausedRemainingMillis.coerceAtLeast(0L)
            else -> 0L
        }
        val totalSecs = (remainingMillis / 1000L).coerceAtLeast(0L)
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        val timeText = "${mins}m ${secs}s left"

        val totalDuration = session?.phaseDurationMillis?.coerceAtLeast(1L) ?: 1L
        val elapsed = (totalDuration - remainingMillis).coerceIn(0L, totalDuration)
        val progress = (elapsed.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
        val progressValue = (progress * 1000).toInt()

        val contentText = buildString {
            if (task.isNotBlank()) append("$task • ")
            append(timeText)
        }

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(if (session?.status == "PAUSED") "Paused · $timeText remaining" else contentText)
            .setContentIntent(openIntent)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(session?.status == "RUNNING" || session?.status == "PAUSED")
            .setOnlyAlertOnce(!alert)
            .setShowWhen(true)

        if (session?.status == "RUNNING" || session?.status == "PAUSED") {
            builder.setProgress(1000, progressValue, false)
        }

        if (session?.status == "RUNNING") {
            builder.setWhen(session.phaseEndsAtMillis).setUsesChronometer(true).also {
                // Countdown orientation is API 24+; NotificationCompat ignores it silently below that.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) it.setChronometerCountDown(true)
            }
        } else if (session?.status == "PAUSED") {
            val millis = session.pausedRemainingMillis.coerceAtLeast(0L)
            builder.setWhen(nowPlus(millis)).setUsesChronometer(false)
        }
        if (session?.status == "RUNNING" || session?.status == "PAUSED") {
            builder.addAction(action(
                if (session.status == "RUNNING") "Pause" else "Play",
                if (session.status == "RUNNING") ACTION_PAUSE else ACTION_RESUME
            ))
            builder.addAction(action("Skip", ACTION_SKIP))
            builder.addAction(action("Stop", ACTION_STOP))
        }
        if (session?.status == "COMPLETE") builder.setOngoing(false).setContentTitle("Focus session complete").setContentText(task.ifBlank { session.subjectName })
        return builder.build()
    }

    private fun action(label: String, action: String): NotificationCompat.Action {
        val intent = Intent(this, FocusTimerService::class.java).setAction(action)
        val pending = foregroundServiceIntent(intent, action.hashCode())
        val icon = when (action) {
            ACTION_SKIP -> android.R.drawable.ic_media_next
            ACTION_STOP -> android.R.drawable.ic_menu_close_clear_cancel
            ACTION_PAUSE -> android.R.drawable.ic_media_pause
            else -> android.R.drawable.ic_media_play
        }
        return NotificationCompat.Action.Builder(icon, label, pending).build()
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180), -1))
        else @Suppress("DEPRECATION") vibrator.vibrate(longArrayOf(0, 180, 100, 180), -1)
    }

    private fun schedulePhaseAlarm(atMillis: Long) {
        val alarmManager = getSystemService(AlarmManager::class.java)
        val pending = phaseAlarmPendingIntent()
        runCatching { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending) }
            .onFailure { runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending) } }
    }

    private fun cancelPhaseAlarm() {
        getSystemService(AlarmManager::class.java).cancel(phaseAlarmPendingIntent())
    }

    private fun phaseAlarmPendingIntent(): PendingIntent = foregroundServiceIntent(
        Intent(this, FocusTimerService::class.java).setAction(ACTION_PHASE_ALARM),
        PHASE_ALARM_REQUEST_CODE
    )

    /** [PendingIntent.getForegroundService] is API 26+; fall back to [PendingIntent.getService] below it. */
    private fun foregroundServiceIntent(intent: Intent, requestCode: Int): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(this, requestCode, intent, flags)
        } else {
            @Suppress("DEPRECATION")
            PendingIntent.getService(this, requestCode, intent, flags)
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

    override fun onDestroy() {
        commandLoopJob?.cancel()
        commands.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun channelId(method: String, tone: String) = "focus_${method.lowercase()}_${tone.lowercase()}"
    private fun nowPlus(millis: Long) = System.currentTimeMillis() + millis
    private fun formatMillis(millis: Long): String = "%02d:%02d".format(millis / 60_000L, (millis / 1_000L) % 60)

    companion object {
        const val ACTION_START = "com.viknikux.belltime.focus.START"
        const val ACTION_TOGGLE = "com.viknikux.belltime.focus.TOGGLE"
        const val ACTION_PAUSE = "com.viknikux.belltime.focus.PAUSE"
        const val ACTION_RESUME = "com.viknikux.belltime.focus.RESUME"
        const val ACTION_SKIP = "com.viknikux.belltime.focus.SKIP"
        const val ACTION_STOP = "com.viknikux.belltime.focus.STOP"
        const val ACTION_PHASE_ALARM = "com.viknikux.belltime.focus.PHASE_ALARM"
        private const val NOTIFICATION_ID = 4901
        private const val PHASE_ALARM_REQUEST_CODE = 4902

        fun start(context: Context) = dispatch(context, ACTION_START)
        fun dispatch(context: Context, action: String) {
            val resolvedAction = when (action) {
                "START" -> ACTION_START
                "TOGGLE" -> ACTION_TOGGLE
                "PAUSE" -> ACTION_PAUSE
                "RESUME" -> ACTION_RESUME
                "SKIP" -> ACTION_SKIP
                "STOP" -> ACTION_STOP
                else -> action
            }
            val intent = Intent(context, FocusTimerService::class.java).setAction(resolvedAction)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
