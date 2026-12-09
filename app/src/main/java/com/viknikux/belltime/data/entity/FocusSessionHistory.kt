package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_session_history")
data class FocusSessionHistory(
    @PrimaryKey val sessionToken: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val subjectName: String,
    val taskTitle: String,
    val reminderId: Long? = null,
    val focusMinutes: Int
)
