package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_usage_stats")
data class DailyUsageStat(
    @PrimaryKey val dateIso: String,
    val openCount: Int = 0,
    val warmOpenCount: Int = 0
)
