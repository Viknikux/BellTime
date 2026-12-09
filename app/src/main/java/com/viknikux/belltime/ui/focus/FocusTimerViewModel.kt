package com.viknikux.belltime.ui.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.repository.FocusSessionRepository
import com.viknikux.belltime.data.repository.ReminderRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.service.FocusTimerService
import com.viknikux.belltime.util.PomodoroEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FocusTimerUiState(
    val settings: AppSettings = AppSettings(),
    val session: FocusSession? = null,
    val subjects: List<Subject> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val nowMillis: Long = System.currentTimeMillis()
) {
    val remainingMillis: Long get() = session?.let { PomodoroEngine.remainingMillis(it, nowMillis) } ?: 0L
}

class FocusTimerViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: FocusSessionRepository,
    private val subjectRepository: SubjectRepository,
    private val reminderRepository: ReminderRepository
) : ViewModel() {
    private val ticker: Flow<Long> = flow {
        while (true) { emit(System.currentTimeMillis()); delay(1_000L) }
    }

    val uiState: StateFlow<FocusTimerUiState> = combine(
        settingsRepository.settings,
        sessionRepository.session,
        subjectRepository.allSubjects,
        reminderRepository.pendingReminders,
        ticker
    ) { settings, session, subjects, reminders, now ->
        FocusTimerUiState(settings ?: AppSettings(), session, subjects, reminders, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), FocusTimerUiState())

    fun startSession(
        subjectId: Long?,
        taskTitle: String,
        existingReminderId: Long?,
        createReminder: Boolean,
        workMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        intervalsBeforeLongBreak: Int,
        targetRounds: Int,
        autoStartBreaks: Boolean,
        autoStartWork: Boolean,
        alertMethod: String,
        alertTone: String
    ) {
        viewModelScope.launch {
            val state = uiState.value
            val subject = state.subjects.firstOrNull { it.id == subjectId }
            val selectedReminder = existingReminderId?.let { id -> reminderRepository.getReminderById(id) }
            val cleanTitle = selectedReminder?.title ?: taskTitle.trim()
            if (cleanTitle.isBlank()) return@launch
            val reminderId = when {
                selectedReminder != null -> selectedReminder.id
                createReminder -> reminderRepository.insertReminder(
                    Reminder(
                        subjectId = subject?.id,
                        title = cleanTitle,
                        type = ReminderType.HOMEWORK,
                        dueDateMillis = System.currentTimeMillis()
                    )
                )
                else -> null
            }

            val focus = workMinutes.coerceIn(1, 240)
            val short = shortBreakMinutes.coerceIn(1, 120)
            val long = longBreakMinutes.coerceIn(1, 180)
            val intervals = intervalsBeforeLongBreak.coerceIn(1, 20)
            val rounds = targetRounds.coerceIn(0, 100)
            val method = alertMethod.takeIf { it in setOf("SOUND", "VIBRATION", "VISUAL", "NOTIFICATION") } ?: "NOTIFICATION"
            val tone = alertTone.takeIf { it in setOf("DEFAULT", "CHIME", "ALARM") } ?: "DEFAULT"
            settingsRepository.saveSettings(
                state.settings.copy(
                    focusMinutes = focus,
                    shortBreakMinutes = short,
                    longBreakMinutes = long,
                    focusIntervalsBeforeLongBreak = intervals,
                    focusTargetRounds = rounds,
                    focusAutoStartBreaks = autoStartBreaks,
                    focusAutoStartWork = autoStartWork,
                    focusAlertMethod = method,
                    focusAlertTone = tone
                )
            )
            val now = System.currentTimeMillis()
            sessionRepository.save(
                FocusSession(
                    status = "RUNNING",
                    subjectId = subject?.id ?: selectedReminder?.subjectId,
                    subjectName = subject?.name ?: selectedReminder?.subjectId?.let { id -> state.subjects.firstOrNull { it.id == id }?.name }.orEmpty(),
                    taskTitle = cleanTitle,
                    reminderId = reminderId,
                    phase = "FOCUS",
                    phaseEndsAtMillis = now + focus * 60_000L,
                    phaseDurationMillis = focus * 60_000L,
                    targetRounds = rounds,
                    workMinutes = focus,
                    shortBreakMinutes = short,
                    longBreakMinutes = long,
                    intervalsBeforeLongBreak = intervals,
                    autoStartBreaks = autoStartBreaks,
                    autoStartWork = autoStartWork,
                    alertMethod = method,
                    alertTone = tone,
                    startedAtMillis = now
                )
            )
            FocusTimerService.start(BellTimeApplication.instance)
        }
    }

    fun dispatchAction(action: String) = FocusTimerService.dispatch(BellTimeApplication.instance, action)

    fun resolveReminderCompletion(markComplete: Boolean, addProgress: Boolean = true) {
        viewModelScope.launch {
            val session = sessionRepository.get() ?: return@launch
            val reminderId = session.reminderId
            if (reminderId != null) {
                val reminder = reminderRepository.getReminderById(reminderId)
                if (reminder != null && (markComplete || addProgress)) {
                    val updated = if (markComplete) reminder.copy(isCompleted = true)
                    else reminder.copy(focusMinutesLogged = reminder.focusMinutesLogged + session.workMinutes * session.focusRoundsCompleted)
                    reminderRepository.updateReminder(updated)
                }
            }
            sessionRepository.save(session.copy(status = "ACKNOWLEDGED"))
        }
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return FocusTimerViewModel(app.settingsRepository, app.focusSessionRepository, app.subjectRepository, app.reminderRepository) as T
            }
        }
    }
}
