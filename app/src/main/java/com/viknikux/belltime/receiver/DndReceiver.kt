package com.viknikux.belltime.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.automation.DndAutomationManager
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.DeveloperClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DndReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (DeveloperClock.state.value.enabled) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = BellTimeApplication.instance.database
                val settings = database.appSettingsDao().getSettingsSync() ?: AppSettings()
                if (!settings.isDndAutoEnabled) {
                    pendingResult.finish()
                    return@launch
                }

                val todayDow = TimeUtils.getBellTimeDayOfWeek()
                val activeRotation = database.shiftRotationDao().getShiftRotationSync()
                val currentShift = ShiftRotationEngine.calculateActiveShift(System.currentTimeMillis(), activeRotation)

                val itemsWithSubject = database.scheduleDao().getScheduleForDayAndShiftWithSubjectSync(todayDow, currentShift)
                val periodConfigs = database.periodConfigDao().getAllPeriodConfigsSync()
                val quickShift = database.quickShiftDao().getQuickShiftForDateSync(TimeUtils.getTodayIsoDate())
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
                DndAutomationManager.applyAutomation(context, isSchoolActive, settings)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
