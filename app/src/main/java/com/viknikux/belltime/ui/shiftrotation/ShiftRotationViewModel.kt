package com.viknikux.belltime.ui.shiftrotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.ShiftRotation
import com.viknikux.belltime.data.repository.ShiftRotationRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.ShiftRotationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class WeekShiftInfo(
    val weekIndex: Int,
    val dateRangeStr: String,
    val activeShift: Int,
    val isCurrentWeek: Boolean
)

data class ShiftRotationUiState(
    val rotationType: String = "2-WEEK", // "1-WEEK", "2-WEEK", "CUSTOM"
    val currentShift: Int = 1,          // 1 or 2
    val shiftStartDateMillis: Long = System.currentTimeMillis(),
    val shiftEndDateMillis: Long? = null,
    val blockDurationDays: Long = 14,
    val upcomingWeeksPreview: List<WeekShiftInfo> = emptyList(),
    val isSaved: Boolean = false
)

class ShiftRotationViewModel(
    private val shiftRotationRepository: ShiftRotationRepository
) : ViewModel() {
    private val rotationWriteMutex = Mutex()

    private val _rotationType = MutableStateFlow("2-WEEK")
    private val _currentShift = MutableStateFlow(1)
    private val _shiftStartDateMillis = MutableStateFlow(System.currentTimeMillis())
    private val _shiftEndDateMillis = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            val existing = shiftRotationRepository.getShiftRotationSync()
            if (existing != null) {
                _rotationType.value = existing.rotationType
                _currentShift.value = existing.currentShift
                _shiftStartDateMillis.value = existing.shiftStartDateMillis
                _shiftEndDateMillis.value = existing.shiftEndDateMillis ?: defaultEndMillisFor(existing.shiftStartDateMillis, existing.rotationType)
            } else {
                _shiftEndDateMillis.value = defaultEndMillisFor(_shiftStartDateMillis.value, _rotationType.value)
            }
        }
    }

    val uiState: StateFlow<ShiftRotationUiState> = combine(
        _rotationType,
        _currentShift,
        _shiftStartDateMillis,
        _shiftEndDateMillis
    ) { type, shift, startMillis, endMillis ->
        val resolvedEndMillis = endMillis ?: defaultEndMillisFor(startMillis, type)
        val tempRotation = ShiftRotation(
            id = 1,
            rotationType = type,
            currentShift = shift,
            shiftStartDateMillis = startMillis,
            shiftEndDateMillis = resolvedEndMillis
        )
        val preview = calculateUpcomingWeeksPreview(tempRotation)
        val blockDays = ShiftRotationEngine.calculateBlockDurationDays(startMillis, resolvedEndMillis)

        ShiftRotationUiState(
            rotationType = type,
            currentShift = shift,
            shiftStartDateMillis = startMillis,
            shiftEndDateMillis = resolvedEndMillis,
            blockDurationDays = blockDays,
            upcomingWeeksPreview = preview
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ShiftRotationUiState()
    )

    fun setRotationType(type: String) {
        _rotationType.value = type
        _shiftEndDateMillis.value = defaultEndMillisFor(_shiftStartDateMillis.value, type)
        persistRotation()
    }

    fun setCurrentShift(shift: Int) {
        _currentShift.value = shift.coerceIn(1, 2)
        persistRotation()
    }

    fun setShiftStartDate(millis: Long) {
        _shiftStartDateMillis.value = millis
        val currentEnd = _shiftEndDateMillis.value
        if (currentEnd == null || currentEnd < millis) {
            _shiftEndDateMillis.value = defaultEndMillisFor(millis, _rotationType.value)
        }
        persistRotation()
    }

    fun setShiftEndDate(millis: Long?) {
        if (millis != null && millis >= _shiftStartDateMillis.value) {
            _shiftEndDateMillis.value = millis
        } else if (millis != null) {
            _shiftEndDateMillis.value = _shiftStartDateMillis.value
        } else {
            _shiftEndDateMillis.value = null
        }
        persistRotation()
    }

    fun saveShiftRotation(onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            persistCurrentRotation()
            onSuccess?.invoke()
        }
    }

    private fun persistRotation() {
        viewModelScope.launch { persistCurrentRotation() }
    }

    suspend fun persistCurrentRotation() {
        rotationWriteMutex.withLock {
            val rotation = ShiftRotation(
                id = 1,
                rotationType = _rotationType.value,
                currentShift = _currentShift.value,
                shiftStartDateMillis = _shiftStartDateMillis.value,
                shiftEndDateMillis = _shiftEndDateMillis.value ?: defaultEndMillisFor(_shiftStartDateMillis.value, _rotationType.value)
            )
            shiftRotationRepository.saveShiftRotation(rotation)
        }
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    private fun defaultEndMillisFor(startMillis: Long, rotationType: String): Long {
        val daysToAdd = if (rotationType.contains("1-WEEK")) 6L else 13L
        return startMillis + daysToAdd * 24 * 3600 * 1000L
    }

    private fun calculateUpcomingWeeksPreview(rotation: ShiftRotation): List<WeekShiftInfo> {
        val list = mutableListOf<WeekShiftInfo>()
        val cal = ShiftRotationEngine.getMondayStartOfWeek(rotation.shiftStartDateMillis)

        val sdf = SimpleDateFormat("MMM dd", Locale.getDefault())
        val nowMillis = System.currentTimeMillis()

        for (i in 0..7) {
            val weekStartMillis = cal.timeInMillis
            val startStr = sdf.format(Date(weekStartMillis))

            val endCal = cal.clone() as Calendar
            endCal.add(Calendar.DAY_OF_YEAR, 6)
            val weekEndMillis = endCal.timeInMillis
            val endStr = sdf.format(Date(weekEndMillis))

            // Calculated active shift for Wednesday of this week
            val midWeekMillis = weekStartMillis + 3 * 24 * 3600 * 1000L
            val calculatedShift = ShiftRotationEngine.calculateActiveShift(midWeekMillis, rotation)

            val isCurrentWeek = nowMillis in weekStartMillis..weekEndMillis

            list.add(
                WeekShiftInfo(
                    weekIndex = i + 1,
                    dateRangeStr = "$startStr - $endStr",
                    activeShift = calculatedShift,
                    isCurrentWeek = isCurrentWeek
                )
            )

            cal.add(Calendar.DAY_OF_YEAR, 7)
        }

        return list
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return ShiftRotationViewModel(
                    app.shiftRotationRepository
                ) as T
            }
        }
    }
}
