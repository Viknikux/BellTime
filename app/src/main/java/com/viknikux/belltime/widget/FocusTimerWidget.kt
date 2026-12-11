package com.viknikux.belltime.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.R
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.service.FocusTimerService
import com.viknikux.belltime.util.ProfileRestartManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Uses platform RemoteViews so pause/resume replaces the native Chronometer immediately. */
object FocusTimerWidget {
    private const val REQUEST_OPEN = 4900
    private const val REQUEST_PAUSE_TOGGLE = 4901
    private const val REQUEST_SKIP = 4902
    private const val REQUEST_STOP = 4903
    private val refreshMutex = Mutex()

    suspend fun refresh(context: Context) = refreshMutex.withLock {
        try {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, FocusTimerWidgetReceiver::class.java)
            val widgetIds = appWidgetManager.getAppWidgetIds(component)
            if (widgetIds.isEmpty()) return@withLock

            val app = context.applicationContext as? BellTimeApplication
            val db = app?.database ?: runCatching {
                com.viknikux.belltime.data.database.BellTimeDatabase.getDatabase(context.applicationContext)
            }.getOrNull()

            val settings = runCatching { db?.appSettingsDao()?.getSettingsSync() }.getOrNull() ?: AppSettings()
            val session = runCatching {
                db?.focusSessionDao()?.get()
                    ?.takeIf { it.status == "RUNNING" || it.status == "PAUSED" }
            }.getOrNull()

            update(context, widgetIds, session, settings)
        } catch (t: Throwable) {
            android.util.Log.e("FocusTimerWidget", "Error refreshing FocusTimerWidget", t)
            runCatching {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, FocusTimerWidgetReceiver::class.java)
                val widgetIds = appWidgetManager.getAppWidgetIds(component)
                if (widgetIds.isNotEmpty()) {
                    update(context, widgetIds, null, AppSettings())
                }
            }
        }
    }

    private fun update(context: Context, widgetIds: IntArray, session: FocusSession?, settings: AppSettings) {
        if (widgetIds.isEmpty()) return
        val background = resolveBackgroundColor(context, settings)
        val foreground = if (ColorUtils.calculateLuminance(background) > 0.48) Color.BLACK else Color.WHITE
        val softForeground = ColorUtils.setAlphaComponent(foreground, 205)

        val views = RemoteViews(context.packageName, R.layout.widget_focus_timer)
        views.setImageViewResource(R.id.focus_widget_background, R.drawable.widget_focus_background)
        views.setInt(R.id.focus_widget_background, "setColorFilter", background)
        views.setTextColor(R.id.focus_widget_title, foreground)
        views.setTextColor(R.id.focus_widget_metadata, softForeground)
        views.setTextColor(R.id.focus_widget_remaining_label, softForeground)
        views.setTextColor(R.id.focus_widget_static_countdown, foreground)

        val openIntent = Intent(context, MainActivity::class.java)
            .putExtra(ProfileRestartManager.EXTRA_INITIAL_ROUTE, "focus")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        views.setOnClickPendingIntent(
            R.id.focus_widget_root,
            PendingIntent.getActivity(
                context,
                REQUEST_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        val activeSession = session?.takeIf { it.status == "RUNNING" || it.status == "PAUSED" }
        if (activeSession == null) {
            views.setTextViewText(R.id.focus_widget_title, "Focus timer")
            views.setTextViewText(R.id.focus_widget_metadata, "No active session")
            views.setViewVisibility(R.id.focus_widget_remaining_label, View.GONE)
            views.setViewVisibility(R.id.focus_widget_static_countdown, View.GONE)
            views.setViewVisibility(R.id.focus_widget_chronometer, View.GONE)
            views.setViewVisibility(R.id.focus_widget_progress, View.GONE)
            views.setViewVisibility(R.id.focus_widget_controls, View.GONE)
        } else {
            val running = activeSession.status == "RUNNING"
            val remainingMillis = if (running) {
                (activeSession.phaseEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            } else {
                activeSession.pausedRemainingMillis.coerceAtLeast(0L)
            }
            val phase = when (activeSession.phase) {
                "SHORT_BREAK" -> "Short break"
                "LONG_BREAK" -> "Long break"
                else -> "Focus"
            }
            val subject = activeSession.subjectName.takeIf(String::isNotBlank)
            val task = activeSession.taskTitle.takeIf(String::isNotBlank)
            views.setTextViewText(R.id.focus_widget_title, task ?: subject ?: "Focus")
            views.setTextViewText(
                R.id.focus_widget_metadata,
                listOfNotNull(phase, subject?.takeIf { it != task }, if (running) "Running" else "Paused")
                    .distinct()
                    .joinToString(" · ")
            )
            views.setTextColor(R.id.focus_widget_chronometer, foreground)
            views.setTextViewText(R.id.focus_widget_static_countdown, formatRemaining(remainingMillis))
            if (running && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val wallRemaining = (activeSession.phaseEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                val elapsedDeadline = SystemClock.elapsedRealtime() + wallRemaining
                views.setChronometer(R.id.focus_widget_chronometer, elapsedDeadline, "%s", true)
                views.setChronometerCountDown(R.id.focus_widget_chronometer, true)
                views.setViewVisibility(R.id.focus_widget_chronometer, View.VISIBLE)
                views.setViewVisibility(R.id.focus_widget_static_countdown, View.GONE)
                views.setTextViewText(R.id.focus_widget_remaining_label, "Remaining")
            } else {
                views.setViewVisibility(R.id.focus_widget_chronometer, View.GONE)
                views.setViewVisibility(R.id.focus_widget_static_countdown, View.VISIBLE)
                views.setTextViewText(
                    R.id.focus_widget_remaining_label,
                    if (running) "Remaining" else "Paused · remaining"
                )
            }
            views.setViewVisibility(R.id.focus_widget_remaining_label, View.VISIBLE)

            val total = activeSession.phaseDurationMillis.coerceAtLeast(1L)
            val elapsed = (total - remainingMillis).coerceIn(0L, total)
            val progress = ((elapsed * 10_000L) / total).toInt().coerceIn(0, 10_000)
            views.setProgressBar(R.id.focus_widget_progress, 10_000, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val tint = android.content.res.ColorStateList.valueOf(foreground)
                views.setColorStateList(R.id.focus_widget_progress, "setProgressTintList", tint)
                views.setColorStateList(R.id.focus_widget_progress, "setProgressBackgroundTintList", ColorStateListCompat.withAlpha(foreground, 52))
            }

            views.setViewVisibility(R.id.focus_widget_progress, View.VISIBLE)
            views.setViewVisibility(R.id.focus_widget_controls, View.VISIBLE)
            views.setImageViewResource(
                R.id.focus_widget_pause_toggle,
                if (running) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setInt(R.id.focus_widget_pause_toggle, "setColorFilter", foreground)
            views.setContentDescription(
                R.id.focus_widget_pause_toggle,
                if (running) "Pause focus timer" else "Resume focus timer"
            )
            listOf(R.id.focus_widget_skip, R.id.focus_widget_pause_toggle, R.id.focus_widget_stop)
                .forEach { views.setInt(it, "setColorFilter", foreground) }
            views.setOnClickPendingIntent(R.id.focus_widget_skip, servicePendingIntent(context, FocusTimerService.ACTION_SKIP, REQUEST_SKIP))
            // Toggle is resolved against the latest Room row by the service, so a stale icon
            // cannot turn a rapid Resume tap into another Pause command.
            views.setOnClickPendingIntent(R.id.focus_widget_pause_toggle, servicePendingIntent(context, FocusTimerService.ACTION_TOGGLE, REQUEST_PAUSE_TOGGLE))
            views.setOnClickPendingIntent(R.id.focus_widget_stop, servicePendingIntent(context, FocusTimerService.ACTION_STOP, REQUEST_STOP))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(widgetIds, views)
    }

    private fun servicePendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, FocusTimerService::class.java).setAction(action)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        // PendingIntent.getForegroundService is API 26+; below that startService is used.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            @Suppress("DEPRECATION")
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }

    private fun resolveBackgroundColor(context: Context, settings: AppSettings): Int {
        val selected = settings.widgetBackgroundColor.takeUnless { it.isBlank() || it.equals("SYSTEM", true) }
            ?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        val isNight = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val fallbackSurface = if (isNight) Color.rgb(18, 18, 22) else Color.WHITE
        val base = selected ?: systemPrimaryContainer(context, isNight)
        val opacity = settings.opacityWidget.coerceIn(0f, 1f)
        return ColorUtils.compositeColors(ColorUtils.setAlphaComponent(base, (opacity * 255).toInt()), fallbackSurface)
    }

    private fun systemPrimaryContainer(context: Context, isNight: Boolean): Int {
        val colorName = if (isNight) "system_accent1_800" else "system_accent1_100"
        val id = context.resources.getIdentifier(colorName, "color", "android")
        if (id != 0) return runCatching { context.getColor(id) }.getOrDefault(Color.rgb(67, 56, 92))
        return if (isNight) Color.rgb(55, 49, 68) else Color.rgb(231, 222, 249)
    }

    private fun formatRemaining(millis: Long): String {
        val seconds = (millis / 1_000L).toInt().coerceAtLeast(0)
        val hours = seconds / 3_600
        val minutes = seconds % 3_600 / 60
        val remainder = seconds % 60
        return if (hours > 0) "%02d:%02d:%02d".format(hours, minutes, remainder)
        else "%02d:%02d".format(minutes, remainder)
    }
}

class FocusTimerWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                FocusTimerWidget.refresh(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

private object ColorStateListCompat {
    fun withAlpha(color: Int, alpha: Int): android.content.res.ColorStateList =
        android.content.res.ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, alpha.coerceIn(0, 255)))
}
