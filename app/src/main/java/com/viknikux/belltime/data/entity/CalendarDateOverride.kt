package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calendar_date_overrides")
data class CalendarDateOverride(
    @PrimaryKey val dateIso: String,
    val kind: String, // HOLIDAY or ABSENT
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)
