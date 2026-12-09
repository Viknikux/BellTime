package com.viknikux.belltime.data.dao

import androidx.room.*
import com.viknikux.belltime.data.entity.PeriodConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodConfigDao {
    @Query("SELECT * FROM period_configs ORDER BY periodNumber ASC, shiftType ASC")
    fun getAllPeriodConfigs(): Flow<List<PeriodConfig>>

    @Query("SELECT * FROM period_configs ORDER BY periodNumber ASC, shiftType ASC")
    suspend fun getAllPeriodConfigsSync(): List<PeriodConfig>

    @Query("SELECT * FROM period_configs WHERE profileId = :profileId ORDER BY periodNumber ASC, shiftType ASC")
    fun getPeriodConfigsForProfile(profileId: Long): Flow<List<PeriodConfig>>

    @Query("SELECT * FROM period_configs WHERE profileId = :profileId ORDER BY periodNumber ASC, shiftType ASC")
    suspend fun getPeriodConfigsForProfileSync(profileId: Long): List<PeriodConfig>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriodConfig(config: PeriodConfig): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriodConfigs(configs: List<PeriodConfig>): List<Long>

    @Update
    suspend fun updatePeriodConfig(config: PeriodConfig)

    @Delete
    suspend fun deletePeriodConfig(config: PeriodConfig)

    @Query("DELETE FROM period_configs")
    suspend fun clearAllPeriodConfigs()
}
