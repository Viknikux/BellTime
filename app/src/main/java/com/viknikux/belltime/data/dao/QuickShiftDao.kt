package com.viknikux.belltime.data.dao

import androidx.room.*
import com.viknikux.belltime.data.entity.QuickShift
import kotlinx.coroutines.flow.Flow

@Dao
interface QuickShiftDao {
    @Query("SELECT * FROM quick_shifts ORDER BY dateIso DESC, id DESC")
    fun getAllQuickShifts(): Flow<List<QuickShift>>

    @Query("SELECT * FROM quick_shifts ORDER BY dateIso DESC, id DESC")
    suspend fun getAllQuickShiftsSync(): List<QuickShift>

    @Query("SELECT * FROM quick_shifts WHERE dateIso = :dateIso ORDER BY id DESC LIMIT 1")
    fun getQuickShiftForDate(dateIso: String): Flow<QuickShift?>

    @Query("SELECT * FROM quick_shifts WHERE dateIso = :dateIso ORDER BY id DESC LIMIT 1")
    suspend fun getQuickShiftForDateSync(dateIso: String): QuickShift?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuickShift(quickShift: QuickShift): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuickShifts(quickShifts: List<QuickShift>)

    @Update
    suspend fun updateQuickShift(quickShift: QuickShift)

    @Delete
    suspend fun deleteQuickShift(quickShift: QuickShift)

    @Query("DELETE FROM quick_shifts WHERE dateIso = :dateIso")
    suspend fun deleteQuickShiftForDate(dateIso: String)

    @Query("DELETE FROM quick_shifts")
    suspend fun clearAllQuickShifts()

    @Transaction
    suspend fun saveQuickShiftForDate(quickShift: QuickShift) {
        deleteQuickShiftForDate(quickShift.dateIso)
        insertQuickShift(quickShift)
    }
}
