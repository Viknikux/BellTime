package com.viknikux.belltime.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.viknikux.belltime.data.entity.FocusSession
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_session WHERE id = 1 LIMIT 1")
    fun observe(): Flow<FocusSession?>

    @Query("SELECT * FROM focus_session WHERE id = 1 LIMIT 1")
    suspend fun get(): FocusSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(session: FocusSession)
}
