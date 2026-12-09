package com.viknikux.belltime.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.ScheduleRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.AiScheduleParser
import com.viknikux.belltime.util.TimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class ImportDialogState {
    data class Success(val subjectsCount: Int, val itemsCount: Int) : ImportDialogState()
    data class Error(val message: String) : ImportDialogState()
}

data class OnboardingUiState(
    val selectedTab: Int = 0, // 0 = AI Import, 1 = Manual Builder
    val jsonInput: String = "",
    val statusMessage: String = "",
    val isLoading: Boolean = false,
    val existingSubjects: List<Subject> = emptyList(),
    val existingScheduleItems: List<ResolvedScheduleItemWithSubject> = emptyList(),
    val masterPeriodConfigs: List<PeriodConfig> = emptyList(),
    val importDialogState: ImportDialogState? = null,
    val shiftWarningDismissed: Boolean = false,

    // Manual subject entry state
    val newSubjectName: String = "",
    val newSubjectColorHex: String = "#3F51B5",
    val newSubjectClassroom: String = "",
    val newSubjectTeacher: String = "",
    val newSubjectNote: String = "",

    // Master Bell Schedule editor state
    val masterBellShift: Int = 1, // 1 = Shift 1, 2 = Shift 2
    val newMasterPeriodNumber: Int = 1,
    val newMasterStartTimeStr: String = "08:00 AM",
    val newMasterEndTimeStr: String = "08:45 AM",

    // Manual schedule slot state
    val newSlotDayOfWeek: Int = 1,
    val newSlotSubjectId: Long = 0L,
    val newSlotStartTimeStr: String = "08:00 AM",
    val newSlotEndTimeStr: String = "08:45 AM",
    val newSlotPeriodIndex: Int = 1,
    val newSlotShiftType: Int = 0
)

