package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "schedule_items",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subjectId")]
)
data class ScheduleItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val profileId: Long = 0,
    val dayOfWeek: Int,        // 1 = Monday, 7 = Sunday
    val subjectId: Long,
    val periodIndex: Int = 1,  // 1, 2, 3... Primary slot identifier
    val shiftType: Int = 0,    // 0 = All shifts, 1 = Shift 1, 2 = Shift 2
    val classroom: String = "" // Room assigned for this specific day/slot
) {
    val periodNumber: Int get() = periodIndex
}
