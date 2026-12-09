package com.viknikux.belltime.data.dao

import androidx.room.*
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule_items ORDER BY dayOfWeek ASC, periodIndex ASC, id ASC")
    fun getAllScheduleItems(): Flow<List<ScheduleItem>>

    @Query("SELECT * FROM schedule_items ORDER BY dayOfWeek ASC, periodIndex ASC, id ASC")
    suspend fun getAllScheduleItemsSync(): List<ScheduleItem>

    @Query("SELECT * FROM schedule_items WHERE subjectId = :subjectId ORDER BY dayOfWeek ASC, periodIndex ASC, id ASC")
    suspend fun getScheduleItemsForSubjectSync(subjectId: Long): List<ScheduleItem>

    @Transaction
    @Query("SELECT * FROM schedule_items ORDER BY dayOfWeek ASC, periodIndex ASC, id ASC")
    fun getAllScheduleItemsWithSubject(): Flow<List<ScheduleItemWithSubject>>

    @Transaction
    @Query("SELECT * FROM schedule_items ORDER BY dayOfWeek ASC, periodIndex ASC, id ASC")
    suspend fun getAllScheduleItemsWithSubjectSync(): List<ScheduleItemWithSubject>

    @Query("SELECT * FROM schedule_items WHERE dayOfWeek = :dayOfWeek ORDER BY periodIndex ASC, id ASC")
    fun getScheduleForDay(dayOfWeek: Int): Flow<List<ScheduleItem>>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE dayOfWeek = :dayOfWeek ORDER BY periodIndex ASC, id ASC")
    fun getScheduleForDayWithSubject(dayOfWeek: Int): Flow<List<ScheduleItemWithSubject>>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE dayOfWeek = :dayOfWeek AND (shiftType = 0 OR shiftType = :shiftType) ORDER BY periodIndex ASC, id ASC")
    fun getScheduleForDayAndShiftWithSubject(dayOfWeek: Int, shiftType: Int): Flow<List<ScheduleItemWithSubject>>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE dayOfWeek = :dayOfWeek ORDER BY periodIndex ASC, id ASC")
    suspend fun getScheduleForDayWithSubjectSync(dayOfWeek: Int): List<ScheduleItemWithSubject>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE dayOfWeek = :dayOfWeek AND (shiftType = 0 OR shiftType = :shiftType) ORDER BY periodIndex ASC, id ASC")
    suspend fun getScheduleForDayAndShiftWithSubjectSync(dayOfWeek: Int, shiftType: Int): List<ScheduleItemWithSubject>

    @Query("SELECT * FROM schedule_items WHERE id = :id")
    suspend fun getScheduleItemById(id: Long): ScheduleItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleItem(item: ScheduleItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleItems(items: List<ScheduleItem>): List<Long>

    @Update
    suspend fun updateScheduleItem(item: ScheduleItem)

    @Update
    suspend fun updateScheduleItems(items: List<ScheduleItem>)

    @Delete
    suspend fun deleteScheduleItem(item: ScheduleItem)

    @Query("DELETE FROM schedule_items WHERE id = :id")
    suspend fun deleteScheduleItemById(id: Long)

    @Query("DELETE FROM schedule_items")
    suspend fun clearAllScheduleItems()
}

