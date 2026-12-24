package com.viknikux.belltime.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.service.FocusTimerService
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.ShiftRotation
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.CalendarDateOverrideRepository
import com.viknikux.belltime.data.repository.FocusSessionRepository
import com.viknikux.belltime.data.repository.QuickShiftRepository
import com.viknikux.belltime.data.repository.ReminderRepository
import com.viknikux.belltime.data.repository.ScheduleRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.data.repository.ShiftRotationRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.SchoolDayStatusResolver
import com.viknikux.belltime.util.NonSchoolDayStatus
import com.viknikux.belltime.util.NextSchoolDayResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardReminderItem(
    val reminder: Reminder,
    val classPeriodNumber: Int?
)

data class DashboardUiState(
    val periodState: PeriodState = PeriodState.NoScheduleConfigured,
    val activeShift: Int = 1,
    val todaysSchedule: List<ResolvedScheduleItemWithSubject> = emptyList(),
    val remainingScheduleToday: List<ResolvedScheduleItemWithSubject> = emptyList(),
    val todaysReminders: List<DashboardReminderItem> = emptyList(),
    val quickShiftActive: QuickShift? = null,
    val isLoading: Boolean = false,
    val todayIsoDate: String = "",
    val todayDayOfWeek: Int = 1,
    val nonSchoolDayStatus: NonSchoolDayStatus? = null,
    val focusSession: FocusSession? = null,
    val focusRemainingMillis: Long = 0L,
    val hasAnySchedule: Boolean = false
)

