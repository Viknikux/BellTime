package com.viknikux.belltime.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.repository.CalendarDateOverrideRepository
import com.viknikux.belltime.data.repository.ReminderRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.data.repository.SubjectRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StudyUiState(
    val reminders: List<Reminder> = emptyList(),
    val subjects: List<Subject> = emptyList(),
    val dateOverrides: List<CalendarDateOverride> = emptyList(),
    val settings: AppSettings = AppSettings()
)

class StudyViewModel(
    private val reminderRepository: ReminderRepository,
    private val subjectRepository: SubjectRepository,
    private val settingsRepository: SettingsRepository,
    private val dateOverrideRepository: CalendarDateOverrideRepository
) : ViewModel() {
    val uiState: StateFlow<StudyUiState> = combine(
        reminderRepository.allReminders,
        subjectRepository.allSubjects,
        settingsRepository.settings,
        dateOverrideRepository.allOverrides
    ) { reminders, subjects, settings, overrides ->
        StudyUiState(reminders, subjects, overrides, settings ?: AppSettings())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StudyUiState())

    fun saveReminder(reminder: Reminder) {
        viewModelScope.launch {
            if (reminder.id == 0L) reminderRepository.insertReminder(reminder)
            else reminderRepository.updateReminder(reminder)
            refreshGlanceWidget()
        }
    }

    fun toggleComplete(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.updateReminder(reminder.copy(isCompleted = !reminder.isCompleted))
            refreshGlanceWidget()
        }
    }

    fun deleteReminder(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.deleteReminder(reminder)
            refreshGlanceWidget()
        }
    }

    fun saveDateOverride(dateIso: String, kind: String?, note: String) {
        viewModelScope.launch {
            if (kind == null) dateOverrideRepository.delete(dateIso)
            else dateOverrideRepository.save(CalendarDateOverride(dateIso, kind, note.trim()))
            refreshGlanceWidget()
        }
    }

    fun saveDateOverrides(dateIsos: Set<String>, kind: String?, note: String = "") {
        viewModelScope.launch {
            if (kind == null) {
                dateOverrideRepository.deleteAll(dateIsos.toList())
            } else {
                val overrides = dateIsos.map { dateIso ->
                    CalendarDateOverride(dateIso, kind, note.trim())
                }
                dateOverrideRepository.saveAll(overrides)
            }
            refreshGlanceWidget()
        }
    }

    private fun refreshGlanceWidget() {
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return StudyViewModel(
                    app.reminderRepository,
                    app.subjectRepository,
                    app.settingsRepository,
                    app.calendarDateOverrideRepository
                ) as T
            }
        }
    }
}
