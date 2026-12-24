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

    val database: BellTimeDatabase
        get() = BellTimeDatabase.getDatabase(this)
    val profilesDatabase: BellTimeProfilesDatabase
        get() = BellTimeProfilesDatabase.getDatabase(this)

    lateinit var scheduleRepository: ScheduleRepository
        private set
    lateinit var periodConfigRepository: PeriodConfigRepository
        private set
    lateinit var subjectRepository: SubjectRepository
        private set
    lateinit var reminderRepository: ReminderRepository
        private set
    lateinit var quickShiftRepository: QuickShiftRepository
        private set
    lateinit var shiftRotationRepository: ShiftRotationRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var calendarDateOverrideRepository: CalendarDateOverrideRepository
        private set
    lateinit var focusSessionRepository: FocusSessionRepository
        private set
    lateinit var scheduleProfileRepository: ScheduleProfileRepository
        private set

    fun refreshRepositories() {
        BellTimeDatabase.resetInstance()
        scheduleRepository = ScheduleRepository(database.scheduleDao())
        periodConfigRepository = PeriodConfigRepository(database.periodConfigDao())
        subjectRepository = SubjectRepository(database.subjectDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        quickShiftRepository = QuickShiftRepository(database.quickShiftDao())
        shiftRotationRepository = ShiftRotationRepository(database.shiftRotationDao())
        settingsRepository = SettingsRepository(database.appSettingsDao())
        calendarDateOverrideRepository = CalendarDateOverrideRepository(database.calendarDateOverrideDao())
        focusSessionRepository = FocusSessionRepository(database.focusSessionDao())
        scheduleProfileRepository = ScheduleProfileRepository(profilesDatabase.scheduleProfileDao())
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        refreshRepositories()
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
                "DARK", "OLED", "OLED_PLUS" -> UiModeManager.MODE_NIGHT_YES
                else -> return
            }
            val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
            val currentMask = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            val alreadyMatches = (nightMode == UiModeManager.MODE_NIGHT_NO && currentMask == android.content.res.Configuration.UI_MODE_NIGHT_NO) ||
                (nightMode == UiModeManager.MODE_NIGHT_YES && currentMask == android.content.res.Configuration.UI_MODE_NIGHT_YES)
            if (!alreadyMatches) {
                uiModeManager.setApplicationNightMode(nightMode)
            }
        }
    }

    companion object {
        lateinit var instance: BellTimeApplication
            private set
    }
}