class OnboardingViewModel(
    private val scheduleRepository: ScheduleRepository,
    private val periodConfigRepository: PeriodConfigRepository,
    private val subjectRepository: SubjectRepository
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(0)
    private val _jsonInput = MutableStateFlow("")
    private val _statusMessage = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(false)
    private val _importDialogState = MutableStateFlow<ImportDialogState?>(null)
    private val _shiftWarningDismissed = MutableStateFlow(false)

    // Form states for manual entry
    private val _newSubjectName = MutableStateFlow("")
    private val _newSubjectColorHex = MutableStateFlow("#3F51B5")
    private val _newSubjectClassroom = MutableStateFlow("")
    private val _newSubjectTeacher = MutableStateFlow("")
    private val _newSubjectNote = MutableStateFlow("")

    private val _newSlotDayOfWeek = MutableStateFlow(1)
    private val _newSlotSubjectId = MutableStateFlow(0L)
    private val _newSlotStartTimeStr = MutableStateFlow("08:00 AM")
    private val _newSlotEndTimeStr = MutableStateFlow("08:45 AM")
    private val _newSlotPeriodIndex = MutableStateFlow(1)
    private val _newSlotShiftType = MutableStateFlow(0)

    private val _masterBellShift = MutableStateFlow(1)
    private val _newMasterPeriodNumber = MutableStateFlow(1)
    private val _newMasterStartTimeStr = MutableStateFlow("08:00 AM")
    private val _newMasterEndTimeStr = MutableStateFlow("08:45 AM")

    val uiState: StateFlow<OnboardingUiState> = combine(
        combine(_selectedTab, _jsonInput, _statusMessage, _isLoading, subjectRepository.allSubjects) { tab, json, status, loading, subjects ->
            Penta1(tab, json, status, loading, subjects)
        },
        combine(_masterBellShift, _newMasterPeriodNumber, _newMasterStartTimeStr, _newMasterEndTimeStr, periodConfigRepository.allPeriodConfigs) { shift, num, start, end, configs ->
            MasterFormState(shift, num, start, end, configs)
        },
        combine(_importDialogState, _shiftWarningDismissed) { dialogState, dismissed ->
            DialogsState(dialogState, dismissed)
        }
    ) { p1, masterState, dialogsState ->
        val subjects = p1.subjects
        val defaultSubId = if (_newSlotSubjectId.value == 0L && subjects.isNotEmpty()) subjects.first().id else _newSlotSubjectId.value
        OnboardingUiState(
            selectedTab = p1.tab,
            jsonInput = p1.json,
            statusMessage = p1.status,
            isLoading = p1.loading,
            existingSubjects = subjects,
            masterBellShift = masterState.shift,
            masterPeriodConfigs = masterState.configs,
            newMasterPeriodNumber = masterState.num,
            newMasterStartTimeStr = masterState.start,
            newMasterEndTimeStr = masterState.end,
            importDialogState = dialogsState.dialogState,
            shiftWarningDismissed = dialogsState.dismissed,
            newSubjectName = _newSubjectName.value,
            newSubjectColorHex = _newSubjectColorHex.value,
            newSubjectClassroom = _newSubjectClassroom.value,
            newSubjectTeacher = _newSubjectTeacher.value,
            newSubjectNote = _newSubjectNote.value,
            newSlotDayOfWeek = _newSlotDayOfWeek.value,
            newSlotSubjectId = defaultSubId,
            newSlotStartTimeStr = _newSlotStartTimeStr.value,
            newSlotEndTimeStr = _newSlotEndTimeStr.value,
            newSlotPeriodIndex = _newSlotPeriodIndex.value,
            newSlotShiftType = _newSlotShiftType.value
        )
    }.combine(
        combine(scheduleRepository.allScheduleItemsWithSubject, periodConfigRepository.allPeriodConfigs) { items, configs ->
            items
                .groupBy { it.scheduleItem.dayOfWeek to it.scheduleItem.shiftType }
                .values
                .flatMap { group -> PeriodResolver.resolveItems(group, configs) }
        }
    ) { state, resolvedItems ->
        state.copy(existingScheduleItems = resolvedItems)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = OnboardingUiState()
    )

    fun setSelectedTab(tabIndex: Int) {
        _selectedTab.value = tabIndex
    }

    fun dismissImportDialog() {
        _importDialogState.value = null
    }

    fun dismissShiftWarning() {
        _shiftWarningDismissed.value = true
    }

    fun setJsonInput(input: String) {
        _jsonInput.value = input
        if (input.isNotBlank() && (input.trim().startsWith("{") || input.contains("subjects"))) {
            tryAutoParse(input)
        }
    }

    private fun tryAutoParse(json: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = AiScheduleParser.parseScheduleJson(json)
                if (result.subjects.isNotEmpty() && result.scheduleItems.isNotEmpty()) {
                    scheduleRepository.clearAllScheduleItems()
                    periodConfigRepository.clearAllPeriodConfigs()

                    val insertedSubjectIds = subjectRepository.insertSubjects(
                        result.subjects.map { it.copy(id = 0) }
                    )
                    val subjectIdMap = result.subjects.mapIndexed { idx, sub ->
                        sub.name.lowercase() to insertedSubjectIds.getOrElse(idx) { 1L }
                    }.toMap()

                    if (result.periodConfigs.isNotEmpty()) {
                        periodConfigRepository.insertPeriodConfigs(result.periodConfigs.map { it.copy(id = 0) })
                    }

                    val itemsToInsert = result.scheduleItems.map { item ->
                        val matchingSub = result.subjects.firstOrNull { it.id == item.subjectId }
                        val mappedId = matchingSub?.name?.lowercase()?.let { subjectIdMap[it] }
                            ?: insertedSubjectIds.firstOrNull() ?: 1L
                        item.copy(id = 0, subjectId = mappedId)
                    }

                    scheduleRepository.insertScheduleItems(itemsToInsert)
                    refreshWidgets()
                    _importDialogState.value = ImportDialogState.Success(result.subjects.size, result.scheduleItems.size)
                    _statusMessage.value = "Successfully imported ${result.subjects.size} subjects and ${result.scheduleItems.size} class periods!"
                    _isLoading.value = false
                } else if (json.trim().endsWith("}") && json.length > 50) {
                    _importDialogState.value = ImportDialogState.Error("Failed to parse subjects or schedule items from JSON. Please check the structure.")
                    _isLoading.value = false
                } else {
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                if (json.trim().endsWith("}") && json.length > 50) {
                    _importDialogState.value = ImportDialogState.Error("Parsing error: ${e.localizedMessage ?: "Invalid JSON format"}")
                }
                _isLoading.value = false
            }
        }
    }

    fun loadSampleJson() {
        val sampleJson = """
            {
              "subjects": [
                {
                  "name": "Mathematics",
                  "colorHex": "#4CAF50",
                  "classroom": "Room 204",
                  "teacher": "Mr. Smith"
                },
                {
                  "name": "Physics",
                  "colorHex": "#2196F3",
                  "classroom": "Lab 108",
                  "teacher": "Dr. Johnson"
                },
                {
                  "name": "Chemistry",
                  "colorHex": "#9C27B0",
                  "classroom": "Room 302",
                  "teacher": "Mrs. Davis"
                }
              ],
              "scheduleItems": [
                {
                  "subjectName": "Mathematics",
                  "dayOfWeek": 1,
                  "startTime": "08:00 AM",
                  "endTime": "08:45 AM",
                  "periodNumber": 1,
                  "shiftType": 0
                },
                {
                  "subjectName": "Physics",
                  "dayOfWeek": 1,
                  "startTime": "08:55 AM",
                  "endTime": "09:40 AM",
                  "periodNumber": 2,
                  "shiftType": 0
                },
                {
                  "subjectName": "Chemistry",
                  "dayOfWeek": 1,
                  "startTime": "09:50 AM",
                  "endTime": "10:35 AM",
                  "periodNumber": 3,
                  "shiftType": 0
                }
              ]
            }
        """.trimIndent()
        setJsonInput(sampleJson)
    }

    fun importJsonSchedule(onSuccess: () -> Unit) {
        tryAutoParse(_jsonInput.value)
        onSuccess()
    }

    // Manual subject functions
    fun updateNewSubjectName(value: String) { _newSubjectName.value = value }
    fun updateNewSubjectColorHex(value: String) { _newSubjectColorHex.value = value }
    fun updateNewSubjectClassroom(value: String) { _newSubjectClassroom.value = value }
    fun updateNewSubjectTeacher(value: String) { _newSubjectTeacher.value = value }
    fun updateNewSubjectNote(value: String) { _newSubjectNote.value = value }

    fun addSubjectManual() {
        val name = _newSubjectName.value.trim()
        if (name.isEmpty()) return
        viewModelScope.launch {
            val subject = Subject(
                name = name,
                colorHex = _newSubjectColorHex.value,
                classroom = _newSubjectClassroom.value.trim(),
                teacher = _newSubjectTeacher.value.trim(),
                note = _newSubjectNote.value.trim()
            )
            val insertedId = subjectRepository.insertSubject(subject)
            if (_newSlotSubjectId.value == 0L) {
                _newSlotSubjectId.value = insertedId
            }
            _newSubjectName.value = ""
            _newSubjectClassroom.value = ""
            _newSubjectTeacher.value = ""
            _newSubjectNote.value = ""
            _statusMessage.value = "Subject '$name' created!"
            refreshWidgets()
        }
    }

    fun deleteSubjectManual(subjectId: Long) {
        viewModelScope.launch {
            subjectRepository.deleteSubjectById(subjectId)
            refreshWidgets()
        }
    }

    // Manual slot functions
    fun updateNewSlotDayOfWeek(value: Int) { _newSlotDayOfWeek.value = value }
    fun updateNewSlotSubjectId(value: Long) { _newSlotSubjectId.value = value }
    fun updateNewSlotStartTime(value: String) { _newSlotStartTimeStr.value = value }
    fun updateNewSlotEndTime(value: String) { _newSlotEndTimeStr.value = value }
    fun updateNewSlotPeriodIndex(value: Int) { _newSlotPeriodIndex.value = value }
    fun updateNewSlotShiftType(value: Int) { _newSlotShiftType.value = value }

    fun addScheduleSlotManual() {
        val subId = _newSlotSubjectId.value
        if (subId == 0L) return

        viewModelScope.launch {
            val startMin = TimeUtils.parseTimeToMinutes(_newSlotStartTimeStr.value)
            val endMin = TimeUtils.parseTimeToMinutes(_newSlotEndTimeStr.value)
            if (startMin > 0 || endMin > 0) {
                periodConfigRepository.insertPeriodConfig(
                    PeriodConfig(
                        periodNumber = _newSlotPeriodIndex.value,
                        shiftType = _newSlotShiftType.value,
                        startTimeMinutes = startMin,
                        endTimeMinutes = endMin
                    )
                )
            }
            val item = ScheduleItem(
                dayOfWeek = _newSlotDayOfWeek.value,
                subjectId = subId,
                periodIndex = _newSlotPeriodIndex.value,
                shiftType = _newSlotShiftType.value
            )
            scheduleRepository.insertScheduleItem(item)
            _statusMessage.value = "Schedule slot added successfully!"
            refreshWidgets()
        }
    }

    fun deleteScheduleSlotManual(slotId: Long) {
        viewModelScope.launch {
            scheduleRepository.deleteScheduleItemById(slotId)
            refreshWidgets()
        }
    }

    // Master Bell Schedule functions
    fun setMasterBellShift(shift: Int) { _masterBellShift.value = shift }
    fun updateNewMasterPeriodNumber(num: Int) { _newMasterPeriodNumber.value = num }
    fun updateNewMasterStartTime(time: String) { _newMasterStartTimeStr.value = time }
    fun updateNewMasterEndTime(time: String) { _newMasterEndTimeStr.value = time }

    fun saveMasterPeriodConfig() {
        viewModelScope.launch {
            val startMin = TimeUtils.parseTimeToMinutes(_newMasterStartTimeStr.value)
            val endMin = TimeUtils.parseTimeToMinutes(_newMasterEndTimeStr.value)
            val periodNum = _newMasterPeriodNumber.value
            val shift = _masterBellShift.value

            val existing = periodConfigRepository.getAllPeriodConfigsSync().firstOrNull {
                it.periodNumber == periodNum && it.shiftType == shift
            }

            if (existing != null) {
                periodConfigRepository.updatePeriodConfig(
                    existing.copy(startTimeMinutes = startMin, endTimeMinutes = endMin)
                )
            } else {
                periodConfigRepository.insertPeriodConfig(
                    PeriodConfig(
                        periodNumber = periodNum,
                        shiftType = shift,
                        startTimeMinutes = startMin,
                        endTimeMinutes = endMin
                    )
                )
            }
            _statusMessage.value = "Saved Master Bell Schedule for Shift $shift, Period $periodNum!"
            refreshWidgets()
        }
    }

    fun deleteMasterPeriodConfig(config: PeriodConfig) {
        viewModelScope.launch {
            periodConfigRepository.deletePeriodConfig(config)
            refreshWidgets()
        }
    }

    private fun refreshWidgets() {
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    private data class Penta1<A, B, C, D, E>(
        val tab: A,
        val json: B,
        val status: C,
        val loading: D,
        val subjects: E
    )

    private data class MasterFormState(
        val shift: Int,
        val num: Int,
        val start: String,
        val end: String,
        val configs: List<PeriodConfig>
    )

    private data class DialogsState(
        val dialogState: ImportDialogState?,
        val dismissed: Boolean
    )

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return OnboardingViewModel(
                    app.scheduleRepository,
                    app.periodConfigRepository,
                    app.subjectRepository
                ) as T
            }
        }
    }
}
