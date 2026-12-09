package com.viknikux.belltime.data.dao

import androidx.room.*
import com.viknikux.belltime.data.entity.ShiftRotation
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftRotationDao {
    @Query("SELECT * FROM shift_rotations WHERE id = 1 LIMIT 1")
    fun getShiftRotation(): Flow<ShiftRotation?>

    @Query("SELECT * FROM shift_rotations WHERE id = 1 LIMIT 1")
    suspend fun getShiftRotationSync(): ShiftRotation?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateShiftRotation(shiftRotation: ShiftRotation)

    @Query("DELETE FROM shift_rotations WHERE id = 1")
    suspend fun clearShiftRotation()
}