class DashboardViewModel(
    private val scheduleRepository: ScheduleRepository,
    private val periodConfigRepository: PeriodConfigRepository,
    private val subjectRepository: SubjectRepository,
    private val reminderRepository: ReminderRepository,
    private val quickShiftRepository: QuickShiftRepository,
    private val shiftRotationRepository: ShiftRotationRepository,
    private val settingsRepository: SettingsRepository,
    private val calendarDateOverrideRepository: CalendarDateOverrideRepository,
    private val focusSessionRepository: FocusSessionRepository
) : ViewModel() {

    // Ticker flow emitting every 1 second
    private val _tickerFlow: Flow<Long> = flow {
        while (true) {
            emit(DeveloperClock.nowMillis())
            delay(1000L)
        }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        _tickerFlow,
        scheduleRepository.allScheduleItemsWithSubject,
        periodConfigRepository.allPeriodConfigs,
        shiftRotationRepository.shiftRotation,
        quickShiftRepository.allQuickShifts,
        reminderRepository.pendingReminders,
        settingsRepository.settings,
        calendarDateOverrideRepository.allOverrides,
        focusSessionRepository.session
    ) { args ->
        try {
            val nowMillis = args[0] as Long
            @Suppress("UNCHECKED_CAST")
            val allScheduleWithSubjects = args[1] as List<ScheduleItemWithSubject>
            @Suppress("UNCHECKED_CAST")
            val periodConfigs = args[2] as List<PeriodConfig>
            val shiftRotation = args[3] as ShiftRotation?
            @Suppress("UNCHECKED_CAST")
            val quickShifts = args[4] as List<QuickShift>
            @Suppress("UNCHECKED_CAST")
            val reminders = args[5] as List<Reminder>
            val settings = args[6] as com.viknikux.belltime.data.entity.AppSettings?
            @Suppress("UNCHECKED_CAST")
            val dateOverrides = args[7] as List<CalendarDateOverride>
            val focusSession = args[8] as FocusSession?

            val todayIso = TimeUtils.getTodayIsoDate(nowMillis)
            val todayDayOfWeek = TimeUtils.getBellTimeDayOfWeekAt(nowMillis)
            val schoolDays = settings?.activeSchoolDays?.split(',')?.mapNotNull(String::toIntOrNull)?.filter { it in 1..7 }?.toSet()
                ?: setOf(1, 2, 3, 4, 5)
            val nonSchoolStatus = SchoolDayStatusResolver.resolve(
                dayOfWeek = todayDayOfWeek,
                activeDays = schoolDays,
                override = dateOverrides.firstOrNull { it.dateIso == todayIso },
                dateIso = todayIso,
                winterBreakStartIso = settings?.winterBreakStartIso.orEmpty(),
                winterBreakEndIso = settings?.winterBreakEndIso.orEmpty(),
                summerBreakStartIso = settings?.summerBreakStartIso.orEmpty(),
                summerBreakEndIso = settings?.summerBreakEndIso.orEmpty(),
                permanentHolidays = settings?.permanentHolidays.orEmpty()
            )
            val activeShift = ShiftRotationEngine.calculateActiveShift(nowMillis, shiftRotation)

            val quickShiftForToday = quickShifts.firstOrNull { it.dateIso == todayIso }
                ?.let { it.copy(quickShiftMinutes = QuickShift.normalizeOffsetMinutes(it.quickShiftMinutes)) }

            // Filter items for today's day of week & active shift
            val todayItems = allScheduleWithSubjects.filter { itemWithSubject ->
                val item = itemWithSubject.scheduleItem
                item.dayOfWeek == todayDayOfWeek && (item.shiftType == 0 || item.shiftType == activeShift)
            }

            // Keep the first master bell fixed, then adjust class lengths while preserving breaks.
            val adjustedItems = QuickShiftScheduleResolver.resolveItems(
                baseItems = todayItems,
                periodConfigs = periodConfigs,
                quickShift = quickShiftForToday,
                activeShiftType = activeShift
            )

            val isDbEmpty = allScheduleWithSubjects.isEmpty()
            val currentSeconds = TimeUtils.getCurrentSecondsFromMidnight(nowMillis)
            val regularPeriodState = TimeUtils.determineDetailedPeriodStateResolved(
                resolvedItems = adjustedItems,
                currentSeconds = currentSeconds,
                isDatabaseEmpty = isDbEmpty
            )
            val needsNextSchoolDay = nonSchoolStatus != null ||
                (regularPeriodState is PeriodState.OffHours && !regularPeriodState.isBeforeSchool)
            val nextSchoolStart = if (needsNextSchoolDay) NextSchoolDayResolver.resolve(
                nowMillis = nowMillis,
                scheduleItems = allScheduleWithSubjects,
                periodConfigs = periodConfigs,
                shiftRotation = shiftRotation,
                quickShifts = quickShifts,
                activeDays = schoolDays,
                dateOverrides = dateOverrides,
                winterBreakStartIso = settings?.winterBreakStartIso.orEmpty(),
                winterBreakEndIso = settings?.winterBreakEndIso.orEmpty(),
                summerBreakStartIso = settings?.summerBreakStartIso.orEmpty(),
                summerBreakEndIso = settings?.summerBreakEndIso.orEmpty(),
                permanentHolidays = settings?.permanentHolidays.orEmpty()
            ) else null
            val periodState = when {
                // An empty timetable has its own setup prompt on Glance, even on weekends,
                // holidays, or configured breaks. Onboarding dismissal must not hide setup.
                isDbEmpty -> PeriodState.NoScheduleConfigured
                nonSchoolStatus == null -> {
                    if (regularPeriodState is PeriodState.OffHours && !regularPeriodState.isBeforeSchool) {
                        regularPeriodState.copy(
                            schoolStartTomorrowTime = nextSchoolStart?.displayText,
                            nextSchoolDaySubject = nextSchoolStart?.subjectName ?: "No upcoming school day"
                        )
                    } else regularPeriodState
                }
                else -> PeriodState.OffHours(
                    schoolStartTomorrowTime = nextSchoolStart?.displayText,
                    nextSchoolDaySubject = nextSchoolStart?.subjectName ?: nonSchoolStatus.title,
                    isBeforeSchool = false
                )
            }

            val todayReminders = reminders.filter { reminder ->
                TimeUtils.getTodayIsoDate(reminder.dueDateMillis) == todayIso
            }

            val todaysRemindersWithPeriod = todayReminders.map { reminder ->
                val periodNum = reminder.linkedPeriodIndex ?: adjustedItems.firstOrNull { item ->
                    (reminder.subjectId != null && reminder.subjectId == item.subjectId) ||
                    (reminder.subjectId == null && item.subject != null && reminder.title.contains(item.subject.name, ignoreCase = true))
                }?.periodIndex
                DashboardReminderItem(reminder = reminder, classPeriodNumber = periodNum)
            }.sortedWith(compareBy({ it.reminder.isCompleted }, { it.reminder.dueDateMillis }))

            val pendingTodayReminders = todayReminders.filter { !it.isCompleted }
            val matchedScheduleItemIds = computeHighlightedScheduleItemIds(
                items = adjustedItems,
                reminders = pendingTodayReminders
            )

            fun ResolvedScheduleItemWithSubject.withReminderCheck(): ResolvedScheduleItemWithSubject {
                return this.copy(hasReminderDueToday = this.id in matchedScheduleItemIds)
            }

            val remainingToday = adjustedItems.filter { it.endTimeMinutes * 60 > currentSeconds }
                .map { it.withReminderCheck() }

            val todaysScheduleResolved = if (nonSchoolStatus == null) {
                adjustedItems.sortedBy { it.periodIndex }.map { it.withReminderCheck() }
            } else emptyList()

            DashboardUiState(
                periodState = periodState,
                activeShift = activeShift,
                todaysSchedule = todaysScheduleResolved,
                remainingScheduleToday = remainingToday.sortedBy { it.periodIndex },
                todaysReminders = todaysRemindersWithPeriod,
                quickShiftActive = quickShiftForToday,
                isLoading = false,
                todayIsoDate = todayIso,
                todayDayOfWeek = todayDayOfWeek,
                nonSchoolDayStatus = nonSchoolStatus,
                focusSession = focusSession,
                hasAnySchedule = allScheduleWithSubjects.isNotEmpty(),
                focusRemainingMillis = focusSession?.let { session ->
                    when (session.status) {
                        "RUNNING" -> (session.phaseEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                        "PAUSED" -> session.pausedRemainingMillis.coerceAtLeast(0L)
                        else -> 0L
                    }
                } ?: 0L
            )
        } catch (e: Exception) {
            e.printStackTrace()
            DashboardUiState(isLoading = false)
        }
    }.catch { e ->
        e.printStackTrace()
        emit(DashboardUiState(isLoading = false))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState(isLoading = true)
    )

    fun toggleReminderCompletion(reminder: Reminder) {
        viewModelScope.launch {
            try {
                reminderRepository.updateReminder(reminder.copy(isCompleted = !reminder.isCompleted))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearTodayQuickShift() {
        viewModelScope.launch {
            try {
                val todayIso = TimeUtils.getTodayIsoDate()
                quickShiftRepository.deleteQuickShiftForDate(todayIso)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun onFocusAction(context: android.content.Context, action: String) {
        FocusTimerService.dispatch(context, action)
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return DashboardViewModel(
                    app.scheduleRepository,
                    app.periodConfigRepository,
                    app.subjectRepository,
                    app.reminderRepository,
                    app.quickShiftRepository,
                    app.shiftRotationRepository,
                    app.settingsRepository,
                    app.calendarDateOverrideRepository,
                    app.focusSessionRepository
                ) as T
            }
        }
    }
}

/**
 * Resolves exactly which schedule item IDs should be highlighted for pending reminders today.
 * - Period-linked reminders highlight only that exact period slot.
 * - Subject-linked reminders without a period highlight only the first occurrence of that subject.
 * - Unlinked reminders match only by whole-word boundary on subject names (>= 2 chars) to avoid
 *   random substring matches on unrelated classes.
 */
internal fun computeHighlightedScheduleItemIds(
    items: List<ResolvedScheduleItemWithSubject>,
    reminders: List<Reminder>
): Set<Long> {
    if (items.isEmpty() || reminders.isEmpty()) return emptySet()
    val ordered = items.sortedBy { it.periodIndex }
    val matched = mutableSetOf<Long>()

    for (reminder in reminders) {
        when {
            reminder.linkedPeriodIndex != null -> {
                ordered.firstOrNull { item ->
                    item.periodIndex == reminder.linkedPeriodIndex &&
                        (reminder.linkedDayOfWeek == null || reminder.linkedDayOfWeek == item.dayOfWeek) &&
                        (reminder.subjectId == null || reminder.subjectId == item.subjectId)
                }?.let { matched += it.id }
            }
            reminder.subjectId != null -> {
                ordered.firstOrNull { item ->
                    item.subjectId == reminder.subjectId
                }?.let { matched += it.id }
            }
            else -> {
                val title = reminder.title
                ordered.firstOrNull { item ->
                    val name = item.subject?.name?.trim().orEmpty()
                    name.length >= 2 && Regex("\\b${Regex.escape(name)}\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn(title)
                }?.let { matched += it.id }
            }
        }
    }
    return matched
}
