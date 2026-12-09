package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.AppSettingsDao
import com.viknikux.belltime.data.entity.AppSettings
import kotlinx.coroutines.flow.Flow

class SettingsRepository(private val appSettingsDao: AppSettingsDao) {
    val settings: Flow<AppSettings?> = appSettingsDao.getSettings()

    suspend fun getSettingsSync(): AppSettings? = appSettingsDao.getSettingsSync()

    suspend fun saveSettings(settings: AppSettings) = appSettingsDao.insertOrUpdateSettings(settings)
}
