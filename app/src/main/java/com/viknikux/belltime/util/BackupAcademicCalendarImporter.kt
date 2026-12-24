package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.CalendarDateOverride
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class BackupAcademicCalendarImportResult(
    val calendarDates: AcademicCalendarDates?,
    val holidayOverrides: List<CalendarDateOverride>,
    val hasHolidayOverridesSection: Boolean,
    val warnings: List<String> = emptyList()
)

/**
 * Pure-Kotlin parser for .btb academic calendar sections (`version: 8` and legacy formats).
 * Uses kotlinx.serialization.json so it runs identically on Android and JVM unit tests
 * without depending on Android's stubbed org.json classes. Keeps partial valid entries while
 * collecting human-readable warnings so callers can log them instead of silently dropping data.
 */
object BackupAcademicCalendarImporter {
    private val ISO_DATE_REGEX = Regex("\\d{4}-\\d{2}-\\d{2}")
    private val MONTH_DAY_REGEX = Regex("\\d{2}-\\d{2}")
    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun shouldImportHolidaysAndBreaks(root: JsonObject): Boolean {
        val sections = root["sections"] as? JsonObject ?: return true
        return sections.optBoolean("holidaysAndBreaks")
            ?: sections.optBoolean("settings")
            ?: false
    }

    fun parse(
        jsonString: String,
        includeHolidaysAndBreaks: Boolean? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): BackupAcademicCalendarImportResult {
        val root = runCatching { jsonParser.parseToJsonElement(jsonString) as? JsonObject }
            .getOrNull()
            ?: return BackupAcademicCalendarImportResult(
                calendarDates = null,
                holidayOverrides = emptyList(),
                hasHolidayOverridesSection = false,
                warnings = listOf("Backup root is not a valid JSON object.")
            )

        val shouldImport = includeHolidaysAndBreaks ?: shouldImportHolidaysAndBreaks(root)
        if (!shouldImport) {
            return BackupAcademicCalendarImportResult(
                calendarDates = null,
                holidayOverrides = emptyList(),
                hasHolidayOverridesSection = false
            )
        }

        val warnings = mutableListOf<String>()
        val calendarJson = root["academicCalendar"] as? JsonObject

        val calendarDates: AcademicCalendarDates? = if (calendarJson != null) {
            parseAcademicCalendarObject(calendarJson, warnings)
        } else {
            val legacySettings = root["appSettings"] as? JsonObject
            if (legacySettings != null && listOf(
                    "winterBreakStartIso", "winterBreakEndIso", "summerBreakStartIso",
                    "summerBreakEndIso", "permanentHolidays",
                    "winterBreakStart", "winterBreakEnd", "summerBreakStart", "summerBreakEnd"
                ).any { it in legacySettings }
            ) {
                AcademicCalendarDates(
                    winterStartDate = legacySettings.optString("winterBreakStartIso")
                        .ifBlank { legacySettings.optString("winterBreakStart") }.trim(),
                    winterEndDate = legacySettings.optString("winterBreakEndIso")
                        .ifBlank { legacySettings.optString("winterBreakEnd") }.trim(),
                    summerStartDate = legacySettings.optString("summerBreakStartIso")
                        .ifBlank { legacySettings.optString("summerBreakStart") }.trim(),
                    summerEndDate = legacySettings.optString("summerBreakEndIso")
                        .ifBlank { legacySettings.optString("summerBreakEnd") }.trim(),
                    permanentHolidays = parseStoredPermanentHolidaysPure(
                        legacySettings.optString("permanentHolidays")
                    )
                )
            } else null
        }

        val hasOverridesSection = calendarJson != null && "dateOverrides" in calendarJson
        val holidayOverrides = buildList {
            val array = calendarJson?.get("dateOverrides") as? JsonArray
            if (array != null) {
                array.forEachIndexed { index, element ->
                    val obj = element as? JsonObject
                    if (obj == null) {
                        warnings.add("Skipped non-object academicCalendar.dateOverrides[$index].")
                        return@forEachIndexed
                    }
                    val date = obj.optString("dateIso").ifBlank { obj.optString("date") }.trim()
                    if (!date.matches(ISO_DATE_REGEX)) {
                        warnings.add("Skipped invalid date '$date' at academicCalendar.dateOverrides[$index].")
                        return@forEachIndexed
                    }
                    add(
                        CalendarDateOverride(
                            dateIso = date,
                            kind = "HOLIDAY",
                            note = obj.optString("note"),
                            updatedAtMillis = obj.optLong("updatedAtMillis", nowMillis)
                        )
                    )
                }
            }
        }

        return BackupAcademicCalendarImportResult(
            calendarDates = calendarDates,
            holidayOverrides = holidayOverrides,
            hasHolidayOverridesSection = hasOverridesSection,
            warnings = warnings
        )
    }

