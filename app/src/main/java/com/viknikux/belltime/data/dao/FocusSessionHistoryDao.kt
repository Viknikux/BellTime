package com.viknikux.belltime.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.viknikux.belltime.data.entity.FocusSessionHistory

@Dao
interface FocusSessionHistoryDao {
    @Query("SELECT * FROM focus_session_history ORDER BY endedAtMillis")
    suspend fun getAllSync(): List<FocusSessionHistory>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(value: FocusSessionHistory)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(values: List<FocusSessionHistory>)

    @Query("DELETE FROM focus_session_history")
    suspend fun clearAll()
}
