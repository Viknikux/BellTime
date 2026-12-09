package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "period_configs")
data class PeriodConfig(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val periodNumber: Int,     // 1, 2, 3...
    val shiftType: Int = 0,    // 0 = All shifts, 1 = Shift 1, 2 = Shift 2
    val startTimeMinutes: Int, // e.g. 480 for 08:00 AM
    val endTimeMinutes: Int,   // e.g. 525 for 08:45 AM
    val profileId: Long = 1L
)
