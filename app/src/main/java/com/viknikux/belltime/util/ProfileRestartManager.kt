package com.viknikux.belltime.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import com.viknikux.belltime.MainActivity

object ProfileRestartManager {
    const val EXTRA_INITIAL_ROUTE = "com.viknikux.belltime.extra.INITIAL_ROUTE"

    private const val REQUEST_CODE = 7412
    private const val RESTART_DELAY_MILLIS = 500L

    /** Starts a clean app process so no repository or Room singleton can keep the old profile. */
    fun restart(context: Context, initialRoute: String? = null) {
        val appContext = context.applicationContext ?: context
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (initialRoute != null) putExtra(EXTRA_INITIAL_ROUTE, initialRoute)
        }
        val restartPendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.set(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + RESTART_DELAY_MILLIS,
            restartPendingIntent
        )
        Process.killProcess(Process.myPid())
    }
}
