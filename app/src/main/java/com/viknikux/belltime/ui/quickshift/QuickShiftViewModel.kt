package com.viknikux.belltime.ui.quickshift

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.QuickShiftRepository
import com.viknikux.belltime.data.repository.ScheduleRepository
import com.viknikux.belltime.data.repository.ShiftRotationRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.DeveloperClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** A schedule entry carries class identity and order only; period times are resolved for display. */
data class AdjustablePeriodItem(
    val tempId: Long,
    val subjectId: Long,
    val subjectName: String,
    val subjectColorHex: String,
    val classroom: String,
    val teacher: String,
    val periodIndex: Int
)

data class QuickShiftPreviewItem(
    val classItem: AdjustablePeriodItem,
    val startTimeMinutes: Int,
    val endTimeMinutes: Int
)

data class QuickShiftUiState(
    val todayIsoDate: String = TimeUtils.getTodayIsoDate(),
    val quickShiftMinutes: Int = 0,
    val periodItems: List<QuickShiftPreviewItem> = emptyList(),
    val availableSubjects: List<Subject> = emptyList(),
    val hasActiveQuickShift: Boolean = false,
    val hasCustomSchedule: Boolean = false,
    val statusMessage: String = ""
)

class QuickShiftViewModel(
    private val quickShiftRepository: QuickShiftRepository,
    private val scheduleRepository: ScheduleRepository,
    private val periodConfigRepository: PeriodConfigRepository,
    private val subjectRepository: SubjectRepository,
    private val shiftRotationRepository: ShiftRotationRepository
) : ViewModel() {

    private val _quickShiftMinutes = MutableStateFlow<Int?>(null)
    private val _customPeriodItems = MutableStateFlow<List<AdjustablePeriodItem>?>(null)
    private val _statusMessage = MutableStateFlow("")
    private val saveMutex = Mutex()

    private val scheduleData = combine(
        scheduleRepository.allScheduleItemsWithSubject,
        periodConfigRepository.allPeriodConfigs,
        shiftRotationRepository.shiftRotation,
        quickShiftRepository.allQuickShifts,
        subjectRepository.allSubjects
    ) { itemsWithSub, periodConfigs, rotation, quickShifts, subjects ->
        Penta(itemsWithSub, periodConfigs, rotation, quickShifts, subjects)
    }.combine(DeveloperClock.state) { penta, _ -> penta }

    val uiState: StateFlow<QuickShiftUiState> = scheduleData.combine(
        combine(_quickShiftMinutes, _customPeriodItems) { offset, custom -> offset to custom }
    ) { penta, (offsetOverride, customItems) ->
        val nowMillis = DeveloperClock.nowMillis()
        val todayIso = TimeUtils.getTodayIsoDate(nowMillis)
        val todayDayOfWeek = TimeUtils.getBellTimeDayOfWeekAt(nowMillis)
        val activeShift = ShiftRotationEngine.calculateActiveShift(nowMillis, penta.rotation)
        val todayQuickShift = penta.quickShifts.firstOrNull { it.dateIso == todayIso }
        val quickShiftMinutes = QuickShift.normalizeOffsetMinutes(
            offsetOverride ?: todayQuickShift?.quickShiftMinutes ?: 0
        )

        val baseTodaySchedule = penta.itemsWithSub.filter {
            val item = it.scheduleItem
            item.dayOfWeek == todayDayOfWeek && (item.shiftType == 0 || item.shiftType == activeShift)
        }.sortedBy { it.scheduleItem.periodIndex }

        val storedCustomItems = todayQuickShift?.overrideScheduleJson
            ?.takeIf { it.isNotBlank() }
            ?.let { parseOverrideJsonToAdjustable(it, penta.subjects) }

        val classItems = customItems ?: storedCustomItems ?: baseTodaySchedule.mapIndexed { index, row ->
            val scheduleItem = row.scheduleItem
            val subject = row.subject
            AdjustablePeriodItem(
                tempId = scheduleItem.id.takeIf { it > 0 } ?: (index + 1).toLong(),
                subjectId = subject?.id ?: scheduleItem.subjectId,
                subjectName = subject?.name ?: "Subject #${scheduleItem.subjectId}",
                subjectColorHex = subject?.colorHex ?: "#3F51B5",
                classroom = scheduleItem.classroom.ifBlank { subject?.classroom.orEmpty() },
                teacher = subject?.teacher.orEmpty(),
                periodIndex = scheduleItem.periodIndex.coerceAtLeast(1)
            )
        }

        val resolvedTimes = PeriodResolver.resolvePeriodSequence(
            periodNumbers = classItems.map { it.periodIndex.coerceAtLeast(1) },
            shiftType = activeShift,
            periodConfigs = penta.periodConfigs,
            quickShiftOffsetMinutes = quickShiftMinutes,
            activeShiftType = activeShift
        )
        val periods = classItems.zip(resolvedTimes) { item, (start, end) ->
            val slotNumber = item.periodIndex.coerceAtLeast(1)
            QuickShiftPreviewItem(
                classItem = item.copy(periodIndex = slotNumber),
                startTimeMinutes = start,
                endTimeMinutes = end
            )
        }

        QuickShiftUiState(
            todayIsoDate = todayIso,
            quickShiftMinutes = quickShiftMinutes,
            periodItems = periods,
            availableSubjects = penta.subjects,
            hasActiveQuickShift = todayQuickShift != null,
            hasCustomSchedule = customItems != null || storedCustomItems != null,
            statusMessage = _statusMessage.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = QuickShiftUiState()
    )

    fun previewQuickShiftMinutes(minutes: Int) {
        _quickShiftMinutes.value = QuickShift.normalizeOffsetMinutes(minutes)
    }

    fun setQuickShiftMinutes(minutes: Int) {
        val exactMinutes = QuickShift.normalizeOffsetMinutes(minutes)
        _quickShiftMinutes.value = exactMinutes
        val customItems = currentCustomItems()
        if (customItems != null) _customPeriodItems.value = customItems
        persistQuickShift(customItems, exactMinutes)
    }

    fun movePeriodUp(index: Int) {
        val current = editableItems().toMutableList()
        if (index in 1 until current.size) {
            val moved = current.removeAt(index)
            current.add(index - 1, moved)
            saveCustomItems(current)
        }
    }

    fun movePeriodDown(index: Int) {
        val current = editableItems().toMutableList()
        if (index in 0 until current.lastIndex) {
            val moved = current.removeAt(index)
            current.add(index + 1, moved)
            saveCustomItems(current)
        }
    }

    fun removePeriod(index: Int) {
        val current = editableItems().toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            saveCustomItems(current)
        }
    }

    fun addTempPeriodForToday(subject: Subject) {
        val current = editableItems().toMutableList()
        current.add(
            AdjustablePeriodItem(
                tempId = System.currentTimeMillis(),
                subjectId = subject.id,
                subjectName = subject.name,
                subjectColorHex = subject.colorHex,
                classroom = subject.classroom,
                teacher = subject.teacher,
                periodIndex = (current.maxOfOrNull { it.periodIndex } ?: 0) + 1
            )
        )
        saveCustomItems(current)
    }

    fun applyTodayQuickShift(onSuccess: (() -> Unit)? = null) {
        val customItems = currentCustomItems()
        if (customItems != null) _customPeriodItems.value = customItems
        persistQuickShift(customItems, uiState.value.quickShiftMinutes, onSuccess)
    }

    fun resetTodayQuickShift(onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            saveMutex.withLock {
                val todayIso = TimeUtils.getTodayIsoDate()
                quickShiftRepository.deleteQuickShiftForDate(todayIso)
                _quickShiftMinutes.value = null
                _customPeriodItems.value = null
                GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
                _statusMessage.value = "Reset to standard timetable!"
                onSuccess?.invoke()
            }
        }
    }

    private fun editableItems(): List<AdjustablePeriodItem> =
        _customPeriodItems.value ?: uiState.value.periodItems.map { it.classItem }

    private fun currentCustomItems(): List<AdjustablePeriodItem>? =
        _customPeriodItems.value ?: uiState.value
            .takeIf { it.hasCustomSchedule }
            ?.periodItems
            ?.map { it.classItem }

    private fun saveCustomItems(items: List<AdjustablePeriodItem>) {
        val ordered = items.mapIndexed { index, item ->
            // The visible list position owns the slot. Removing a class vacates its
            // slot and shifts the later classes into the remaining consecutive slots.
            item.copy(periodIndex = index + 1)
        }
        _customPeriodItems.value = ordered
        persistQuickShift(ordered, _quickShiftMinutes.value ?: uiState.value.quickShiftMinutes)
    }

    private fun persistQuickShift(
        customItems: List<AdjustablePeriodItem>?,
        quickShiftMinutes: Int,
        onSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            saveMutex.withLock {
                val todayIso = TimeUtils.getTodayIsoDate()
                val exactMinutes = QuickShift.normalizeOffsetMinutes(quickShiftMinutes)
                if (customItems == null && exactMinutes == 0) {
                    quickShiftRepository.deleteQuickShiftForDate(todayIso)
                    _statusMessage.value = "Cleared quick shift override."
                } else {
                    val quickShift = QuickShift(
                        dateIso = todayIso,
                        overrideScheduleJson = customItems?.let(::buildOverrideScheduleJson),
                        quickShiftMinutes = exactMinutes
                    )
                    quickShiftRepository.saveQuickShiftForDate(quickShift)
                    _statusMessage.value = "Updated today's schedule!"
                }
                GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
                // The database flow is authoritative after a successful write. Keeping these
                // draft overrides alive makes an external reset on Glance look stale until reopen.
                if (_quickShiftMinutes.value == exactMinutes) _quickShiftMinutes.value = null
                if (_customPeriodItems.value == customItems) _customPeriodItems.value = null
                onSuccess?.invoke()
            }
        }
    }

    /** Saves only class identity and order; timestamps are always resolved from the master schedule. */
    private fun buildOverrideScheduleJson(items: List<AdjustablePeriodItem>): String {
        val root = JSONObject()
        val subjectsArr = JSONArray()
        items.distinctBy { it.subjectId }.forEach { item ->
            subjectsArr.put(JSONObject().apply {
                put("id", item.subjectId.toString())
                put("name", item.subjectName)
                put("colorHex", item.subjectColorHex)
                put("classroom", item.classroom)
                put("teacher", item.teacher)
            })
        }
        root.put("subjects", subjectsArr)

        val itemsArr = JSONArray()
        val dayOfWeek = TimeUtils.getBellTimeDayOfWeek()
        items.forEach { item ->
            itemsArr.put(JSONObject().apply {
                put("subjectName", item.subjectName)
                put("subjectId", item.subjectId.toString())
                put("classroom", item.classroom)
                put("dayOfWeek", dayOfWeek)
                put("periodIndex", item.periodIndex)
                put("periodNumber", item.periodIndex)
                put("shiftType", 0)
            })
        }
        root.put("scheduleItems", itemsArr)
        return root.toString()
    }

    private fun parseOverrideJsonToAdjustable(
        jsonStr: String,
        subjects: List<Subject>
    ): List<AdjustablePeriodItem>? {
        return try {
            val rows = QuickShiftScheduleResolver.parseOverrideItems(jsonStr) ?: return null
            rows.mapIndexed { index, row ->
                val item = row.scheduleItem
                val subject = row.subject ?: subjects.firstOrNull { it.id == item.subjectId }
                AdjustablePeriodItem(
                    tempId = item.id.takeIf { it > 0 } ?: (index + 1).toLong(),
                    subjectId = item.subjectId,
                    subjectName = subject?.name ?: "Subject #${item.subjectId}",
                    subjectColorHex = subject?.colorHex ?: "#3F51B5",
                    classroom = item.classroom.ifBlank { subject?.classroom.orEmpty() },
                    teacher = subject?.teacher.orEmpty(),
                    periodIndex = item.periodIndex.coerceAtLeast(1)
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private data class Penta<A, B, C, D, E>(
        val itemsWithSub: A,
        val periodConfigs: B,
        val rotation: C,
        val quickShifts: D,
        val subjects: E
    )

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return QuickShiftViewModel(
                    app.quickShiftRepository,
                    app.scheduleRepository,
                    app.periodConfigRepository,
                    app.subjectRepository,
                    app.shiftRotationRepository
                ) as T
            }
        }
    }
}
