package com.viknikux.belltime.ui.timetable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.repository.QuickShiftRepository
import com.viknikux.belltime.data.repository.CalendarDateOverrideRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.ReminderRepository
import com.viknikux.belltime.data.repository.ScheduleRepository
import com.viknikux.belltime.data.repository.ShiftRotationRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.DeveloperClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CalendarDayState(
    val dateIso: String,
    val dayOfMonth: Int,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val dayOfWeek: Int,
    val hasReminders: Boolean = false,
    val examCount: Int = 0,
    val homeworkCount: Int = 0,
    val otherReminderCount: Int = 0,
    val overrideKind: String? = null,
    val isRecurringOffDay: Boolean = false
)

data class TimetableUiState(
    val viewMode: Int = 0, // 0 = Weekly View, 1 = Interactive Calendar Grid
    val selectedDayOfWeek: Int = TimeUtils.getBellTimeDayOfWeek(),
    val selectedCalendarDateIso: String = TimeUtils.getTodayIsoDate(),
    val calendarYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val calendarMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val calendarMonthName: String = "",
    val calendarDays: List<CalendarDayState> = emptyList(),

    val selectedShiftFilter: Int = 0, // 0 = Active Shift (default), 1 = Shift 1, 2 = Shift 2, 3 = All Shifts
    val allSubjects: List<Subject> = emptyList(),
    val allScheduleItems: List<ResolvedScheduleItemWithSubject> = emptyList(),
    val filteredDayScheduleItems: List<ResolvedScheduleItemWithSubject> = emptyList(),
    val selectedDateReminders: List<Reminder> = emptyList(),
    val selectedDateOverride: CalendarDateOverride? = null,
    val activeShift: Int = 1,
    val activeSchoolDays: Set<Int> = setOf(1, 2, 3, 4, 5)
)

