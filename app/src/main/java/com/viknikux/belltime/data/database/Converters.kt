package com.viknikux.belltime.data.database

import androidx.room.TypeConverter
import com.viknikux.belltime.data.entity.ReminderType

class Converters {
    @TypeConverter
    fun fromReminderType(value: ReminderType): String = value.name

    @TypeConverter
    fun toReminderType(value: String): ReminderType {
        return try {
            ReminderType.valueOf(value)
        } catch (e: Exception) {
            ReminderType.OTHER
        }
    }
}
