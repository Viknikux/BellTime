package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.PeriodConfigDao
import com.viknikux.belltime.data.entity.PeriodConfig
import kotlinx.coroutines.flow.Flow

class PeriodConfigRepository(private val periodConfigDao: PeriodConfigDao) {
    val allPeriodConfigs: Flow<List<PeriodConfig>> = periodConfigDao.getAllPeriodConfigs()

    suspend fun getAllPeriodConfigsSync(): List<PeriodConfig> = periodConfigDao.getAllPeriodConfigsSync()

    suspend fun insertPeriodConfig(config: PeriodConfig): Long = periodConfigDao.insertPeriodConfig(config)

    suspend fun insertPeriodConfigs(configs: List<PeriodConfig>): List<Long> = periodConfigDao.insertPeriodConfigs(configs)

    suspend fun updatePeriodConfig(config: PeriodConfig) = periodConfigDao.updatePeriodConfig(config)

    suspend fun deletePeriodConfig(config: PeriodConfig) = periodConfigDao.deletePeriodConfig(config)

    suspend fun clearAllPeriodConfigs() = periodConfigDao.clearAllPeriodConfigs()
}
