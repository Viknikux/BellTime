package com.viknikux.belltime.widget

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.R

/** Tracks the next published boundary so a missed refresh cannot leave a stale clock indefinitely. */
internal object WidgetSyncGuard {
    private const val PREFS = "widget_sync_guard"
    private const val BOUNDARY = "boundary"
    private const val NEXT_SUBJECT = "next_subject"
    private const val NEXT_ROOM = "next_room"
    private const val NEXT_START = "next_start"
    private const val DAY_SCHEDULE_JSON = "day_schedule_json"
    private const val CHANNEL = "widget_sync_errors"
    private const val NOTIFICATION_ID = 7304
    const val GRACE_MILLIS = 30_000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordBoundary(context: Context, boundary: Long?) {
        prefs(context).edit().putLong(BOUNDARY, boundary ?: 0L).apply()
    }

    fun recordNextClass(context: Context, subject: String?, room: String?, startTime: String?) {
        prefs(context).edit()
            .putString(NEXT_SUBJECT, subject.orEmpty())
            .putString(NEXT_ROOM, room.orEmpty())
            .putString(NEXT_START, startTime.orEmpty())
            .apply()
    }

    fun recordDaySchedule(context: Context, json: String) {
        prefs(context).edit().putString(DAY_SCHEDULE_JSON, json).apply()
    }

    fun missedBoundary(context: Context, now: Long): Boolean {
        val boundary = prefs(context).getLong(BOUNDARY, 0L)
        return WidgetTransitionPlanner.isSyncOverdue(boundary, now, GRACE_MILLIS)
    }

    fun hideAndNotify(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, BellTimeWidgetReceiver::class.java))
        if (ids.isEmpty()) return
        val p = prefs(context)
        val nextSubject = p.getString(NEXT_SUBJECT, "").orEmpty()
        val nextRoom = p.getString(NEXT_ROOM, "").orEmpty()
        val nextStart = p.getString(NEXT_START, "").orEmpty()
        val nextLine = if (nextSubject.isNotBlank()) {
            listOfNotNull(
                "Next: $nextSubject",
                nextRoom.takeIf(String::isNotBlank),
                nextStart.takeIf(String::isNotBlank)
            ).joinToString(" · ")
        } else {
            "Tap to refresh BellTime"
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            val fallback = RemoteViews(context.packageName, R.layout.widget_break_fallback).apply {
                setTextViewText(R.id.widget_break_fallback_title, "Break")
                setTextViewText(R.id.widget_break_fallback_subtitle, "Waiting for schedule sync")
                setTextViewText(R.id.widget_break_fallback_next, nextLine)
                setOnClickPendingIntent(R.id.widget_break_fallback_root, open)
            }
            manager.updateAppWidget(ids, fallback)
        }.onFailure { Log.e("WidgetSync", "Unable to show fallback widget", it) }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching {
            val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                notifications.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Widget sync", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            notifications.notify(NOTIFICATION_ID, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_bell_status_bar)
                .setContentTitle("Widget sync failed")
                .setContentText("Open BellTime to refresh the class widget.")
                .setContentIntent(open).setAutoCancel(true).build())
        }.onFailure { Log.e("WidgetSync", "Unable to notify about widget sync", it) }
    }

    fun recovered(context: Context) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
    }
}
