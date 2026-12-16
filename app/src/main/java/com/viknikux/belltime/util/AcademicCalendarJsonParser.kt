package com.viknikux.belltime.util

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class AcademicHolidayDate(val date: String, val name: String)

data class AcademicCalendarDates(
    val winterStartDate: String = "",
    val winterEndDate: String = "",
    val summerStartDate: String = "",
    val summerEndDate: String = "",
    val permanentHolidays: List<AcademicHolidayDate> = emptyList()
)

/** Parses the stable JSON schema used by academic-calendar AI imports and .btb exports. */
object AcademicCalendarJsonParser {
    private var cachedHolidayStorage: String? = null
    private var cachedHolidayDates: List<AcademicHolidayDate> = emptyList()

    fun parse(json: String): AcademicCalendarDates {
        val root = try {
            JSONObject(json)
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid JSON: ${error.message ?: "could not read the object"}")
        }

        val winter = parseRange(root.optJSONObject("winterBreak"), "winterBreak")
        val summer = parseRange(root.optJSONObject("summerBreak"), "summerBreak")
        val holidays = root.optJSONArray("permanentHolidays")
            ?: throw IllegalArgumentException("Missing 'permanentHolidays' array.")

        val parsedHolidays = buildList {
            for (index in 0 until holidays.length()) {
                val entry = holidays.optJSONObject(index)
                    ?: throw IllegalArgumentException("permanentHolidays[$index] must be an object.")
                val date = entry.optString("date").trim()
                val name = entry.optString("name").trim()
                validateMonthDay(date, "permanentHolidays[$index].date")
                if (name.isBlank()) throw IllegalArgumentException("permanentHolidays[$index].name cannot be blank.")
                add(AcademicHolidayDate(date, name))
            }
        }.distinctBy { it.date }

        return AcademicCalendarDates(
            winterStartDate = winter.first,
            winterEndDate = winter.second,
            summerStartDate = summer.first,
            summerEndDate = summer.second,
            permanentHolidays = parsedHolidays
        )
    }

    fun encodePermanentHolidays(holidays: List<AcademicHolidayDate>): String = JSONArray().apply {
        holidays.forEach { holiday ->
            put(JSONObject().put("monthDay", holiday.date).put("name", holiday.name))
        }
    }.toString()

    @Synchronized
    fun parseStoredPermanentHolidays(serialized: String): List<AcademicHolidayDate> {
        if (cachedHolidayStorage == serialized) return cachedHolidayDates
        val value = serialized.trim()
        if (value.isBlank()) {
            cachedHolidayStorage = serialized
            cachedHolidayDates = emptyList()
            return cachedHolidayDates
        }
        if (value.startsWith("[")) {
            val parsed = runCatching {
                val array = JSONArray(value)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val date = item.optString("monthDay", item.optString("date")).trim()
                        val name = item.optString("name").trim()
                        if (runCatching { validateMonthDay(date, "holiday date") }.isSuccess) {
                            add(AcademicHolidayDate(date, name))
                        }
                    }
                }
            }.getOrDefault(emptyList())
            cachedHolidayStorage = serialized
            cachedHolidayDates = parsed
            return parsed
        }

        val parsed = value.split(',').mapNotNull { item ->
            val parts = item.trim().split(':', limit = 2)
            val date = parts.firstOrNull()?.trim().orEmpty()
            val name = parts.getOrNull(1)?.trim().orEmpty()
            if (runCatching { validateMonthDay(date, "holiday date") }.isSuccess) AcademicHolidayDate(date, name) else null
        }
        cachedHolidayStorage = serialized
        cachedHolidayDates = parsed
        return parsed
    }

    private fun parseRange(range: JSONObject?, label: String): Pair<String, String> {
        if (range == null) throw IllegalArgumentException("Missing '$label' object.")
        val start = range.optString("startDate")
            .ifBlank { range.optString("${label}Start") }
            .ifBlank { range.optString("start") }
            .trim()
        val end = range.optString("endDate")
            .ifBlank { range.optString("${label}End") }
            .ifBlank { range.optString("end") }
            .trim()
        if (start.isBlank() && end.isBlank()) return "" to ""
        if (start.isBlank() || end.isBlank()) {
            throw IllegalArgumentException("$label must include both startDate and endDate, or leave both empty.")
        }
        val parsedStart = parseIsoDate(start, "$label.startDate")
        val parsedEnd = parseIsoDate(end, "$label.endDate")
        if (parsedEnd.isBefore(parsedStart)) throw IllegalArgumentException("$label.endDate must be on or after startDate.")
        return start to end
    }

    private fun parseIsoDate(value: String, field: String): LocalDate = try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        throw IllegalArgumentException("$field must use YYYY-MM-DD format.")
    }

    private fun validateMonthDay(value: String, field: String) {
        if (!value.matches(Regex("\\d{2}-\\d{2}"))) {
            throw IllegalArgumentException("$field must use MM-DD format.")
        }
        try {
            LocalDate.parse("2000-$value")
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("$field is not a valid calendar date.")
        }
    }
}
