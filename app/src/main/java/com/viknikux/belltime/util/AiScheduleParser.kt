package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

@Serializable
data class AiSubjectDto(
    val id: String? = null,
    val name: String,
    val colorHex: String = "#3F51B5",
    val classroom: String = "",
    val teacher: String = "",
    val note: String = ""
)

@Serializable
data class AiScheduleItemDto(
    val subjectName: String? = null,
    val subjectId: String? = null,
    val dayOfWeek: Int, // 1 = Mon, 7 = Sun
    val startTime: String, // "08:00" or "8:00 AM" or 480
    val endTime: String,   // "08:45" or "8:45 AM" or 525
    val periodIndex: Int = 1,
    val periodNumber: Int = periodIndex,
    val shiftType: Int = 0, // 0 = All, 1 = Shift 1, 2 = Shift 2
    val classroom: String = "" // Specific room assigned for this day/slot
)

@Serializable
data class AiScheduleImportDto(
    val subjects: List<AiSubjectDto>,
    val scheduleItems: List<AiScheduleItemDto>
)

data class AiImportResult(
    val subjects: List<Subject>,
    val scheduleItems: List<ScheduleItem>,
    val periodConfigs: List<PeriodConfig> = emptyList()
)

object AiScheduleParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun getAiImportPrompt(): String {
        return """
            Please parse my school/class schedule and generate a JSON matching the format below. Return the final JSON inside a ```json code snippet block.

            IF NO BELL SCHEDULE / TIME FRAMES ARE PROVIDED:
            Before generating the JSON, ask me for the missing bell schedule parameters so you can generate exact time frames from scratch:
            - School day start time (for Shift 1, and Shift 2 if alternating shifts apply)
            - Number of periods per day
            - Class duration in minutes (including if earlier/later periods have different durations)
            - Short break duration between classes
            - Long / big break duration and after which period(s) it occurs
            - Shift boundaries / how many shifts exist (single shift vs. alternating Shift 1 & Shift 2)
            - Active school days (e.g., Monday–Friday)

            REQUIREMENTS:
            1. Exact Time Frames: Provide exact time frames in `HH:mm - HH:mm` format (or 12-hour format like "08:00 AM - 08:45 AM").
            2. Daily Room / Classroom: Provide one room per subject per day. Include the specific `classroom` tag for each schedule item (e.g., "Room 101" or "Lab 3").
            3. Alternating Shifts: When the schedule has alternating shifts (e.g., Shift 1 and Shift 2, Morning and Afternoon shifts, or Week 1 and Week 2), you MUST explicitly generate and include schedule items for BOTH Shift 1 and Shift 2 in the `scheduleItems` array.

            Set `shiftType` for each schedule item:
            - 0 = Applies to all shifts (or non-shifting schedule)
            - 1 = Shift 1 only (e.g., Morning Shift / Shift 1 / Week 1)
            - 2 = Shift 2 only (e.g., Afternoon Shift / Shift 2 / Week 2)

            Bell Schedule & Schedule Days JSON Format (always output inside a code snippet):
            ```json
            {
              "subjects": [
                {
                  "name": "Mathematics",
                  "colorHex": "#4CAF50",
                  "classroom": "Room 101",
                  "teacher": "Mr. Smith",
                  "note": "Bring calculator"
                }
              ],
              "scheduleItems": [
                {
                  "subjectName": "Mathematics",
                  "dayOfWeek": 1,
                  "startTime": "08:00 AM",
                  "endTime": "08:45 AM",
                  "periodNumber": 1,
                  "shiftType": 1,
                  "classroom": "Room 101"
                }
              ]
            }
            ```

            Notes:
            - dayOfWeek: 1 for Monday, 2 for Tuesday, ..., 7 for Sunday (Schedule screen displays Monday through Friday).
            - startTime / endTime: Exact time frames ("08:00 AM - 08:45 AM" or "08:00").
            - periodNumber: index of class period (1, 2, 3...).
            - classroom: Room assigned for that specific day/slot.
            - shiftType: 0 for all shifts, 1 for Shift 1, 2 for Shift 2.
            - colorHex: valid 6-digit or 8-digit hex color code (e.g., "#FF5722", "#4CAF50").
        """.trimIndent()
    }

    fun parseScheduleJson(rawText: String): AiImportResult {
        val cleanText = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        try {
            val dto = json.decodeFromString<AiScheduleImportDto>(cleanText)

            val subjectMap = mutableMapOf<String, Subject>()
            val parsedSubjects = mutableListOf<Subject>()

            dto.subjects.forEachIndexed { index, subDto ->
                val tempId = (index + 1).toLong()
                val subject = Subject(
                    id = tempId,
                    name = subDto.name.trim(),
                    colorHex = fixHexColor(subDto.colorHex),
                    classroom = subDto.classroom.trim(),
                    teacher = subDto.teacher.trim(),
                    note = subDto.note.trim()
                )
                subjectMap[subDto.name.trim().lowercase()] = subject
                if (subDto.id != null) {
                    subjectMap[subDto.id.trim().lowercase()] = subject
                }
                parsedSubjects.add(subject)
            }

            val parsedScheduleItems = mutableListOf<ScheduleItem>()
            val periodConfigsMap = mutableMapOf<Pair<Int, Int>, PeriodConfig>()

            dto.scheduleItems.forEachIndexed { index, itemDto ->
                val matchingSubject = (itemDto.subjectName ?: itemDto.subjectId)?.let { key ->
                    subjectMap[key.trim().lowercase()]
                } ?: parsedSubjects.firstOrNull()

                val subjectId = matchingSubject?.id ?: 1L

                val startMin = TimeUtils.parseTimeToMinutes(itemDto.startTime)
                val endMin = TimeUtils.parseTimeToMinutes(itemDto.endTime)

                val day = itemDto.dayOfWeek.coerceIn(1, 7)
                val room = itemDto.classroom.trim().ifBlank { matchingSubject?.classroom ?: "" }
                val periodNum = if (itemDto.periodNumber > 0) itemDto.periodNumber else itemDto.periodIndex

                val key = Pair(periodNum, itemDto.shiftType)
                if (!periodConfigsMap.containsKey(key) && (startMin > 0 || endMin > 0)) {
                    periodConfigsMap[key] = PeriodConfig(
                        periodNumber = periodNum,
                        shiftType = itemDto.shiftType,
                        startTimeMinutes = startMin,
                        endTimeMinutes = endMin
                    )
                }

                parsedScheduleItems.add(
                    ScheduleItem(
                        id = (index + 1).toLong(),
                        dayOfWeek = day,
                        subjectId = subjectId,
                        periodIndex = periodNum,
                        shiftType = itemDto.shiftType,
                        classroom = room
                    )
                )
            }

            return AiImportResult(
                subjects = parsedSubjects,
                scheduleItems = parsedScheduleItems,
                periodConfigs = periodConfigsMap.values.toList()
            )
        } catch (e: Exception) {
            return fallbackParse(cleanText)
        }
    }

    private fun fallbackParse(cleanText: String): AiImportResult {
        val root = JSONObject(cleanText)
        val subjectsArray = root.optJSONArray("subjects") ?: JSONArray()
        val itemsArray = root.optJSONArray("scheduleItems") ?: JSONArray()

        val subjects = mutableListOf<Subject>()
        val subjectMap = mutableMapOf<String, Subject>()

        for (i in 0 until subjectsArray.length()) {
            val obj = subjectsArray.getJSONObject(i)
            val name = obj.optString("name", "Subject ${i + 1}")
            val color = fixHexColor(obj.optString("colorHex", "#3F51B5"))
            val classroom = obj.optString("classroom", "")
            val teacher = obj.optString("teacher", "")
            val note = obj.optString("note", "")

            val subject = Subject(
                id = (i + 1).toLong(),
                name = name,
                colorHex = color,
                classroom = classroom,
                teacher = teacher,
                note = note
            )
            subjects.add(subject)
            subjectMap[name.lowercase()] = subject
        }

        val items = mutableListOf<ScheduleItem>()
        val periodConfigsMap = mutableMapOf<Pair<Int, Int>, PeriodConfig>()

        for (i in 0 until itemsArray.length()) {
            val obj = itemsArray.getJSONObject(i)
            val subjectName = obj.optString("subjectName", "")
            val day = obj.optInt("dayOfWeek", 1).coerceIn(1, 7)
            val startTimeStr = obj.optString("startTime", "08:00")
            val endTimeStr = obj.optString("endTime", "08:45")
            val periodNum = obj.optInt("periodNumber", obj.optInt("periodIndex", i + 1))
            val shiftType = obj.optInt("shiftType", 0)
            val room = obj.optString("classroom", "").trim()

            val matchedSubject = subjectMap[subjectName.lowercase()] ?: subjects.firstOrNull()
            val subjectId = matchedSubject?.id ?: 1L
            val finalRoom = room.ifBlank { matchedSubject?.classroom ?: "" }

            val startMin = TimeUtils.parseTimeToMinutes(startTimeStr)
            val endMin = TimeUtils.parseTimeToMinutes(endTimeStr)
            val key = Pair(periodNum, shiftType)
            if (!periodConfigsMap.containsKey(key)) {
                periodConfigsMap[key] = PeriodConfig(
                    periodNumber = periodNum,
                    shiftType = shiftType,
                    startTimeMinutes = startMin,
                    endTimeMinutes = endMin
                )
            }

            items.add(
                ScheduleItem(
                    id = (i + 1).toLong(),
                    dayOfWeek = day,
                    subjectId = subjectId,
                    periodIndex = periodNum,
                    shiftType = shiftType,
                    classroom = finalRoom
                )
            )
        }

        return AiImportResult(
            subjects = subjects,
            scheduleItems = items,
            periodConfigs = periodConfigsMap.values.toList()
        )
    }

    private fun fixHexColor(colorStr: String): String {
        var c = colorStr.trim()
        if (!c.startsWith("#")) {
            c = "#$c"
        }
        if (c.length == 7) {
            return "#FF" + c.substring(1)
        }
        return c
    }
}
