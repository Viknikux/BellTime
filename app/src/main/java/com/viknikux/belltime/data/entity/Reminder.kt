package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray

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
    @ColumnInfo(defaultValue = "''") val remindBeforeMinutesListJson: String = "",
    val customTypeLabel: String? = null,
    val linkedDayOfWeek: Int? = null,
    val linkedPeriodIndex: Int? = null,
    val linkedShiftType: Int? = null,
    @ColumnInfo(defaultValue = "") val note: String = ""
) {
    fun getAlertOffsetsMinutes(): List<Int> {
        if (remindBeforeMinutesListJson.isNotBlank()) {
            runCatching {
                val jsonArr = JSONArray(remindBeforeMinutesListJson)
                val list = mutableListOf<Int>()
                for (i in 0 until jsonArr.length()) {
                    list.add(jsonArr.getInt(i))
                }
                if (list.isNotEmpty()) return list.distinct().sorted()
            }
        }
        return if (remindBeforeMinutes > 0) listOf(remindBeforeMinutes) else emptyList()
    }

    companion object {
        fun encodeAlertOffsetsMinutes(offsets: List<Int>): String {
            val valid = offsets.filter { it >= 0 }.distinct().sorted()
            if (valid.isEmpty()) return ""
            val jsonArr = JSONArray()
            valid.forEach { jsonArr.put(it) }
            return jsonArr.toString()
        }
    }
}
