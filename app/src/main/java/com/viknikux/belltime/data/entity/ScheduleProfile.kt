package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schedule_profiles")
data class ScheduleProfile(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val isSelected: Boolean = false
)