    private fun parseAcademicCalendarObject(
        calendarJson: JsonObject,
        warnings: MutableList<String>
    ): AcademicCalendarDates {
        val winterObj = calendarJson["winterBreak"] as? JsonObject
        val summerObj = calendarJson["summerBreak"] as? JsonObject
        val winterStart = winterObj?.optString("startDate")
            ?.ifBlank { winterObj.optString("winterBreakStart") }
            ?.ifBlank { winterObj.optString("start") }
            .orEmpty()
            .ifBlank {
                calendarJson.optString("winterBreakStartIso")
                    .ifBlank { calendarJson.optString("winterBreakStart") }
            }
            .trim()
        val winterEnd = winterObj?.optString("endDate")
            ?.ifBlank { winterObj.optString("winterBreakEnd") }
            ?.ifBlank { winterObj.optString("end") }
            .orEmpty()
            .ifBlank {
                calendarJson.optString("winterBreakEndIso")
                    .ifBlank { calendarJson.optString("winterBreakEnd") }
            }
            .trim()
        val summerStart = summerObj?.optString("startDate")
            ?.ifBlank { summerObj.optString("summerBreakStart") }
            ?.ifBlank { summerObj.optString("start") }
            .orEmpty()
            .ifBlank {
                calendarJson.optString("summerBreakStartIso")
                    .ifBlank { calendarJson.optString("summerBreakStart") }
            }
            .trim()
        val summerEnd = summerObj?.optString("endDate")
            ?.ifBlank { summerObj.optString("summerBreakEnd") }
            ?.ifBlank { summerObj.optString("end") }
            .orEmpty()
            .ifBlank {
                calendarJson.optString("summerBreakEndIso")
                    .ifBlank { calendarJson.optString("summerBreakEnd") }
            }
            .trim()

        val holidaysArray = calendarJson["permanentHolidays"] as? JsonArray
        val parsedHolidays = buildList {
            if (holidaysArray != null) {
                holidaysArray.forEachIndexed { index, element ->
                    val entry = element as? JsonObject
                    if (entry == null) {
                        warnings.add("Skipped non-object academicCalendar.permanentHolidays[$index].")
                        return@forEachIndexed
                    }
                    val date = entry.optString("date").ifBlank { entry.optString("monthDay") }.trim()
                    if (!date.matches(MONTH_DAY_REGEX)) {
                        warnings.add("Skipped invalid MM-DD date '$date' at academicCalendar.permanentHolidays[$index].")
                        return@forEachIndexed
                    }
                    val name = entry.optString("name").trim()
                    add(AcademicHolidayDate(date, name))
                }
            }
        }.distinctBy { it.date }

        return AcademicCalendarDates(
            winterStartDate = winterStart,
            winterEndDate = winterEnd,
            summerStartDate = summerStart,
            summerEndDate = summerEnd,
            permanentHolidays = parsedHolidays
        )
    }

    private fun parseStoredPermanentHolidaysPure(serialized: String): List<AcademicHolidayDate> {
        val value = serialized.trim()
        if (value.isBlank()) return emptyList()
        if (value.startsWith("[")) {
            val array = runCatching { jsonParser.parseToJsonElement(value) as? JsonArray }.getOrNull()
                ?: return emptyList()
            return buildList {
                array.forEach { element ->
                    val obj = element as? JsonObject ?: return@forEach
                    val date = obj.optString("monthDay").ifBlank { obj.optString("date") }.trim()
                    if (date.matches(MONTH_DAY_REGEX)) {
                        add(AcademicHolidayDate(date, obj.optString("name").trim()))
                    }
                }
            }
        }
        return value.split(',').mapNotNull { item ->
            val parts = item.trim().split(':', limit = 2)
            val date = parts.firstOrNull()?.trim().orEmpty()
            val name = parts.getOrNull(1)?.trim().orEmpty()
            if (date.matches(MONTH_DAY_REGEX)) AcademicHolidayDate(date, name) else null
        }
    }

    private fun JsonObject.optString(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.optBoolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.optLong(key: String, defaultValue: Long): Long =
        runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull() ?: defaultValue
}
