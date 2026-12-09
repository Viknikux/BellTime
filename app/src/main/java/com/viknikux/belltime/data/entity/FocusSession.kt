package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo
import java.util.UUID

@Entity(tableName = "focus_session")
data class FocusSession(
    @PrimaryKey val id: Long = 1,
    val status: String = "IDLE", // IDLE, RUNNING, PAUSED, COMPLETE
    val subjectId: Long? = null,
    val subjectName: String = "",
    val taskTitle: String = "",
    val reminderId: Long? = null,
    val phase: String = "FOCUS", // FOCUS, SHORT_BREAK, LONG_BREAK
    val phaseEndsAtMillis: Long = 0,
    val pausedRemainingMillis: Long = 0,
    val phaseDurationMillis: Long = 25 * 60 * 1000L,
    val focusRoundsCompleted: Int = 0,
    val targetRounds: Int = 4,
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val intervalsBeforeLongBreak: Int = 4,
    val autoStartBreaks: Boolean = false,
    val autoStartWork: Boolean = false,
    val alertMethod: String = "NOTIFICATION",
    val alertTone: String = "DEFAULT",
    @ColumnInfo(defaultValue = "''") val sessionToken: String = UUID.randomUUID().toString(),
    @ColumnInfo(defaultValue = "0") val startedAtMillis: Long = System.currentTimeMillis()
)
