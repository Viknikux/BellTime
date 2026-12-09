package com.viknikux.belltime

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.ShiftRotation
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.MasterBellSchedule
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import com.viknikux.belltime.util.AiScheduleParser
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.DeveloperClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class DataLayerUnitTest {

    @Test
    fun testTimeUtilsFormattingAndParsing() {
        // Test formatMinutesToTime
        assertEquals("08:00 AM", TimeUtils.formatMinutesToTime(480, is24HourFormat = false))
        assertEquals("01:25 PM", TimeUtils.formatMinutesToTime(805, is24HourFormat = false))
        assertEquals("08:00", TimeUtils.formatMinutesToTime(480, is24HourFormat = true))
        assertEquals("13:25", TimeUtils.formatMinutesToTime(805, is24HourFormat = true))

        // Test parseTimeToMinutes
        assertEquals(480, TimeUtils.parseTimeToMinutes("08:00 AM"))
        assertEquals(805, TimeUtils.parseTimeToMinutes("1:25 PM"))
        assertEquals(870, TimeUtils.parseTimeToMinutes("14:30"))
        assertEquals(480, TimeUtils.parseTimeToMinutes("480"))
    }

    @Test
    fun developerClockOverridesAppDateTimeAndCanReset() {
        val simulatedCalendar = Calendar.getInstance().apply {
            clear()
            set(2030, Calendar.MARCH, 9, 8, 45, 12)
        }
        val simulatedMillis = simulatedCalendar.timeInMillis
        try {
            DeveloperClock.setSimulation(simulatedMillis)

            assertEquals(TimeUtils.getTodayIsoDate(simulatedMillis), TimeUtils.getTodayIsoDate())
            assertEquals(TimeUtils.getBellTimeDayOfWeekAt(simulatedMillis), TimeUtils.getBellTimeDayOfWeek())
            assertEquals(
                TimeUtils.getCurrentSecondsFromMidnight(simulatedMillis),
                TimeUtils.getCurrentSecondsFromMidnight()
            )
            assertTrue(DeveloperClock.state.value.enabled)
        } finally {
            DeveloperClock.restoreBackupState(DeveloperClock.BackupState(false, false, false, null))
        }
        assertFalse(DeveloperClock.state.value.enabled)
    }

    @Test
    fun developerModeUnlockAndClockCanBeBackedUpAndRestored() {
        val simulatedCalendar = Calendar.getInstance().apply {
            clear()
            set(2031, Calendar.APRIL, 12, 9, 20, 0)
        }
        try {
            DeveloperClock.enableDeveloperMode()
            DeveloperClock.setSimulation(simulatedCalendar.timeInMillis)
            val backup = DeveloperClock.exportBackupState()

            DeveloperClock.disableDeveloperMode()
            assertFalse(DeveloperClock.state.value.developerModeUnlocked)
            assertFalse(DeveloperClock.state.value.developerModeEnabled)
            assertFalse(DeveloperClock.state.value.enabled)

            DeveloperClock.restoreBackupState(backup)
            assertTrue(DeveloperClock.state.value.developerModeUnlocked)
            assertTrue(DeveloperClock.state.value.developerModeEnabled)
            assertTrue(DeveloperClock.state.value.enabled)
            assertEquals(
                TimeUtils.getTodayIsoDate(simulatedCalendar.timeInMillis),
                TimeUtils.getTodayIsoDate()
            )
        } finally {
            DeveloperClock.restoreBackupState(DeveloperClock.BackupState(false, false, false, null))
        }
    }

    @Test
    fun testShiftRotationEngine() {
        val baseDate = java.time.LocalDate.of(2025, 5, 12)
        val zone = java.time.ZoneId.systemDefault()
        fun millis(days: Long) = baseDate.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()

        val now = millis(0)

        // 1. Test 2-WEEK Block Rotation (Starting Shift 1)
        val rotationTwoWeek1 = ShiftRotation(
            id = 1,
            rotationType = "2-WEEK",
            currentShift = 1,
            shiftStartDateMillis = now
        )

        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(0), rotationTwoWeek1))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(7), rotationTwoWeek1))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(14), rotationTwoWeek1))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(21), rotationTwoWeek1))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(28), rotationTwoWeek1))

        // 2. Test 2-WEEK Block Rotation (Starting Shift 2)
        val rotationTwoWeek2 = ShiftRotation(
            id = 1,
            rotationType = "2-WEEK",
            currentShift = 2,
            shiftStartDateMillis = now
        )

        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(0), rotationTwoWeek2))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(7), rotationTwoWeek2))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(14), rotationTwoWeek2))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(21), rotationTwoWeek2))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(28), rotationTwoWeek2))

        // 3. Test 1-WEEK Alternating Rotation
        val rotationOneWeek = ShiftRotation(
            id = 1,
            rotationType = "1-WEEK",
            currentShift = 1,
            shiftStartDateMillis = now
        )

        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(0), rotationOneWeek))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(7), rotationOneWeek))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(14), rotationOneWeek))

        // 4. Test DAILY Rotation
        val rotationDaily = ShiftRotation(
            id = 1,
            rotationType = "DAILY",
            currentShift = 1,
            shiftStartDateMillis = now
        )

        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(0), rotationDaily))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(1), rotationDaily))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(2), rotationDaily))
    }

    @Test
    fun testShiftRotationEngineStartEndDates() {
        val baseDate = java.time.LocalDate.of(2025, 5, 12)
        val zone = java.time.ZoneId.systemDefault()
        fun millis(days: Long) = baseDate.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()

        val now = millis(0)

        val rotationWithDates = ShiftRotation(
            id = 1,
            rotationType = "2-WEEK",
            currentShift = 2,
            shiftStartDateMillis = now,
            shiftEndDateMillis = millis(6) // 7 days block (Mon-Sun)
        )

        val blockDays = ShiftRotationEngine.calculateBlockDurationDays(rotationWithDates.shiftStartDateMillis, rotationWithDates.shiftEndDateMillis)
        assertEquals(7L, blockDays)

        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(0), rotationWithDates))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(6), rotationWithDates))
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(millis(7), rotationWithDates))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(millis(14), rotationWithDates))
    }

    @Test
    fun testAiScheduleParser() {
        val prompt = AiScheduleParser.getAiImportPrompt()
        assertTrue(prompt.contains("subjects"))
        assertTrue(prompt.contains("scheduleItems"))
        assertTrue(prompt.contains("Shift 1"))
        assertTrue(prompt.contains("Shift 2"))
        assertTrue(prompt.contains("shiftType"))

        val sampleJson = """
            {
              "subjects": [
                {
                  "name": "Mathematics",
                  "colorHex": "#4CAF50",
                  "classroom": "Room 101",
                  "teacher": "Mr. Smith",
                  "note": "Calculator needed"
                }
              ],
              "scheduleItems": [
                {
                  "subjectName": "Mathematics",
                  "dayOfWeek": 1,
                  "startTime": "08:00 AM",
                  "endTime": "08:45 AM",
                  "periodNumber": 1,
                  "shiftType": 0
                }
              ]
            }
        """.trimIndent()

        val result = AiScheduleParser.parseScheduleJson(sampleJson)
        assertEquals(1, result.subjects.size)
        assertEquals("Mathematics", result.subjects[0].name)
        assertEquals("#FF4CAF50", result.subjects[0].colorHex)

        assertEquals(1, result.scheduleItems.size)
        assertEquals(1, result.scheduleItems[0].periodNumber)

        assertEquals(1, result.periodConfigs.size)
        assertEquals(480, result.periodConfigs[0].startTimeMinutes)
        assertEquals(525, result.periodConfigs[0].endTimeMinutes)
    }

    @Test
    fun testPeriodConfigResolutionAndFallback() {
        val configs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 0, startTimeMinutes = 480, endTimeMinutes = 525),
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 0, startTimeMinutes = 535, endTimeMinutes = 580)
        )

        // Custom config period 1
        val (p1Start, p1End) = PeriodResolver.resolvePeriodTimes(1, 0, configs)
        assertEquals(480, p1Start)
        assertEquals(525, p1End)

        // Custom config period 2
        val (p2Start, p2End) = PeriodResolver.resolvePeriodTimes(2, 0, configs)
        assertEquals(535, p2Start)
        assertEquals(580, p2End)

        // Fallback for unconfigured period 3 (45 min + 10 min break fallback)
        val (p3Start, p3End) = PeriodResolver.resolvePeriodTimes(3, 0, configs)
        assertEquals(590, p3Start) // 480 + (3-1)*55 = 590 (09:50 AM)
        assertEquals(635, p3End)   // 590 + 45 = 635 (10:35 AM)
    }

    @Test
    fun testDeterminePeriodState() {
        val mathSubject = Subject(id = 1, name = "Math", colorHex = "#FF0000")
        val englishSubject = Subject(id = 2, name = "English", colorHex = "#00FF00")

        val configs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 0, startTimeMinutes = 480, endTimeMinutes = 525),
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 0, startTimeMinutes = 535, endTimeMinutes = 580)
        )

        val item1 = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1)
        val item2 = ScheduleItem(id = 2, dayOfWeek = 1, subjectId = 2, periodIndex = 2)

        val scheduleList = listOf(
            ScheduleItemWithSubject(item1, mathSubject),
            ScheduleItemWithSubject(item2, englishSubject)
        )

        // Before school (7:30 AM = 450 min)
        val beforeState = TimeUtils.determinePeriodState(scheduleList, configs, 450)
        assertTrue(beforeState is PeriodState.BeforeSchool)
        assertEquals(30, (beforeState as PeriodState.BeforeSchool).minutesUntilStart)

        // In period 1 (8:15 AM = 495 min)
        val periodState = TimeUtils.determinePeriodState(scheduleList, configs, 495)
        assertTrue(periodState is PeriodState.InPeriod)
        val inPeriod = periodState as PeriodState.InPeriod
        assertEquals("Math", inPeriod.subject?.name)
        assertEquals(30, inPeriod.minutesRemaining)

        // In break (8:50 AM = 530 min)
        val breakState = TimeUtils.determinePeriodState(scheduleList, configs, 530)
        assertTrue(breakState is PeriodState.InBreak)
        val inBreak = breakState as PeriodState.InBreak
        assertEquals("Math", inBreak.previousSubject?.name)
        assertEquals("English", inBreak.nextSubject?.name)
        assertEquals(5, inBreak.minutesRemaining)

        // After school (10:00 AM = 600 min)
        val afterState = TimeUtils.determinePeriodState(scheduleList, configs, 600)
        assertTrue(afterState is PeriodState.AfterSchool)
    }

    @Test
    fun testDetermineDetailedPeriodState() {
        val math = Subject(id = 1, name = "Mathematics", colorHex = "#4CAF50", classroom = "Room 204")
        val physics = Subject(id = 2, name = "Physics", colorHex = "#2196F3", classroom = "Lab 108")

        val configs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 0, startTimeMinutes = 480, endTimeMinutes = 525), // 8:00 - 8:45 AM
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 0, startTimeMinutes = 535, endTimeMinutes = 580)  // 8:55 - 9:40 AM
        )

        val item1 = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1)
        val item2 = ScheduleItem(id = 2, dayOfWeek = 1, subjectId = 2, periodIndex = 2)

        val schedule = listOf(ScheduleItemWithSubject(item1, math), ScheduleItemWithSubject(item2, physics))

        // 1. InClass at 8:14:30 AM (29670 seconds)
        val inClassState = TimeUtils.determineDetailedPeriodState(schedule, configs, currentSeconds = 29670)
        assertTrue(inClassState is PeriodState.InClass)
        val inClass = inClassState as PeriodState.InClass
        assertEquals("Mathematics", inClass.subject?.name)
        assertEquals(30, inClass.remainingMinutes)
        assertEquals(30, inClass.remainingSeconds)
        assertEquals("Physics", inClass.nextSubjectName)
        assertEquals("Lab 108", inClass.nextClassroom)

        // 2. InBreak at 8:48:10 AM (31690 seconds)
        val breakState = TimeUtils.determineDetailedPeriodState(schedule, configs, currentSeconds = 31690)
        assertTrue(breakState is PeriodState.InBreak)
        val inBreak = breakState as PeriodState.InBreak
        assertEquals("Physics", inBreak.nextSubjectName)
        assertEquals(6, inBreak.remainingMinutes)
        assertEquals(50, inBreak.remainingSeconds)

        // 3. OffHours before school at 7:30 AM (27000 seconds)
        val beforeState = TimeUtils.determineDetailedPeriodState(schedule, configs, currentSeconds = 27000)
        assertTrue(beforeState is PeriodState.OffHours)
        val offHoursBefore = beforeState as PeriodState.OffHours
        assertTrue(offHoursBefore.isBeforeSchool)
        assertEquals("08:00 AM", offHoursBefore.schoolStartTomorrowTime)

        // 4. No schedule configured
        val emptyDbState = TimeUtils.determineDetailedPeriodState(emptyList(), configs, currentSeconds = 29670, isDatabaseEmpty = true)
        assertTrue(emptyDbState is PeriodState.NoScheduleConfigured)
    }

    @Test
    fun testSecondShiftPeriodState() {
        val history = Subject(id = 10, name = "History", colorHex = "#FF9800", classroom = "Room 301")
        val biology = Subject(id = 11, name = "Biology", colorHex = "#4CAF50", classroom = "Lab 202")

        val configs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 2, startTimeMinutes = 780, endTimeMinutes = 825), // 13:00 - 13:45
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 2, startTimeMinutes = 835, endTimeMinutes = 880)  // 13:55 - 14:40
        )

        val item1 = ScheduleItem(id = 10, dayOfWeek = 1, subjectId = 10, periodIndex = 1, shiftType = 2)
        val item2 = ScheduleItem(id = 11, dayOfWeek = 1, subjectId = 11, periodIndex = 2, shiftType = 2)

        val secondShiftSchedule = listOf(
            ScheduleItemWithSubject(item1, history),
            ScheduleItemWithSubject(item2, biology)
        )

        // At 13:30 PM (810 min = 48,600 sec), should be InClass for History
        val inClass1330 = TimeUtils.determineDetailedPeriodState(secondShiftSchedule, configs, currentSeconds = 48600)
        assertTrue(inClass1330 is PeriodState.InClass)
        val state1330 = inClass1330 as PeriodState.InClass
        assertEquals("History", state1330.subject?.name)
        assertEquals(15, state1330.remainingMinutes)
        assertEquals("Biology", state1330.nextSubjectName)

        // At 13:50 PM (830 min = 49,800 sec), should be InBreak before Biology
        val break1350 = TimeUtils.determineDetailedPeriodState(secondShiftSchedule, configs, currentSeconds = 49800)
        assertTrue(break1350 is PeriodState.InBreak)
        val state1350 = break1350 as PeriodState.InBreak
        assertEquals("Biology", state1350.nextSubjectName)
        assertEquals(5, state1350.remainingMinutes)

        // At 11:00 AM (660 min = 39,600 sec), should be OffHours before 2nd shift starts
        val before1100 = TimeUtils.determineDetailedPeriodState(secondShiftSchedule, configs, currentSeconds = 39600)
        assertTrue(before1100 is PeriodState.OffHours)
        val state1100 = before1100 as PeriodState.OffHours
        assertTrue(state1100.isBeforeSchool)
        assertEquals("01:00 PM", state1100.schoolStartTomorrowTime)
    }

    @Test
    fun testMasterBellSchedulePerShiftAndProfile() {
        val masterConfigs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 1, startTimeMinutes = 480, endTimeMinutes = 525, profileId = 1L), // Shift 1 Period 1: 08:00 - 08:45
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 1, startTimeMinutes = 530, endTimeMinutes = 575, profileId = 1L), // Shift 1 Period 2: 08:50 - 09:35
            PeriodConfig(id = 3, periodNumber = 1, shiftType = 2, startTimeMinutes = 780, endTimeMinutes = 825, profileId = 1L), // Shift 2 Period 1: 13:00 - 13:45
            PeriodConfig(id = 4, periodNumber = 2, shiftType = 2, startTimeMinutes = 830, endTimeMinutes = 875, profileId = 1L)  // Shift 2 Period 2: 13:50 - 14:35
        )

        val masterShift1 = MasterBellSchedule(profileId = 1L, shiftType = 1, periodConfigs = masterConfigs)
        val masterShift2 = MasterBellSchedule(profileId = 1L, shiftType = 2, periodConfigs = masterConfigs)

        val p1Shift1Time = masterShift1.getTimeForPeriod(1)
        assertNotNull(p1Shift1Time)
        assertEquals(480, p1Shift1Time!!.first)
        assertEquals(525, p1Shift1Time.second)

        val p1Shift2Time = masterShift2.getTimeForPeriod(1)
        assertNotNull(p1Shift2Time)
        assertEquals(780, p1Shift2Time!!.first)
        assertEquals(825, p1Shift2Time.second)

        // Dynamic resolution via PeriodResolver
        val (s1p1Start, s1p1End) = PeriodResolver.resolvePeriodTimes(1, shiftType = 1, periodConfigs = masterConfigs)
        assertEquals(480, s1p1Start)
        assertEquals(525, s1p1End)

        val (s2p1Start, s2p1End) = PeriodResolver.resolvePeriodTimes(1, shiftType = 2, periodConfigs = masterConfigs)
        assertEquals(780, s2p1Start)
        assertEquals(825, s2p1End)
    }

    @Test
    fun testLabelOnlySwappingLeavesTimestampsImmutableAtPeriodSlots() {
        val mathSubject = Subject(id = 101, name = "Mathematics", colorHex = "#4CAF50")
        val physicsSubject = Subject(id = 102, name = "Physics", colorHex = "#2196F3")

        val periodConfigs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 1, startTimeMinutes = 480, endTimeMinutes = 525), // Period 1: 08:00 - 08:45
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 1, startTimeMinutes = 530, endTimeMinutes = 575)  // Period 2: 08:50 - 09:35
        )

        // Initial setup: Subject 1 (Math) at Period 1, Subject 2 (Physics) at Period 2
        val slot1 = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = mathSubject.id, periodIndex = 1, shiftType = 1)
        val slot2 = ScheduleItem(id = 2, dayOfWeek = 1, subjectId = physicsSubject.id, periodIndex = 2, shiftType = 1)

        val resolvedInitialSlot1 = PeriodResolver.resolveItem(ScheduleItemWithSubject(slot1, mathSubject), periodConfigs)
        val resolvedInitialSlot2 = PeriodResolver.resolveItem(ScheduleItemWithSubject(slot2, physicsSubject), periodConfigs)

        // Before swap: Math is at Period 1 time (480-525), Physics is at Period 2 time (530-575)
        assertEquals(480, resolvedInitialSlot1.startTimeMinutes)
        assertEquals(525, resolvedInitialSlot1.endTimeMinutes)
        assertEquals("Mathematics", resolvedInitialSlot1.subject?.name)

        assertEquals(530, resolvedInitialSlot2.startTimeMinutes)
        assertEquals(575, resolvedInitialSlot2.endTimeMinutes)
        assertEquals("Physics", resolvedInitialSlot2.subject?.name)

        // PERFORM LABEL-ONLY SWAP: Only swap subject assignments between slot 1 (periodNumber=1) and slot 2 (periodNumber=2)
        val swappedSlot1 = slot1.copy(subjectId = physicsSubject.id)
        val swappedSlot2 = slot2.copy(subjectId = mathSubject.id)

        val resolvedSwappedSlot1 = PeriodResolver.resolveItem(ScheduleItemWithSubject(swappedSlot1, physicsSubject), periodConfigs)
        val resolvedSwappedSlot2 = PeriodResolver.resolveItem(ScheduleItemWithSubject(swappedSlot2, mathSubject), periodConfigs)

        // AFTER SWAP:
        // Period 1's slot now contains Subject 2 (Physics), but its time is STILL Period 1's configured time (480-525 / 08:00 - 08:45)!
        assertEquals(1, resolvedSwappedSlot1.periodNumber)
        assertEquals("Physics", resolvedSwappedSlot1.subject?.name)
        assertEquals(480, resolvedSwappedSlot1.startTimeMinutes)
        assertEquals(525, resolvedSwappedSlot1.endTimeMinutes)

        // Period 2's slot now contains Subject 1 (Math), but its time is STILL Period 2's configured time (530-575 / 08:50 - 09:35)!
        assertEquals(2, resolvedSwappedSlot2.periodNumber)
        assertEquals("Mathematics", resolvedSwappedSlot2.subject?.name)
        assertEquals(530, resolvedSwappedSlot2.startTimeMinutes)
        assertEquals(575, resolvedSwappedSlot2.endTimeMinutes)

        // Subject 1 (Math) is now at Period 2's time (08:50 - 09:35), and Subject 2 (Physics) is now at Period 1's time (08:00 - 08:45).
        // Timestamps were NOT copied or swapped; they remained strictly owned by period 1 and period 2!
    }

    @Test
    fun testDynamicTimeResolutionWithQuickShiftOffset() {
        val mathSubject = Subject(id = 1, name = "Math", colorHex = "#4CAF50")
        val configs = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 1, startTimeMinutes = 480, endTimeMinutes = 525)
        )
        val item = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1, shiftType = 1)
        val itemWithSub = ScheduleItemWithSubject(item, mathSubject)

        // QuickShift lengthens the class; the configured first bell stays fixed.
        val resolvedWithOffset = PeriodResolver.resolveItem(itemWithSub, configs, quickShiftOffsetMinutes = 15)
        assertEquals(480, resolvedWithOffset.startTimeMinutes) // 08:00 AM
        assertEquals(540, resolvedWithOffset.endTimeMinutes)   // 09:00 AM

        // Negative QuickShift shortens the class without moving its first bell.
        val resolvedNegativeOffset = PeriodResolver.resolveItem(itemWithSub, configs, quickShiftOffsetMinutes = -10)
        assertEquals(480, resolvedNegativeOffset.startTimeMinutes) // 08:00 AM
        assertEquals(515, resolvedNegativeOffset.endTimeMinutes)   // 08:35 AM

        val resolvedSchedule = QuickShiftScheduleResolver.resolveItems(
            baseItems = listOf(itemWithSub),
            periodConfigs = configs,
            quickShift = com.viknikux.belltime.data.entity.QuickShift(
                dateIso = "2026-11-30",
                overrideScheduleJson = null,
                quickShiftMinutes = 5
            ),
            activeShiftType = 1
        ).single()
        assertEquals(480, resolvedSchedule.startTimeMinutes)
        assertEquals(530, resolvedSchedule.endTimeMinutes)
    }

    @Test
    fun testQuickShiftOffsetKeepsMasterSlotTimesImmutable() {
        val math = Subject(id = 1, name = "Math", colorHex = "#4CAF50")
        val physics = Subject(id = 2, name = "Physics", colorHex = "#2196F3")
        val masterSlots = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 1, startTimeMinutes = 450, endTimeMinutes = 495),
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 1, startTimeMinutes = 505, endTimeMinutes = 550)
        )
        val originalMasterSlots = masterSlots.toList()
        val baseItems = listOf(
            ScheduleItemWithSubject(ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1, shiftType = 1), math),
            ScheduleItemWithSubject(ScheduleItem(id = 2, dayOfWeek = 1, subjectId = 2, periodIndex = 2, shiftType = 1), physics)
        )
        val reorderedItems = listOf(
            baseItems[1].copy(scheduleItem = baseItems[1].scheduleItem.copy(periodIndex = 1)),
            baseItems[0].copy(scheduleItem = baseItems[0].scheduleItem.copy(periodIndex = 2))
        )

        val shifted = QuickShiftScheduleResolver.resolveItems(
            baseItems = reorderedItems,
            periodConfigs = masterSlots,
            quickShift = QuickShift(dateIso = "2026-12-02", quickShiftMinutes = 30),
            activeShiftType = 1
        )
        assertEquals("Physics", shifted[0].subject?.name)
        assertEquals(450, shifted[0].startTimeMinutes) // Slot 1 keeps its configured 07:30 start.
        assertEquals(525, shifted[0].endTimeMinutes)
        assertEquals("Math", shifted[1].subject?.name)
        assertEquals(535, shifted[1].startTimeMinutes) // The configured 10-minute gap follows the longer class.
        assertEquals(610, shifted[1].endTimeMinutes)

        val shiftedByFive = QuickShiftScheduleResolver.resolveItems(
            baseItems = baseItems,
            periodConfigs = masterSlots,
            quickShift = QuickShift(dateIso = "2026-12-02", quickShiftMinutes = 5),
            activeShiftType = 1
        )
        assertEquals(450, shiftedByFive[0].startTimeMinutes)
        assertEquals(500, shiftedByFive[0].endTimeMinutes)
        assertEquals(510, shiftedByFive[1].startTimeMinutes)
        assertEquals(560, shiftedByFive[1].endTimeMinutes)

        val shiftedEarlier = QuickShiftScheduleResolver.resolveItems(
            baseItems = baseItems,
            periodConfigs = masterSlots,
            quickShift = QuickShift(dateIso = "2026-12-02", quickShiftMinutes = -30),
            activeShiftType = 1
        )
        assertEquals(450, shiftedEarlier[0].startTimeMinutes)
        assertEquals(465, shiftedEarlier[0].endTimeMinutes)
        assertEquals(475, shiftedEarlier[1].startTimeMinutes)
        assertEquals(490, shiftedEarlier[1].endTimeMinutes)

        val reset = QuickShiftScheduleResolver.resolveItems(
            baseItems = baseItems,
            periodConfigs = masterSlots,
            quickShift = null,
            activeShiftType = 1
        )
        assertEquals(450, reset[0].startTimeMinutes)
        assertEquals(495, reset[0].endTimeMinutes)
        val explicitZero = QuickShiftScheduleResolver.resolveItems(
            baseItems = baseItems,
            periodConfigs = masterSlots,
            quickShift = QuickShift(dateIso = "2026-12-02", quickShiftMinutes = 0),
            activeShiftType = 1
        )
        assertEquals(
            reset.map { it.startTimeMinutes to it.endTimeMinutes },
            explicitZero.map { it.startTimeMinutes to it.endTimeMinutes }
        )
        assertEquals(originalMasterSlots, masterSlots)
    }

    @Test
    fun testReorderingOrSwappingUpdatesPeriodIndexAndInheritsMasterSlotTimeframes() {
        val mathSubject = Subject(id = 101, name = "Mathematics", colorHex = "#4CAF50")
        val physicsSubject = Subject(id = 102, name = "Physics", colorHex = "#2196F3")

        // Master bell schedule for Shift 2: Period 1 (13:30 - 14:15 = 810..855), Period 2 (14:20 - 15:05 = 860..905)
        val masterBellSchedule = listOf(
            PeriodConfig(id = 1, periodNumber = 1, shiftType = 2, startTimeMinutes = 810, endTimeMinutes = 855),
            PeriodConfig(id = 2, periodNumber = 2, shiftType = 2, startTimeMinutes = 860, endTimeMinutes = 905)
        )

        // Class A (Math) at periodIndex = 1, Class B (Physics) at periodIndex = 2
        val classA = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = mathSubject.id, periodIndex = 1, shiftType = 2)
        val classB = ScheduleItem(id = 2, dayOfWeek = 1, subjectId = physicsSubject.id, periodIndex = 2, shiftType = 2)

        val resA = PeriodResolver.resolveItem(ScheduleItemWithSubject(classA, mathSubject), masterBellSchedule)
        val resB = PeriodResolver.resolveItem(ScheduleItemWithSubject(classB, physicsSubject), masterBellSchedule)

        assertEquals(1, resA.periodIndex)
        assertEquals(810, resA.startTimeMinutes) // 13:30
        assertEquals(855, resA.endTimeMinutes)   // 14:15

        assertEquals(2, resB.periodIndex)
        assertEquals(860, resB.startTimeMinutes) // 14:20
        assertEquals(905, resB.endTimeMinutes)   // 15:05

        // Reorder / Swap: Move Class B above Class A (Class B becomes periodIndex = 1, Class A becomes periodIndex = 2)
        val reorderedB = classB.copy(periodIndex = 1)
        val reorderedA = classA.copy(periodIndex = 2)

        val resReorderedB = PeriodResolver.resolveItem(ScheduleItemWithSubject(reorderedB, physicsSubject), masterBellSchedule)
        val resReorderedA = PeriodResolver.resolveItem(ScheduleItemWithSubject(reorderedA, mathSubject), masterBellSchedule)

        // Class B now gets Period 1's timeframe (13:30 - 14:15)
        assertEquals(1, resReorderedB.periodIndex)
        assertEquals(810, resReorderedB.startTimeMinutes) // 13:30
        assertEquals(855, resReorderedB.endTimeMinutes)   // 14:15

        // Class A now gets Period 2's timeframe (14:20 - 15:05)
        assertEquals(2, resReorderedA.periodIndex)
        assertEquals(860, resReorderedA.startTimeMinutes) // 14:20
        assertEquals(905, resReorderedA.endTimeMinutes)   // 15:05

        // Day's start time (810 = 13:30) NEVER shifted!
        assertEquals(810, resReorderedB.startTimeMinutes)
    }

    @Test
    fun testScheduleItemDataModelAudit() {
        val item = ScheduleItem(
            id = 10,
            profileId = 1,
            dayOfWeek = 1,
            subjectId = 100,
            periodIndex = 1,
            shiftType = 1,
            classroom = "Room 101"
        )
        assertEquals(10L, item.id)
        assertEquals(1L, item.profileId)
        assertEquals(1, item.dayOfWeek)
        assertEquals(100L, item.subjectId)
        assertEquals(1, item.periodIndex)
        assertEquals(1, item.periodNumber)
        assertEquals(1, item.shiftType)
        assertEquals("Room 101", item.classroom)
    }
}
