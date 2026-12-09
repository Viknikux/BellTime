package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.ShiftRotationDao
import com.viknikux.belltime.data.entity.ShiftRotation
import kotlinx.coroutines.flow.Flow

class ShiftRotationRepository(private val shiftRotationDao: ShiftRotationDao) {
    val shiftRotation: Flow<ShiftRotation?> = shiftRotationDao.getShiftRotation()

    suspend fun getShiftRotationSync(): ShiftRotation? = shiftRotationDao.getShiftRotationSync()

    suspend fun saveShiftRotation(shiftRotation: ShiftRotation) =
        shiftRotationDao.insertOrUpdateShiftRotation(shiftRotation)
}
