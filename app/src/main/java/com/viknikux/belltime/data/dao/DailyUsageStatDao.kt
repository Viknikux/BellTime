package com.viknikux.belltime.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.viknikux.belltime.data.entity.DailyUsageStat

@Dao
interface DailyUsageStatDao {
    @Query("SELECT * FROM daily_usage_stats ORDER BY dateIso")
    suspend fun getAllSync(): List<DailyUsageStat>

    @Query("SELECT * FROM daily_usage_stats WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getForDate(dateIso: String): DailyUsageStat?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(value: DailyUsageStat)

    @Transaction
    suspend fun incrementOpenCount(dateIso: String) {
        val previous = getForDate(dateIso)
        save(
            DailyUsageStat(
                dateIso = dateIso,
                openCount = (previous?.openCount ?: 0) + 1,
                warmOpenCount = previous?.warmOpenCount ?: 0
            )
        )
    }

    @Transaction
    suspend fun incrementWarmOpenCount(dateIso: String) {
        val previous = getForDate(dateIso)
        save(
            DailyUsageStat(
                dateIso = dateIso,
                openCount = previous?.openCount ?: 0,
                warmOpenCount = (previous?.warmOpenCount ?: 0) + 1
            )
        )
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(values: List<DailyUsageStat>)

    @Query("DELETE FROM daily_usage_stats")
    suspend fun clearAll()
}
