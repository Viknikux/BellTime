package com.viknikux.belltime.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAcademicCalendarImporterTest {

    @Test
    fun importsVersion8AcademicCalendarWhenCalendarOverridesIsEmpty() {
        val json = """
            {
              "version": 8,
              "fileType": "BellTimeBackup",
              "sections": {
                "shift": false,
                "schedule": false,
                "personalData": false,
                "settings": false,
                "holidaysAndBreaks": true
              },
              "calendarOverrides": [],
              "academicCalendar": {
                "winterBreak": { "startDate": "2026-12-31", "endDate": "2027-01-20" },
                "summerBreak": { "startDate": "2027-06-11", "endDate": "2027-08-31" },
                "permanentHolidays": [
                  { "date": "01-19", "name": "Epiphany" },
                  { "date": "12-08", "name": "St. Clement" },
                  { "date": "05-01", "name": "" }
                ],
                "dateOverrides": [
                  { "dateIso": "2026-12-08", "note": "", "updatedAtMillis": 1796726704532 },
                  { "dateIso": "2027-01-19", "note": "Overlaps winter break", "updatedAtMillis": 1796726704999 }
                ]
              }
            }
        """.trimIndent()

        val result = BackupAcademicCalendarImporter.parse(json)

        assertTrue(result.warnings.isEmpty())
        assertNotNull(result.calendarDates)
        val dates = result.calendarDates!!
        assertEquals("2026-12-31", dates.winterStartDate)
        assertEquals("2027-01-20", dates.winterEndDate)
        assertEquals("2027-06-11", dates.summerStartDate)
        assertEquals("2027-08-31", dates.summerEndDate)
        assertEquals(3, dates.permanentHolidays.size)
        assertEquals("01-19", dates.permanentHolidays[0].date)
        assertEquals("12-08", dates.permanentHolidays[1].date)
        assertEquals("", dates.permanentHolidays[2].name)

        // Verify dateOverrides including empty note and winter break overlap
        assertTrue(result.hasHolidayOverridesSection)
        assertEquals(2, result.holidayOverrides.size)
        assertEquals("2026-12-08", result.holidayOverrides[0].dateIso)
        assertEquals("", result.holidayOverrides[0].note)
        assertEquals("HOLIDAY", result.holidayOverrides[0].kind)
        assertEquals(1796726704532L, result.holidayOverrides[0].updatedAtMillis)
        assertEquals("2027-01-19", result.holidayOverrides[1].dateIso)
        assertEquals("Overlaps winter break", result.holidayOverrides[1].note)
    }

    @Test
    fun skipsInvalidEntriesWithWarningsWithoutDroppingValidOnes() {
        val json = """
            {
              "version": 8,
              "sections": { "holidaysAndBreaks": true },
              "academicCalendar": {
                "winterBreak": { "startDate": "2026-12-31", "endDate": "2027-01-20" },
                "summerBreak": { "startDate": "", "endDate": "" },
                "permanentHolidays": [
                  { "date": "bad-date", "name": "Broken" },
                  { "monthDay": "09-08", "name": "Independence Day" }
                ],
                "dateOverrides": [
                  { "dateIso": "not-a-date", "note": "" },
                  { "dateIso": "2026-12-08", "note": "" }
                ]
              }
            }
        """.trimIndent()

        val result = BackupAcademicCalendarImporter.parse(json)

        assertEquals(2, result.warnings.size)
        assertEquals(1, result.calendarDates!!.permanentHolidays.size)
        assertEquals("09-08", result.calendarDates!!.permanentHolidays[0].date)
        assertEquals(1, result.holidayOverrides.size)
        assertEquals("2026-12-08", result.holidayOverrides[0].dateIso)
    }

    @Test
    fun respectsHolidaysAndBreaksSectionToggleWhenDisabled() {
        val json = """
            {
              "version": 8,
              "sections": { "holidaysAndBreaks": false, "settings": true },
              "academicCalendar": {
                "winterBreak": { "startDate": "2026-12-31", "endDate": "2027-01-20" },
                "summerBreak": { "startDate": "2027-06-11", "endDate": "2027-08-31" },
                "permanentHolidays": [{ "date": "01-19", "name": "Epiphany" }],
                "dateOverrides": [{ "dateIso": "2026-12-08", "note": "" }]
              }
            }
        """.trimIndent()

        val result = BackupAcademicCalendarImporter.parse(json)

        assertEquals(null, result.calendarDates)
        assertTrue(result.holidayOverrides.isEmpty())
        assertEquals(false, result.hasHolidayOverridesSection)
    }
}
