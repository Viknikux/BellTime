package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import org.json.JSONArray
import org.json.JSONObject

/** Applies today's ordered content to fixed master slots and adjusts each class duration. */
object QuickShiftScheduleResolver {
    fun resolveItems(
        baseItems: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig>,
        quickShift: QuickShift?,
        activeShiftType: Int
    ): List<ResolvedScheduleItemWithSubject> {
        val overrideItems = quickShift?.overrideScheduleJson
            ?.takeIf { it.isNotBlank() }
            ?.let(::parseOverrideItems)
        return PeriodResolver.resolveItems(
            items = overrideItems ?: baseItems,
            periodConfigs = periodConfigs,
            quickShiftOffsetMinutes = QuickShift.normalizeOffsetMinutes(quickShift?.quickShiftMinutes ?: 0),
            activeShiftType = activeShiftType
        )
    }

    /** Returns null when no override is present; an empty list represents an intentionally empty day. */
    fun parseOverrideItems(json: String): List<ScheduleItemWithSubject>? = try {
        val root = JSONObject(json)
        val scheduleArray = root.optJSONArray("scheduleItems")
        if (!root.has("scheduleItems") || scheduleArray == null) {
            null
        } else {
            val subjectsById = mutableMapOf<String, Subject>()
            val subjectsByName = mutableMapOf<String, Subject>()
            val subjectsArray = root.optJSONArray("subjects") ?: JSONArray()
            for (index in 0 until subjectsArray.length()) {
                val subjectJson = subjectsArray.optJSONObject(index) ?: continue
                val parsedSubjectId = subjectJson.optString("id").toLongOrNull() ?: (index + 1).toLong()
                val subject = Subject(
                    id = parsedSubjectId,
                    name = subjectJson.optString("name", "Subject ${index + 1}"),
                    colorHex = subjectJson.optString("colorHex", "#3F51B5"),
                    classroom = subjectJson.optString("classroom", ""),
                    teacher = subjectJson.optString("teacher", ""),
                    note = subjectJson.optString("note", "")
                )
                subjectsByName[subject.name.lowercase()] = subject
                subjectJson.optString("id").takeIf(String::isNotBlank)?.lowercase()
                    ?.let { subjectsById[it] = subject }
            }
            val fallbackSubject = subjectsByName.values.firstOrNull()
            (0 until scheduleArray.length()).mapNotNull { index ->
                val itemJson = scheduleArray.optJSONObject(index) ?: return@mapNotNull null
                val subjectName = itemJson.optString("subjectName", "")
                val subjectIdKey = itemJson.optString("subjectId", "").lowercase()
                val subject = subjectsById[subjectIdKey]
                    ?: subjectsByName[subjectName.lowercase()]
                    ?: fallbackSubject
                val slot = itemJson.optInt("periodIndex", itemJson.optInt("periodNumber", index + 1))
                    .coerceAtLeast(1)
                ScheduleItemWithSubject(
                    scheduleItem = ScheduleItem(
                        id = (index + 1).toLong(),
                        dayOfWeek = itemJson.optInt("dayOfWeek", 1).coerceIn(1, 7),
                        subjectId = subject?.id ?: subjectIdKey.toLongOrNull() ?: 1L,
                        periodIndex = slot,
                        shiftType = itemJson.optInt("shiftType", 0),
                        classroom = itemJson.optString("classroom", "").ifBlank { subject?.classroom.orEmpty() }
                    ),
                    subject = subject
                )
            }
        }
    } catch (_: Exception) {
        null
    }
}
