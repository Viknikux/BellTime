package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.ScheduleProfileDao
import com.viknikux.belltime.data.entity.ScheduleProfile
import kotlinx.coroutines.flow.Flow

class ScheduleProfileRepository(private val dao: ScheduleProfileDao) {
    val allProfiles: Flow<List<ScheduleProfile>> = dao.getAllProfiles()

    suspend fun getAllProfilesSync(): List<ScheduleProfile> = dao.getAllProfilesSync()

    suspend fun insertProfile(profile: ScheduleProfile): Long = dao.insertProfile(profile)

    suspend fun insertAndActivateProfile(profile: ScheduleProfile): Long =
        dao.insertAndActivateProfile(profile)

    suspend fun updateProfile(profile: ScheduleProfile) = dao.updateProfile(profile)

    suspend fun deleteProfile(profile: ScheduleProfile) = dao.deleteProfile(profile)

    suspend fun deleteProfileAndActivate(profileId: Long, replacementProfileId: Long) =
        dao.deleteProfileAndActivate(profileId, replacementProfileId)

    suspend fun setActiveProfile(profileId: Long) = dao.setActiveProfile(profileId)
}
