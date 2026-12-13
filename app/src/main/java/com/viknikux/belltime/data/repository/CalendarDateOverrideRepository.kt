package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.CalendarDateOverrideDao
import com.viknikux.belltime.data.entity.CalendarDateOverride
import kotlinx.coroutines.flow.Flow

class CalendarDateOverrideRepository(private val dao: CalendarDateOverrideDao) {
    val allOverrides: Flow<List<CalendarDateOverride>> = dao.observeAll()
    fun observeForDate(dateIso: String): Flow<CalendarDateOverride?> = dao.observeForDate(dateIso)
    suspend fun getForDate(dateIso: String): CalendarDateOverride? = dao.getForDate(dateIso)
    suspend fun save(value: CalendarDateOverride) = dao.save(value)
    suspend fun saveAll(values: List<CalendarDateOverride>) = dao.saveAll(values)
    suspend fun delete(dateIso: String) = dao.delete(dateIso)
    suspend fun deleteAll(dateIsos: List<String>) = dao.deleteAll(dateIsos)
}
