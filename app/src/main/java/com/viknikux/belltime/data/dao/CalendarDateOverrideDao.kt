package com.viknikux.belltime.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.viknikux.belltime.data.entity.CalendarDateOverride
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDateOverrideDao {
    @Query("SELECT * FROM calendar_date_overrides")
    fun observeAll(): Flow<List<CalendarDateOverride>>

    @Query("SELECT * FROM calendar_date_overrides")
    suspend fun getAllSync(): List<CalendarDateOverride>

    @Query("SELECT * FROM calendar_date_overrides WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getForDate(dateIso: String): CalendarDateOverride?

    @Query("SELECT * FROM calendar_date_overrides WHERE dateIso = :dateIso LIMIT 1")
    fun observeForDate(dateIso: String): Flow<CalendarDateOverride?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(value: CalendarDateOverride)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAll(values: List<CalendarDateOverride>)

    @Query("DELETE FROM calendar_date_overrides WHERE dateIso = :dateIso")
    suspend fun delete(dateIso: String)

    @Query("DELETE FROM calendar_date_overrides WHERE dateIso IN (:dateIsos)")
    suspend fun deleteAll(dateIsos: List<String>)

    @Query("DELETE FROM calendar_date_overrides")
    suspend fun clearAll()

    @Query("DELETE FROM calendar_date_overrides WHERE UPPER(kind) = 'HOLIDAY'")
    suspend fun clearHolidays()

    @Query("DELETE FROM calendar_date_overrides WHERE UPPER(kind) = 'ABSENT'")
    suspend fun clearAbsences()
}
