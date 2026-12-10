package com.viknikux.belltime.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.viknikux.belltime.data.entity.ScheduleProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleProfileDao {
    @Query("SELECT * FROM schedule_profiles")
    fun getAllProfiles(): Flow<List<ScheduleProfile>>

    @Query("SELECT * FROM schedule_profiles")
    suspend fun getAllProfilesSync(): List<ScheduleProfile>

    @Query("SELECT * FROM schedule_profiles")
    fun getAllProfilesSyncBlocking(): List<ScheduleProfile>

    @Query("SELECT * FROM schedule_profiles WHERE isSelected = 1 LIMIT 1")
    fun getActiveProfileSync(): ScheduleProfile?

    @Query("SELECT id FROM schedule_profiles WHERE isSelected = 1 LIMIT 1")
    fun getActiveProfileIdFlow(): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ScheduleProfile): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertProfileSync(profile: ScheduleProfile): Long

    @Update
    suspend fun updateProfile(profile: ScheduleProfile)

    @Delete
    suspend fun deleteProfile(profile: ScheduleProfile)

    @Query("UPDATE schedule_profiles SET isSelected = (id = :profileId)")
    suspend fun setActiveProfile(profileId: Long)

    @Query("UPDATE schedule_profiles SET isSelected = (id = :profileId)")
    fun setActiveProfileSync(profileId: Long)

    @Transaction
    suspend fun insertAndActivateProfile(profile: ScheduleProfile): Long {
        val profileId = insertProfile(profile.copy(isSelected = false))
        setActiveProfile(profileId)
        return profileId
    }

    @Query("DELETE FROM schedule_profiles WHERE id = :profileId")
    suspend fun deleteProfileById(profileId: Long)

    @Transaction
    suspend fun deleteProfileAndActivate(profileId: Long, replacementProfileId: Long) {
        setActiveProfile(replacementProfileId)
        deleteProfileById(profileId)
    }
}
