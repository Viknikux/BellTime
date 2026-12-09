package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.QuickShiftDao
import com.viknikux.belltime.data.entity.QuickShift
import kotlinx.coroutines.flow.Flow

class QuickShiftRepository(private val quickShiftDao: QuickShiftDao) {
    val allQuickShifts: Flow<List<QuickShift>> = quickShiftDao.getAllQuickShifts()

    fun getQuickShiftForDate(dateIso: String): Flow<QuickShift?> =
        quickShiftDao.getQuickShiftForDate(dateIso)

    suspend fun getQuickShiftForDateSync(dateIso: String): QuickShift? =
        quickShiftDao.getQuickShiftForDateSync(dateIso)

    suspend fun saveQuickShiftForDate(quickShift: QuickShift) =
        quickShiftDao.saveQuickShiftForDate(
            quickShift.copy(
                quickShiftMinutes = QuickShift.normalizeOffsetMinutes(quickShift.quickShiftMinutes)
            )
        )

    suspend fun deleteQuickShiftForDate(dateIso: String) =
        quickShiftDao.deleteQuickShiftForDate(dateIso)
}