class TimetableViewModel(
    private val scheduleRepository: ScheduleRepository,
    private val periodConfigRepository: PeriodConfigRepository,
    private val subjectRepository: SubjectRepository,
    private val reminderRepository: ReminderRepository,
    private val shiftRotationRepository: ShiftRotationRepository,
    private val quickShiftRepository: QuickShiftRepository,
    private val calendarDateOverrideRepository: CalendarDateOverrideRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _viewMode = MutableStateFlow(0)
    private val _selectedDayOfWeek = MutableStateFlow(TimeUtils.getBellTimeDayOfWeek())
    private val _selectedCalendarDateIso = MutableStateFlow(TimeUtils.getTodayIsoDate())
    private val _selectedShiftFilter = MutableStateFlow(0)

    private val _calendarCal = MutableStateFlow(
        Calendar.getInstance().apply { timeInMillis = DeveloperClock.nowMillis() }
    )

    init {
        viewModelScope.launch {
            DeveloperClock.state.collect {
                val simulatedNow = DeveloperClock.nowMillis()
                _selectedDayOfWeek.value = TimeUtils.getBellTimeDayOfWeekAt(simulatedNow)
                _selectedCalendarDateIso.value = TimeUtils.getTodayIsoDate(simulatedNow)
                _calendarCal.value = Calendar.getInstance().apply { timeInMillis = simulatedNow }
            }
        }
    }

    val uiState: StateFlow<TimetableUiState> = combine(
        _viewMode,
        _selectedDayOfWeek,
        _selectedCalendarDateIso,
        _selectedShiftFilter,
        _calendarCal
    ) { mode, dayOfWeek, selectedDateIso, shiftFilter, cal ->
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val monthNameFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        val monthName = monthNameFormat.format(cal.time)

        TimetableUiState(
            viewMode = mode,
            selectedDayOfWeek = dayOfWeek,
            selectedCalendarDateIso = selectedDateIso,
            selectedShiftFilter = shiftFilter,
            calendarYear = year,
            calendarMonth = month,
            calendarMonthName = monthName
        )
    }.combine(
        combine(
            combine(
                subjectRepository.allSubjects,
                scheduleRepository.allScheduleItemsWithSubject,
                periodConfigRepository.allPeriodConfigs,
                reminderRepository.allReminders,
                shiftRotationRepository.shiftRotation
            ) { subjects, items, periodConfigs, reminders, rotation ->
                Penta(subjects, items, periodConfigs, reminders, rotation)
            },
        quickShiftRepository.allQuickShifts,
            calendarDateOverrideRepository.allOverrides,
            settingsRepository.settings
        ) { base, quickShifts, dateOverrides, settings ->
            Septa(base.subjects, base.items, base.periodConfigs, base.reminders, base.rotation, quickShifts, dateOverrides, settings)
        }
    ) { state, penta ->
        val subjects = penta.subjects
        val items = penta.items
        val periodConfigs = penta.periodConfigs
        val reminders = penta.reminders
        val rotation = penta.rotation
        val quickShifts = penta.quickShifts
        val dateOverrides = penta.dateOverrides
        val schoolDays = (penta.settings as AppSettings?)?.activeSchoolDays
            ?.split(',')?.mapNotNull(String::toIntOrNull)?.filter { it in 1..7 }?.toSet()
            ?: setOf(1, 2, 3, 4, 5)

        val simulatedNow = DeveloperClock.nowMillis()
        val activeShift = ShiftRotationEngine.calculateActiveShift(simulatedNow, rotation)
        val todayIso = TimeUtils.getTodayIsoDate(simulatedNow)
        val todayDayOfWeek = TimeUtils.getBellTimeDayOfWeekAt(simulatedNow)
        val quickShift = quickShifts.firstOrNull { it.dateIso == todayIso }

        val resolutionShift = when (state.selectedShiftFilter) {
            1 -> 1
            2 -> 2
            else -> activeShift
        }
        val normallyResolvedItems = items
            .groupBy { it.scheduleItem.dayOfWeek to it.scheduleItem.shiftType }
            .values
            .flatMap { group ->
                PeriodResolver.resolveItems(
                    items = group,
                    periodConfigs = periodConfigs,
                    activeShiftType = resolutionShift
                )
            }

        val selectedViewIsToday = when (state.viewMode) {
            0 -> state.selectedDayOfWeek == todayDayOfWeek
            else -> state.selectedCalendarDateIso == todayIso
        }
        val selectedShiftIncludesToday = state.selectedShiftFilter == 0 ||
            state.selectedShiftFilter == activeShift || state.selectedShiftFilter == 3
        val resolvedItems = if (selectedViewIsToday && selectedShiftIncludesToday && quickShift != null) {
            val todayActiveItems = items.filter {
                val item = it.scheduleItem
                item.dayOfWeek == todayDayOfWeek && (item.shiftType == 0 || item.shiftType == activeShift)
            }
            val todayActiveIds = todayActiveItems.mapTo(mutableSetOf()) { it.scheduleItem.id }
            val otherItems = normallyResolvedItems.filter { it.scheduleItem.id !in todayActiveIds }
            otherItems + QuickShiftScheduleResolver.resolveItems(
                baseItems = todayActiveItems,
                periodConfigs = periodConfigs,
                quickShift = quickShift,
                activeShiftType = activeShift
            )
        } else {
            normallyResolvedItems
        }

        val todayRemindersList = reminders.filter { reminder ->
            !reminder.isCompleted && TimeUtils.getTodayIsoDate(reminder.dueDateMillis) == todayIso
        }

        val matchedScheduleItemIds = com.viknikux.belltime.ui.dashboard.computeHighlightedScheduleItemIds(
            items = resolvedItems,
            reminders = todayRemindersList
        )

        val resolvedItemsWithReminders = resolvedItems.map { item ->
            item.copy(hasReminderDueToday = item.id in matchedScheduleItemIds)
        }

        val filteredItems = resolvedItemsWithReminders.filter { resolved ->
            val item = resolved.scheduleItem
            val matchesDay = item.dayOfWeek == state.selectedDayOfWeek
            val matchesShift = when (state.selectedShiftFilter) {
                0 -> item.shiftType == 0 || item.shiftType == activeShift
                1 -> item.shiftType == 0 || item.shiftType == 1
                2 -> item.shiftType == 0 || item.shiftType == 2
                3 -> true // All Shifts
                else -> item.shiftType == 0 || item.shiftType == activeShift
            }
            matchesDay && matchesShift
        }.sortedBy { it.periodIndex }

        val calendarDays = generateCalendarDays(state.calendarYear, state.calendarMonth, reminders, dateOverrides, schoolDays)

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val selectedReminders = reminders.filter { reminder ->
            sdf.format(Date(reminder.dueDateMillis)) == state.selectedCalendarDateIso
        }

        state.copy(
            allSubjects = subjects,
            allScheduleItems = resolvedItemsWithReminders,
            filteredDayScheduleItems = filteredItems,
            selectedDateReminders = selectedReminders,
            selectedDateOverride = dateOverrides.firstOrNull { it.dateIso == state.selectedCalendarDateIso },
            calendarDays = calendarDays,
            activeShift = activeShift,
            activeSchoolDays = schoolDays
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TimetableUiState()
    )

    fun setViewMode(mode: Int) {
        _viewMode.value = mode
    }

    fun setSelectedDayOfWeek(dayOfWeek: Int) {
        _selectedDayOfWeek.value = dayOfWeek.coerceIn(1, 7)
    }

    fun setSelectedShiftFilter(shiftFilter: Int) {
        _selectedShiftFilter.value = shiftFilter.coerceIn(0, 3)
    }

    fun setSelectedCalendarDate(dateIso: String) {
        _selectedCalendarDateIso.value = dateIso
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            sdf.parse(dateIso)?.let { date ->
                val c = Calendar.getInstance()
                c.time = date
                _selectedDayOfWeek.value = TimeUtils.getBellTimeDayOfWeek(c.get(Calendar.DAY_OF_WEEK))
            }
        } catch (e: Exception) {
            // keep current day
        }
    }

    fun changeMonth(monthDelta: Int) {
        val newCal = _calendarCal.value.clone() as Calendar
        newCal.add(Calendar.MONTH, monthDelta)
        _calendarCal.value = newCal
    }

    fun saveCalendarOverride(dateIso: String, kind: String?, note: String) {
        viewModelScope.launch {
            if (kind == null) calendarDateOverrideRepository.delete(dateIso)
            else if (kind == "HOLIDAY" || kind == "ABSENT") {
                calendarDateOverrideRepository.save(CalendarDateOverride(dateIso = dateIso, kind = kind, note = note.trim()))
            }
            refreshWidgets()
        }
    }

    fun deleteScheduleItem(slotId: Long) {
        viewModelScope.launch {
            try {
                scheduleRepository.deleteScheduleItemById(slotId)
                refreshWidgets()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun deleteSubject(subjectId: Long) {
        viewModelScope.launch {
            try {
                subjectRepository.deleteSubjectById(subjectId)
                refreshWidgets()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun saveSubject(subject: Subject) {
        viewModelScope.launch {
            try {
                if (subject.id == 0L) {
                    subjectRepository.insertSubject(subject)
                } else {
                    subjectRepository.updateSubject(subject)
                    syncSubjectInTodayQuickShift(subject)
                }
                refreshWidgets()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private suspend fun syncSubjectInTodayQuickShift(subject: Subject) {
        val todayIso = TimeUtils.getTodayIsoDate(DeveloperClock.nowMillis())
        val quickShift = quickShiftRepository.getQuickShiftForDateSync(todayIso) ?: return
        val json = quickShift.overrideScheduleJson?.takeIf { it.isNotBlank() } ?: return
        val updatedJson = runCatching {
            val root = org.json.JSONObject(json)
            val subjectsArr = root.optJSONArray("subjects") ?: return@runCatching null
            var changed = false
            for (i in 0 until subjectsArr.length()) {
                val obj = subjectsArr.optJSONObject(i) ?: continue
                val idMatches = obj.optString("id") == subject.id.toString()
                if (idMatches) {
                    obj.put("name", subject.name)
                    obj.put("colorHex", subject.colorHex)
                    obj.put("classroom", subject.classroom)
                    obj.put("teacher", subject.teacher)
                    obj.put("note", subject.note)
                    changed = true
                }
            }
            if (changed) root.toString() else null
        }.getOrNull() ?: return
        quickShiftRepository.saveQuickShiftForDate(quickShift.copy(overrideScheduleJson = updatedJson))
    }

    fun saveScheduleSlot(item: ScheduleItem) {
        viewModelScope.launch {
            try {
                if (item.id == 0L) {
                    scheduleRepository.insertScheduleItem(item)
                } else {
                    scheduleRepository.updateScheduleItem(item)
                }
                refreshWidgets()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun addScheduleSlot(subjectId: Long, dayOfWeek: Int, periodIndex: Int, shiftType: Int) {
        saveScheduleSlot(
            ScheduleItem(
                dayOfWeek = dayOfWeek,
                subjectId = subjectId,
                periodIndex = periodIndex.coerceAtLeast(1),
                shiftType = shiftType
            )
        )
    }

    fun addSubjectAndSchedule(subject: Subject, dayOfWeek: Int, periodIndex: Int, shiftType: Int) {
        viewModelScope.launch {
            try {
                val subjectId = subjectRepository.insertSubject(subject)
                scheduleRepository.insertScheduleItem(
                    ScheduleItem(
                        dayOfWeek = dayOfWeek,
                        subjectId = subjectId,
                        periodIndex = periodIndex.coerceAtLeast(1),
                        shiftType = shiftType
                    )
                )
                refreshWidgets()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun swapClassContent(first: ScheduleItem, second: ScheduleItem) {
        viewModelScope.launch {
            runCatching { scheduleRepository.swapScheduleItems(first, second) }
                .onFailure { it.printStackTrace() }
                .onSuccess { refreshWidgets() }
        }
    }

    private fun refreshWidgets() {
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    private fun generateCalendarDays(year: Int, month: Int, reminders: List<Reminder>, overrides: List<CalendarDateOverride>, schoolDays: Set<Int>): List<CalendarDayState> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)

        val todayIso = TimeUtils.getTodayIsoDate()
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)

        val leadingEmpty = when (firstDayOfWeek) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }

        val days = mutableListOf<CalendarDayState>()

        val prevCal = cal.clone() as Calendar
        prevCal.add(Calendar.MONTH, -1)
        val prevMax = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (i in (prevMax - leadingEmpty + 1)..prevMax) {
            prevCal.set(Calendar.DAY_OF_MONTH, i)
            val dateIso = String.format(Locale.getDefault(), "%04d-%02d-%02d", prevCal.get(Calendar.YEAR), prevCal.get(Calendar.MONTH) + 1, i)
            val day = TimeUtils.getBellTimeDayOfWeek(prevCal.get(Calendar.DAY_OF_WEEK))
            days.add(CalendarDayState(dateIso, i, isCurrentMonth = false, isToday = dateIso == todayIso, dayOfWeek = day, isRecurringOffDay = day !in schoolDays))
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val dateIso = sdf.format(cal.time)
            val dayOfWeek = TimeUtils.getBellTimeDayOfWeek(cal.get(Calendar.DAY_OF_WEEK))

            val dayReminders = reminders.filter { reminder ->
                sdf.format(Date(reminder.dueDateMillis)) == dateIso
            }

            val examCount = dayReminders.count { it.type == ReminderType.EXAM }
            val homeworkCount = dayReminders.count { it.type == ReminderType.HOMEWORK }
            val otherCount = dayReminders.count { it.type != ReminderType.EXAM && it.type != ReminderType.HOMEWORK }

            days.add(
                CalendarDayState(
                    dateIso = dateIso,
                    dayOfMonth = day,
                    isCurrentMonth = true,
                    isToday = dateIso == todayIso,
                    dayOfWeek = dayOfWeek,
                    hasReminders = dayReminders.isNotEmpty(),
                    examCount = examCount,
                    homeworkCount = homeworkCount,
                    otherReminderCount = otherCount,
                    overrideKind = overrides.firstOrNull { it.dateIso == dateIso }?.kind,
                    isRecurringOffDay = dayOfWeek !in schoolDays
                )
            )
        }

        val trailingEmpty = (7 - (days.size % 7)) % 7
        val nextCal = cal.clone() as Calendar
        nextCal.set(Calendar.DAY_OF_MONTH, 1)
        nextCal.add(Calendar.MONTH, 1)
        for (i in 1..trailingEmpty) {
            nextCal.set(Calendar.DAY_OF_MONTH, i)
            val dateIso = String.format(Locale.getDefault(), "%04d-%02d-%02d", nextCal.get(Calendar.YEAR), nextCal.get(Calendar.MONTH) + 1, i)
            val day = TimeUtils.getBellTimeDayOfWeek(nextCal.get(Calendar.DAY_OF_WEEK))
            days.add(CalendarDayState(dateIso, i, isCurrentMonth = false, isToday = dateIso == todayIso, dayOfWeek = day, isRecurringOffDay = day !in schoolDays))
        }

        return days
    }

    private data class Penta<A, B, C, D, E>(
        val subjects: A,
        val items: B,
        val periodConfigs: C,
        val reminders: D,
        val rotation: E
    )

    private data class Septa<A, B, C, D, E, F, G>(
        val subjects: A,
        val items: B,
        val periodConfigs: C,
        val reminders: D,
        val rotation: E,
        val quickShifts: List<QuickShift>,
        val dateOverrides: F,
        val settings: G
    )

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return TimetableViewModel(
                    app.scheduleRepository,
                    app.periodConfigRepository,
                    app.subjectRepository,
                    app.reminderRepository,
                    app.shiftRotationRepository,
                    app.quickShiftRepository,
                    app.calendarDateOverrideRepository,
                    app.settingsRepository
                ) as T
            }
        }
    }
}
