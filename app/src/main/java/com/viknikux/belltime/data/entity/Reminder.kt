package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("subjectId")]
)
data class Reminder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val subjectId: Long? = null,
    val title: String,
    val type: ReminderType = ReminderType.OTHER,
    val dueDateMillis: Long,
    val isCompleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val focusMinutesLogged: Int = 0,
    @ColumnInfo(defaultValue = "0") val remindBeforeMinutes: Int = 0,
    val customTypeLabel: String? = null,
    val linkedDayOfWeek: Int? = null,
    val linkedPeriodIndex: Int? = null,
    val linkedShiftType: Int? = null,
    @ColumnInfo(defaultValue = "") val note: String = ""
)
