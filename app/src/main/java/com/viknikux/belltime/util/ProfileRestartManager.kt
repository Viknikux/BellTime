package com.viknikux.belltime.util

import android.content.Context
import android.content.Intent
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.receiver.GlanceUpdateReceiver

object ProfileRestartManager {
    const val EXTRA_INITIAL_ROUTE = "com.viknikux.belltime.extra.INITIAL_ROUTE"

    /** Refreshes repositories for the active profile and cleanly relaunches MainActivity without killing the process. */
    fun restart(context: Context, initialRoute: String? = null) {
        val appContext = context.applicationContext ?: context
        (appContext as? BellTimeApplication)?.refreshRepositories()
        runCatching {
            GlanceUpdateReceiver.scheduleNextAlarm(appContext)
            GlanceUpdateReceiver.enqueueUpdate(appContext)
        }
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (initialRoute != null) putExtra(EXTRA_INITIAL_ROUTE, initialRoute)
        }
        appContext.startActivity(launchIntent)
    }
}
