package com.viknikux.belltime.data.model

import androidx.room.Embedded
import androidx.room.Relation
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject

data class ScheduleItemWithSubject(
    @Embedded val scheduleItem: ScheduleItem,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: Subject?
)
