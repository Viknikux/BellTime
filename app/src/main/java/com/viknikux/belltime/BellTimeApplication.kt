package com.viknikux.belltime

import android.app.Application
import android.app.UiModeManager
import android.os.Build
import com.viknikux.belltime.data.database.BellTimeDatabase
import com.viknikux.belltime.data.database.BellTimeProfilesDatabase
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.CalendarDateOverrideRepository
import com.viknikux.belltime.data.repository.FocusSessionRepository
import com.viknikux.belltime.data.repository.QuickShiftRepository
import com.viknikux.belltime.data.repository.ReminderRepository
import com.viknikux.belltime.data.repository.ScheduleProfileRepository
import com.viknikux.belltime.data.repository.ScheduleRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.data.repository.ShiftRotationRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.ReminderAlarmScheduler
import com.viknikux.belltime.widget.FocusTimerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class BellTimeApplication : Application() {

    val database by lazy { BellTimeDatabase.getDatabase(this) }
    val profilesDatabase by lazy { BellTimeProfilesDatabase.getDatabase(this) }
    val scheduleRepository by lazy { ScheduleRepository(database.scheduleDao()) }
    val periodConfigRepository by lazy { PeriodConfigRepository(database.periodConfigDao()) }
    val subjectRepository by lazy { SubjectRepository(database.subjectDao()) }
    val reminderRepository by lazy { ReminderRepository(database.reminderDao()) }
    val quickShiftRepository by lazy { QuickShiftRepository(database.quickShiftDao()) }
    val shiftRotationRepository by lazy { ShiftRotationRepository(database.shiftRotationDao()) }
    val settingsRepository by lazy { SettingsRepository(database.appSettingsDao()) }
    val calendarDateOverrideRepository by lazy { CalendarDateOverrideRepository(database.calendarDateOverrideDao()) }
    val focusSessionRepository by lazy { FocusSessionRepository(database.focusSessionDao()) }
    val scheduleProfileRepository by lazy { ScheduleProfileRepository(profilesDatabase.scheduleProfileDao()) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        DeveloperClock.initialize(this)
        applySavedSplashNightMode()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            combine(
                reminderRepository.allReminders,
                settingsRepository.settings,
                calendarDateOverrideRepository.allOverrides
            ) { reminders, settings, overrides -> Triple(reminders, settings, overrides) }
                .collect { (reminders, settings, overrides) ->
                    ReminderAlarmScheduler.sync(this@BellTimeApplication, reminders, settings, overrides)
                }
        }
        // Keep the Focus widget tied to the authoritative Room row, including updates made
        // by the screen, foreground service, imports, or any future timer controls.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            combine(focusSessionRepository.session, settingsRepository.settings) { _, _ -> Unit }
                .collect { runCatching { FocusTimerWidget.refresh(this@BellTimeApplication) } }
        }
        try {
            GlanceUpdateReceiver.scheduleNextAlarm(this)
            GlanceUpdateReceiver.enqueueUpdate(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun applySavedSplashNightMode() {
        val mode = getSharedPreferences("belltime_theme", MODE_PRIVATE).getString("display_mode", "SYSTEM")
            ?.uppercase() ?: "SYSTEM"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val nightMode = when (mode) {
                "LIGHT" -> UiModeManager.MODE_NIGHT_NO
                "DARK", "OLED" -> UiModeManager.MODE_NIGHT_YES
                else -> UiModeManager.MODE_NIGHT_AUTO
            }
            getSystemService(UiModeManager::class.java)?.setApplicationNightMode(nightMode)
        }
    }

    companion object {
        lateinit var instance: BellTimeApplication
            private set
    }
}
