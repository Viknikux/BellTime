package com.viknikux.belltime.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.DailyUsageStat
import com.viknikux.belltime.data.entity.FocusSessionHistory
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.ScheduleProfile
import com.viknikux.belltime.data.entity.ShiftRotation
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.database.BellTimeDatabase
import com.viknikux.belltime.data.database.BellTimeProfilesDatabase
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

enum class BackupImportTarget {
    CURRENT_PROFILE,
    NEW_PROFILE
}

data class BackupImportResult(
    val profileName: String,
    val createdNewProfile: Boolean
)

data class CachedIncomingBackup(
    val cacheId: String,
    val displayName: String
)

data class BackupExportOptions(
    val includeShift: Boolean = true,
    val includeSchedule: Boolean = true,
    val includePersonalData: Boolean = true,
    val includeSettings: Boolean = true,
    val includeHolidaysAndBreaks: Boolean = true
) {
    val hasAnySelection: Boolean
        get() = includeShift || includeSchedule || includePersonalData || includeSettings || includeHolidaysAndBreaks
}

object BtbBackupManager {
    const val MIME_TYPE = "application/vnd.viknikux.belltime-backup"
    private const val MAX_IMPORT_BYTES = 64L * 1024L * 1024L

    fun suggestedFileName(profileName: String): String {
        val safeProfileName = profileName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "BellTime Backup" }
        return "$safeProfileName.btb"
    }

    suspend fun exportBackup(
        context: Context,
        uri: Uri,
        options: BackupExportOptions = BackupExportOptions()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonStr = createBackupJsonString(options)
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(jsonStr.toByteArray(Charsets.UTF_8))
            } ?: error("Failed to open output stream for export")
        }
    }

    suspend fun hasUserData(): Boolean = withContext(Dispatchers.IO) {
        val db = BellTimeApplication.instance.database
        db.subjectDao().getAllSubjectsSync().isNotEmpty() ||
            db.scheduleDao().getAllScheduleItemsSync().isNotEmpty() ||
            db.periodConfigDao().getAllPeriodConfigsSync().isNotEmpty() ||
            db.reminderDao().getAllRemindersSync().isNotEmpty() ||
            db.quickShiftDao().getAllQuickShiftsSync().isNotEmpty() ||
            db.calendarDateOverrideDao().getAllSync().isNotEmpty() ||
            db.focusSessionHistoryDao().getAllSync().isNotEmpty() ||
            db.shiftRotationDao().getShiftRotationSync() != null ||
            db.appSettingsDao().getSettingsSync() != null
    }

    suspend fun importBackup(
        context: Context,
        uri: Uri,
        target: BackupImportTarget = BackupImportTarget.CURRENT_PROFILE
    ): Result<BackupImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonStr = context.contentResolver.openInputStream(uri)?.use { isStream ->
                isStream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Failed to open input stream for import")
            importBackupJson(context, jsonStr, target)
        }
    }

    suspend fun importScheduleOnly(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonStr = context.contentResolver.openInputStream(uri)?.use { isStream ->
                isStream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Failed to open input stream for import")

            val app = BellTimeApplication.instance
            val db = app.database
            val activeProfile = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()

            val normalized = jsonStr.removePrefix("\uFEFF").trimStart()
            if (normalized.contains("\"fileType\"") && normalized.contains("\"BellTimeBackup\"")) {
                val root = JSONObject(normalized)
                root.put("sections", JSONObject().apply {
                    put("shift", true)
                    put("schedule", true)
                    put("personalData", false)
                    put("settings", false)
                })
                restoreBackupFromJsonString(root.toString(), db, activeProfile?.id)
            } else {
                val parsed = AiScheduleParser.parseScheduleJson(normalized)
                val remindersToPreserve = db.reminderDao().getAllRemindersSync()
                val subjectNamesBeforeImport = db.subjectDao().getAllSubjectsSync().associate { it.id to it.name }

                db.withTransaction {
                    db.scheduleDao().clearAllScheduleItems()
                    db.periodConfigDao().clearAllPeriodConfigs()
                    db.subjectDao().clearAllSubjects()

                    val nameToNewIdMap = mutableMapOf<String, Long>()
                    parsed.subjects.forEach { subject ->
                        val savedId = db.subjectDao().insertSubject(subject.copy(id = 0L))
                        nameToNewIdMap[subject.name.trim().lowercase()] = savedId
                    }

                    if (parsed.periodConfigs.isNotEmpty()) {
                        val mappedConfigs = parsed.periodConfigs.map {
                            it.copy(id = 0L, profileId = activeProfile?.id ?: 1L)
                        }
                        db.periodConfigDao().insertPeriodConfigs(mappedConfigs)
                    }

                    val mappedScheduleItems = parsed.scheduleItems.map { item ->
                        val mappedSubId = nameToNewIdMap[item.subjectId.toString()]
                            ?: parsed.subjects.firstOrNull { it.id == item.subjectId }?.name?.trim()?.lowercase()?.let(nameToNewIdMap::get)
                            ?: item.subjectId
                        item.copy(id = 0L, profileId = activeProfile?.id ?: 1L, subjectId = mappedSubId)
                    }
                    if (mappedScheduleItems.isNotEmpty()) {
                        db.scheduleDao().insertScheduleItems(mappedScheduleItems)
                    }

                    if (remindersToPreserve.isNotEmpty()) {
                        val preserved = remindersToPreserve.map { reminder ->
                            val oldSubjectName = reminder.subjectId?.let(subjectNamesBeforeImport::get)
                            val newSubjectId = oldSubjectName?.trim()?.lowercase()?.let(nameToNewIdMap::get)
                            reminder.copy(subjectId = newSubjectId)
                        }
                        db.reminderDao().insertReminders(preserved)
                    }
                }
            }
            GlanceUpdateReceiver.enqueueUpdate(app)
        }
    }

    /** Copies and validates a VIEWed backup while Android's temporary read grant is still active. */
    suspend fun cacheIncomingBackup(context: Context, uri: Uri): Result<CachedIncomingBackup> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(context, uri)
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: error("The selected file has no name.")
                require(displayName.endsWith(".btb", ignoreCase = true) || displayName.endsWith(".json", ignoreCase = true)) {
                    "Choose a BellTime backup file ending in .btb or .json."
                }

                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_IMPORT_BYTES) { "This backup is larger than 64 MB." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: error("BellTime could not read this file. Try the in-app import picker.")

                val jsonString = bytes.toString(Charsets.UTF_8)
                validateBackupHeader(jsonString)

                File(context.cacheDir, "incoming-btb").mkdirs()
                val cacheId = UUID.randomUUID().toString()
                val destination = cachedBackupFile(context, cacheId)
                destination.parentFile?.mkdirs()
                destination.writeBytes(bytes)
                CachedIncomingBackup(cacheId, displayName)
            }
        }

    suspend fun importCachedBackup(
        context: Context,
        cacheId: String,
        target: BackupImportTarget
    ): Result<BackupImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cachedFile = cachedBackupFile(context, cacheId)
            require(cachedFile.isFile) { "The temporary backup is no longer available. Open the file again." }
            require(cachedFile.length() <= MAX_IMPORT_BYTES) { "This backup is larger than 64 MB." }
            val jsonString = cachedFile.readText(Charsets.UTF_8)
            validateBackupHeader(jsonString)
            importBackupJson(context, jsonString, target)
        }
    }

    fun deleteCachedIncomingBackup(context: Context, cacheId: String?) {
        if (cacheId.isNullOrBlank() || !cacheId.matches(Regex("[0-9a-fA-F-]{36}"))) return
        cachedBackupFile(context, cacheId).delete()
    }

    private fun cachedBackupFile(context: Context, cacheId: String): File {
        require(cacheId.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid temporary backup reference." }
        return File(File(context.cacheDir, "incoming-btb"), "$cacheId.btb")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) cursor.getString(nameIndex) else null
                } else null
            }
    } catch (_: Exception) {
        null
    }

    private fun validateBackupHeader(jsonString: String) {
        val normalized = jsonString.removePrefix("\uFEFF").trimStart()
        require(normalized.startsWith('{')) { "This file does not have a BellTime backup header." }
        val root = try {
            JSONObject(normalized)
        } catch (_: Exception) {
            error("The backup file is damaged or incomplete.")
        }
        require(root.optString("fileType") == "BellTimeBackup") {
            "This file is not a valid BellTime backup."
        }
    }

    private suspend fun importBackupJson(
        context: Context,
        jsonString: String,
        target: BackupImportTarget
    ): BackupImportResult {
        val root = JSONObject(jsonString)
        require(root.optString("fileType") == "BellTimeBackup") {
            "This file is not a valid BellTime backup."
        }
        return when (target) {
            BackupImportTarget.CURRENT_PROFILE -> {
                val app = BellTimeApplication.instance
                val activeProfile = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()
                restoreBackupFromJsonString(jsonString, app.database, activeProfile?.id)
                BackupImportResult(activeProfile?.name ?: "Default Profile", createdNewProfile = false)
            }
            BackupImportTarget.NEW_PROFILE -> importAsNewProfile(context, root, jsonString)
        }
    }

    suspend fun createBackupJsonString(options: BackupExportOptions = BackupExportOptions()): String = withContext(Dispatchers.IO) {
        val app = BellTimeApplication.instance
        val db = app.database

        val subjects = db.subjectDao().getAllSubjectsSync()
        val scheduleItems = db.scheduleDao().getAllScheduleItemsSync()
        val periodConfigs = db.periodConfigDao().getAllPeriodConfigsSync()
        val rotation = db.shiftRotationDao().getShiftRotationSync()
        val settings = db.appSettingsDao().getSettingsSync()
        val reminders = db.reminderDao().getAllRemindersSync()
        val quickShifts = db.quickShiftDao().getAllQuickShiftsSync()
        val calendarOverrides = db.calendarDateOverrideDao().getAllSync()
        val dailyUsageStats = db.dailyUsageStatDao().getAllSync()
        val focusHistory = db.focusSessionHistoryDao().getAllSync()
        val activeProfileName = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()?.name
            ?: "Default Profile"

        val root = JSONObject()
        root.put("version", 8)
        root.put("fileType", "BellTimeBackup")
        root.put("profileName", activeProfileName)
        root.put("exportTimestamp", System.currentTimeMillis())
        root.put("sections", JSONObject().apply {
            put("shift", options.includeShift)
            put("schedule", options.includeSchedule)
            put("personalData", options.includePersonalData)
            put("settings", options.includeSettings)
            put("holidaysAndBreaks", options.includeHolidaysAndBreaks)
        })

        val subjectsArr = JSONArray()
        subjects.forEach { sub ->
            val obj = JSONObject().apply {
                put("id", sub.id)
                put("name", sub.name)
                put("colorHex", sub.colorHex)
                put("classroom", sub.classroom)
                put("teacher", sub.teacher)
                put("note", sub.note)
            }
            subjectsArr.put(obj)
        }
        if (options.includeSchedule) root.put("subjects", subjectsArr)
        if (options.includePersonalData && !options.includeSchedule) {
            root.put("subjectReferences", JSONArray().apply {
                subjects.forEach { subject ->
                    put(JSONObject().apply {
                        put("id", subject.id)
                        put("name", subject.name)
                        put("colorHex", subject.colorHex)
                        put("classroom", subject.classroom)
                        put("teacher", subject.teacher)
                        put("note", subject.note)
                    })
                }
            })
        }

        val configsArr = JSONArray()
        periodConfigs.forEach { cfg ->
            val obj = JSONObject().apply {
                put("id", cfg.id)
                put("periodNumber", cfg.periodNumber)
                put("shiftType", cfg.shiftType)
                put("startTimeMinutes", cfg.startTimeMinutes)
                put("endTimeMinutes", cfg.endTimeMinutes)
                put("profileId", cfg.profileId)
            }
            configsArr.put(obj)
        }
        if (options.includeSchedule) {
            root.put("periodConfigs", configsArr)
        }

        val itemsArr = JSONArray()
        scheduleItems.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("dayOfWeek", item.dayOfWeek)
                put("subjectId", item.subjectId)
                put("periodNumber", item.periodNumber)
                put("periodIndex", item.periodIndex)
                put("shiftType", item.shiftType)
                put("classroom", item.classroom)
            }
            itemsArr.put(obj)
        }
        if (options.includeSchedule) root.put("scheduleItems", itemsArr)

        val remindersArr = JSONArray()
        reminders.forEach { reminder ->
            remindersArr.put(JSONObject().apply {
                put("id", reminder.id)
                if (reminder.subjectId == null) put("subjectId", JSONObject.NULL)
                else put("subjectId", reminder.subjectId)
                put("title", reminder.title)
                put("type", reminder.type.name)
                put("dueDateMillis", reminder.dueDateMillis)
                put("isCompleted", reminder.isCompleted)
                put("focusMinutesLogged", reminder.focusMinutesLogged)
                put("remindBeforeMinutes", reminder.remindBeforeMinutes)
                put("remindBeforeMinutesListJson", reminder.remindBeforeMinutesListJson)
                put("note", reminder.note)
                reminder.customTypeLabel?.let { put("customTypeLabel", it) }
                reminder.linkedDayOfWeek?.let { put("linkedDayOfWeek", it) }
                reminder.linkedPeriodIndex?.let { put("linkedPeriodIndex", it) }
                reminder.linkedShiftType?.let { put("linkedShiftType", it) }
            })
        }
        if (options.includePersonalData) root.put("reminders", remindersArr)

        val quickShiftsArr = JSONArray()
        quickShifts.forEach { quickShift ->
            quickShiftsArr.put(JSONObject().apply {
                put("id", quickShift.id)
                put("dateIso", quickShift.dateIso)
                quickShift.overrideScheduleJson?.let { put("overrideScheduleJson", it) }
                put("quickShiftMinutes", quickShift.quickShiftMinutes)
            })
        }
        if (options.includePersonalData) root.put("quickShifts", quickShiftsArr)

        val calendarOverridesArr = JSONArray()
        calendarOverrides.filterNot { it.kind.equals("HOLIDAY", ignoreCase = true) }.forEach { override ->
            calendarOverridesArr.put(JSONObject().apply {
                put("dateIso", override.dateIso)
                put("kind", override.kind)
                put("note", override.note)
                put("updatedAtMillis", override.updatedAtMillis)
            })
        }
        if (options.includePersonalData) root.put("calendarOverrides", calendarOverridesArr)

        if (options.includePersonalData) {
            root.put("dailyUsageStats", JSONArray().apply {
                dailyUsageStats.forEach { stat ->
                    put(JSONObject().apply {
                        put("dateIso", stat.dateIso)
                        put("openCount", stat.openCount)
                        put("warmOpenCount", stat.warmOpenCount)
                    })
                }
            })
            root.put("focusSessionHistory", JSONArray().apply {
                focusHistory.forEach { history ->
                    put(JSONObject().apply {
                        put("sessionToken", history.sessionToken)
                        put("startedAtMillis", history.startedAtMillis)
                        put("endedAtMillis", history.endedAtMillis)
                        put("subjectName", history.subjectName)
                        put("taskTitle", history.taskTitle)
                        if (history.reminderId == null) put("reminderId", JSONObject.NULL)
                        else put("reminderId", history.reminderId)
                        put("focusMinutes", history.focusMinutes)
                    })
                }
            })
            root.put("personalStats", JSONObject().apply {
                val coldOpens = dailyUsageStats.sumOf { it.openCount.coerceAtLeast(0) }
                val warmOpens = dailyUsageStats.sumOf { it.warmOpenCount.coerceAtLeast(0) }
                put("coldAppOpens", coldOpens)
                put("warmAppOpens", warmOpens)
                put("totalAppOpens", coldOpens + warmOpens)
                put("absentDays", calendarOverrides.count { it.kind.equals("ABSENT", ignoreCase = true) })
                put("completedReminders", reminders.count { it.isCompleted })
                put("totalReminders", reminders.size)
                put("focusSessions", focusHistory.size)
                put("focusMinutes", focusHistory.sumOf { it.focusMinutes })
            })
        }

        if (options.includeShift && rotation != null) {
            val rotObj = JSONObject().apply {
                put("id", rotation.id)
                put("rotationType", rotation.rotationType)
                val activeShift = ShiftRotationEngine.calculateActiveShift(DeveloperClock.nowMillis(), rotation)
                put("currentShift", activeShift)
                put("activeShift", activeShift)
                put("rotationStartShift", rotation.currentShift)
                put("shiftStartDateMillis", rotation.shiftStartDateMillis)
                if (rotation.shiftEndDateMillis != null) {
                    put("shiftEndDateMillis", rotation.shiftEndDateMillis)
                }
            }
            root.put("shiftRotation", rotObj)
        } else if (options.includeShift) {
            root.put("shiftRotation", JSONObject.NULL)
        }

        if (options.includeSettings) {
            val developerBackup = DeveloperClock.exportBackupState()
            val setObj = JSONObject().apply {
                put("hasAppSettings", settings != null)
                settings?.let { savedSettings ->
                    put("id", savedSettings.id)
                    put("accentColor", savedSettings.accentColor)
                    put("displayMode", savedSettings.displayMode)
                    put("isDndAutoEnabled", savedSettings.isDndAutoEnabled)
                    put("dndMode", savedSettings.dndMode)
                    put("dndRestoreMode", savedSettings.dndRestoreMode)
                    put("opacityWidget", savedSettings.opacityWidget.toDouble())
                    put("offHoursWidgetMode", savedSettings.offHoursWidgetMode)
                    put("widgetBackgroundColor", savedSettings.widgetBackgroundColor)
                    put("navigationBarMode", savedSettings.navigationBarMode)
                    put("navigationBarAppearance", savedSettings.navigationBarAppearance)
                    put("navigationBarHaptics", savedSettings.navigationBarHaptics)
                    put("hapticStrength", savedSettings.hapticStrength)
                    put("isGaussianBlurEnabled", savedSettings.isGaussianBlurEnabled)
                    put("blurRadius", savedSettings.blurRadius.toDouble())
                    put("isGlassmorphismEnabled", savedSettings.isGlassmorphismEnabled)
                    put("pillOpacity", savedSettings.pillOpacity.toDouble())
                    put("isPillBlurEnabled", savedSettings.isPillBlurEnabled)
                    put("pillStyle", savedSettings.pillStyle)
                    put("navBarBackgroundColor", savedSettings.navBarBackgroundColor)
                    put("navBarHighlighterColor", savedSettings.navBarHighlighterColor)
                    put("navBarHighlighterOpacity", savedSettings.navBarHighlighterOpacity.toDouble())
                    put("isNavBarHighlighterBlurEnabled", savedSettings.isNavBarHighlighterBlurEnabled)
                    put("disableAnimations", savedSettings.disableAnimations)
                    put("disableNavBarAutohide", savedSettings.disableNavBarAutohide)
                    put("liquidGlassDistortionStrength", savedSettings.liquidGlassDistortionStrength.toDouble())
                    put("glassReflectionStrength", savedSettings.glassReflectionStrength.toDouble())
                    put("glassReflectionSensitivity", savedSettings.glassReflectionSensitivity.toDouble())
                    put("liquidGlassBounciness", savedSettings.liquidGlassBounciness.toDouble())
                    put("activeSchoolDays", savedSettings.activeSchoolDays)
                    put("focusMinutes", savedSettings.focusMinutes)
                    put("shortBreakMinutes", savedSettings.shortBreakMinutes)
                    put("longBreakMinutes", savedSettings.longBreakMinutes)
                    put("focusIntervalsBeforeLongBreak", savedSettings.focusIntervalsBeforeLongBreak)
                    put("focusTargetRounds", savedSettings.focusTargetRounds)
                    put("focusAutoStartBreaks", savedSettings.focusAutoStartBreaks)
                    put("focusAutoStartWork", savedSettings.focusAutoStartWork)
                    put("focusAlertMethod", savedSettings.focusAlertMethod)
                    put("focusAlertTone", savedSettings.focusAlertTone)
                    put("reminderNotificationsEnabled", savedSettings.reminderNotificationsEnabled)
                    put("defaultReminderLeadMinutes", savedSettings.defaultReminderLeadMinutes)
                    put("onboardingCompleted", savedSettings.onboardingCompleted)
                }
                put("developerModeEnabled", developerBackup.developerModeEnabled)
                put("developerModeUnlocked", developerBackup.developerModeUnlocked)
                put("developerClockEnabled", developerBackup.clockSimulationEnabled)
                put("developerClockSimulatedAtMillis", developerBackup.simulatedAtMillis ?: JSONObject.NULL)
            }
            root.put("appSettings", setObj)
        }

        if (options.includeHolidaysAndBreaks) {
            val savedSettings = settings ?: AppSettings()
            val holidays = AcademicCalendarJsonParser.parseStoredPermanentHolidays(savedSettings.permanentHolidays)
            root.put("academicCalendar", JSONObject().apply {
                put("winterBreak", JSONObject().apply {
                    put("startDate", savedSettings.winterBreakStartIso)
                    put("endDate", savedSettings.winterBreakEndIso)
                })
                put("summerBreak", JSONObject().apply {
                    put("startDate", savedSettings.summerBreakStartIso)
                    put("endDate", savedSettings.summerBreakEndIso)
                })
                put("permanentHolidays", JSONArray().apply {
                    holidays.forEach { holiday ->
                        put(JSONObject().put("date", holiday.date).put("name", holiday.name))
                    }
                })
                put("dateOverrides", JSONArray().apply {
                    calendarOverrides.filter { it.kind.equals("HOLIDAY", ignoreCase = true) }.forEach { holiday ->
                        put(JSONObject().put("dateIso", holiday.dateIso).put("note", holiday.note)
                            .put("updatedAtMillis", holiday.updatedAtMillis))
                    }
                })
            })
        }

        root.toString(2)
    }

    suspend fun restoreBackupFromJsonString(jsonStr: String) {
        val app = BellTimeApplication.instance
        val activeProfileId = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()?.id
        restoreBackupFromJsonString(jsonStr, app.database, activeProfileId)
    }

    private suspend fun restoreBackupFromJsonString(
        jsonStr: String,
        db: BellTimeDatabase,
        targetProfileId: Long?
    ) = withContext(Dispatchers.IO) {
        val root = JSONObject(jsonStr)
        val sections = root.optJSONObject("sections")
        val includeShift = sections?.optBoolean("shift", false) ?: true
        val includeSchedule = sections?.optBoolean("schedule", false) ?: true
        val includePersonalData = sections?.optBoolean("personalData", false) ?: true
        val includeSettings = sections?.optBoolean("settings", false) ?: true
        val includeHolidaysAndBreaks = sections?.let {
            it.optBoolean("holidaysAndBreaks", it.optBoolean("settings", false))
        } ?: true

        val subjects = mutableListOf<Subject>()
        val subjectsArr = if (includeSchedule) root.optJSONArray("subjects") ?: JSONArray() else JSONArray()
        for (i in 0 until subjectsArr.length()) {
            val obj = subjectsArr.getJSONObject(i)
            subjects.add(
                Subject(
                    id = obj.optLong("id", 0L),
                    name = obj.getString("name"),
                    colorHex = obj.optString("colorHex", "#3F51B5"),
                    classroom = obj.optString("classroom", ""),
                    teacher = obj.optString("teacher", ""),
                    note = obj.optString("note", "")
                )
            )
        }

        val subjectReferences = mutableListOf<Subject>()
        val subjectReferencesArray = if (includePersonalData) root.optJSONArray("subjectReferences") ?: JSONArray() else JSONArray()
        for (i in 0 until subjectReferencesArray.length()) {
            val obj = subjectReferencesArray.optJSONObject(i) ?: continue
            subjectReferences += Subject(
                id = obj.optLong("id", 0L),
                name = obj.optString("name", "Subject"),
                colorHex = obj.optString("colorHex", "#3F51B5"),
                classroom = obj.optString("classroom", ""),
                teacher = obj.optString("teacher", ""),
                note = obj.optString("note", "")
            )
        }

        val periodConfigs = mutableListOf<PeriodConfig>()
        val configsArr = if (includeSchedule) root.optJSONArray("periodConfigs") ?: root.optJSONArray("masterBellSchedule") else null
        if (configsArr != null) {
            for (i in 0 until configsArr.length()) {
                val obj = configsArr.getJSONObject(i)
                periodConfigs.add(
                    PeriodConfig(
                        id = obj.optLong("id", 0L),
                        periodNumber = obj.getInt("periodNumber"),
                        shiftType = obj.optInt("shiftType", 0),
                        startTimeMinutes = obj.getInt("startTimeMinutes"),
                        endTimeMinutes = obj.getInt("endTimeMinutes"),
                        profileId = obj.optLong("profileId", 1L)
                    )
                )
            }
        }

        val scheduleItems = mutableListOf<ScheduleItem>()
        val itemsArr = if (includeSchedule) root.optJSONArray("scheduleItems") ?: JSONArray() else JSONArray()
        val extractedConfigsMap = mutableMapOf<Pair<Int, Int>, PeriodConfig>()

        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.getJSONObject(i)
            val periodNum = obj.optInt("periodNumber", obj.optInt("periodIndex", 1))
            val shiftType = obj.optInt("shiftType", 0)

            // If legacy backup has startTimeMinutes/endTimeMinutes and periodConfigs was missing
            if (configsArr == null && obj.has("startTimeMinutes") && obj.has("endTimeMinutes")) {
                val start = obj.getInt("startTimeMinutes")
                val end = obj.getInt("endTimeMinutes")
                val key = Pair(periodNum, shiftType)
                if (!extractedConfigsMap.containsKey(key)) {
                    extractedConfigsMap[key] = PeriodConfig(
                        periodNumber = periodNum,
                        shiftType = shiftType,
                        startTimeMinutes = start,
                        endTimeMinutes = end
                    )
                }
            }

            scheduleItems.add(
                ScheduleItem(
                    id = obj.optLong("id", 0L),
                    dayOfWeek = obj.getInt("dayOfWeek"),
                    subjectId = obj.getLong("subjectId"),
                    periodIndex = periodNum,
                    shiftType = shiftType,
                    classroom = obj.optString("classroom", "")
                )
            )
        }

        val finalPeriodConfigs = if (periodConfigs.isNotEmpty()) {
            periodConfigs
        } else {
            extractedConfigsMap.values.toList()
        }

        val remindersArray = if (includePersonalData) root.optJSONArray("reminders") else null
        val reminders = buildList {
            if (remindersArray != null) {
                for (index in 0 until remindersArray.length()) {
                    val obj = remindersArray.optJSONObject(index) ?: continue
                    val reminderType = runCatching {
                        ReminderType.valueOf(obj.optString("type", ReminderType.OTHER.name))
                    }.getOrDefault(ReminderType.OTHER)
                    add(
                        Reminder(
                            id = obj.optLong("id", 0L),
                            subjectId = if (obj.isNull("subjectId")) null else obj.optLong("subjectId").takeIf { it > 0L },
                            title = obj.optString("title", "Reminder"),
                            type = reminderType,
                            dueDateMillis = obj.optLong("dueDateMillis", 0L),
                            isCompleted = obj.optBoolean("isCompleted", false),
                            focusMinutesLogged = obj.optInt("focusMinutesLogged", 0),
                            remindBeforeMinutes = obj.optInt("remindBeforeMinutes", 0).coerceIn(0, 10_080),
                            remindBeforeMinutesListJson = obj.optString("remindBeforeMinutesListJson", ""),
                            note = obj.optString("note", ""),
                            customTypeLabel = obj.optString("customTypeLabel").takeIf { !obj.isNull("customTypeLabel") && it.isNotBlank() },
                            linkedDayOfWeek = obj.optInt("linkedDayOfWeek", -1).takeIf { it in 1..7 },
                            linkedPeriodIndex = obj.optInt("linkedPeriodIndex", -1).takeIf { it > 0 },
                            linkedShiftType = obj.optInt("linkedShiftType", -1).takeIf { it in 0..2 }
                        )
                    )
                }
            }
        }

        val quickShiftsArray = if (includePersonalData) root.optJSONArray("quickShifts") else null
        val quickShifts = buildList {
            if (quickShiftsArray != null) {
                for (index in 0 until quickShiftsArray.length()) {
                    val obj = quickShiftsArray.optJSONObject(index) ?: continue
                    add(
                        QuickShift(
                            id = obj.optLong("id", 0L),
                            dateIso = obj.optString("dateIso", ""),
                            overrideScheduleJson = obj.optString("overrideScheduleJson")
                                .takeIf { obj.has("overrideScheduleJson") && !obj.isNull("overrideScheduleJson") },
                            quickShiftMinutes = QuickShift.normalizeOffsetMinutes(obj.optInt("quickShiftMinutes", 0))
                        )
                    )
                }
            }
        }

        val calendarOverridesArray = if (includePersonalData) root.optJSONArray("calendarOverrides") else null
        val calendarOverrides = buildList {
            if (calendarOverridesArray != null) {
                for (index in 0 until calendarOverridesArray.length()) {
                    val obj = calendarOverridesArray.optJSONObject(index) ?: continue
                    val kind = obj.optString("kind", "").uppercase()
                    if (kind == "HOLIDAY" || kind == "ABSENT") {
                        add(CalendarDateOverride(
                            dateIso = obj.optString("dateIso", ""),
                            kind = kind,
                            note = obj.optString("note", ""),
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                        ))
                    }
                }
            }
        }

        val dailyUsageStats = buildList {
            val array = if (includePersonalData) root.optJSONArray("dailyUsageStats") else null
            if (array != null) for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val dateIso = obj.optString("dateIso", "")
                if (dateIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                    add(
                        DailyUsageStat(
                            dateIso = dateIso,
                            openCount = obj.optInt("openCount", 0).coerceAtLeast(0),
                            warmOpenCount = obj.optInt("warmOpenCount", 0).coerceAtLeast(0)
                        )
                    )
                }
            }
        }

        val focusHistory = buildList {
            val array = if (includePersonalData) root.optJSONArray("focusSessionHistory") else null
            if (array != null) for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val token = obj.optString("sessionToken", "")
                if (token.isNotBlank()) add(FocusSessionHistory(
                    sessionToken = token,
                    startedAtMillis = obj.optLong("startedAtMillis", 0L),
                    endedAtMillis = obj.optLong("endedAtMillis", 0L),
                    subjectName = obj.optString("subjectName", ""),
                    taskTitle = obj.optString("taskTitle", ""),
                    reminderId = if (obj.isNull("reminderId")) null else obj.optLong("reminderId").takeIf { it > 0L },
                    focusMinutes = obj.optInt("focusMinutes", 0).coerceAtLeast(0)
                ))
            }
        }

        var rotation: ShiftRotation? = null
        if (includeShift && root.has("shiftRotation") && !root.isNull("shiftRotation")) {
            val rotObj = root.getJSONObject("shiftRotation")
            val restoredRotation = ShiftRotation(
                id = rotObj.optLong("id", 1L),
                rotationType = rotObj.optString("rotationType", "2-WEEK"),
                currentShift = rotObj.optInt("rotationStartShift", rotObj.optInt("currentShift", rotObj.optInt("activeShift", 1))).coerceIn(1, 2),
                shiftStartDateMillis = rotObj.optLong("shiftStartDateMillis", System.currentTimeMillis()),
                shiftEndDateMillis = if (rotObj.has("shiftEndDateMillis")) rotObj.optLong("shiftEndDateMillis") else null
            )
            rotation = if (root.optInt("version", 0) >= 8 && rotObj.has("activeShift")) {
                BackupShiftRestore.alignActiveShift(restoredRotation, rotObj.optInt("activeShift", 1), DeveloperClock.nowMillis())
            } else restoredRotation
        }

        var settings: AppSettings? = null
        var developerBackup: DeveloperClock.BackupState? = null
        if (includeSettings) {
            val setObj = root.optJSONObject("appSettings")
            if (setObj != null) {
                developerBackup = DeveloperClock.BackupState(
                    developerModeUnlocked = setObj.optBoolean(
                        "developerModeUnlocked",
                        setObj.optBoolean("developerModeEnabled", false)
                    ),
                    developerModeEnabled = setObj.optBoolean("developerModeEnabled", false),
                    clockSimulationEnabled = setObj.optBoolean("developerClockEnabled", false),
                    simulatedAtMillis = if (setObj.has("developerClockSimulatedAtMillis") && !setObj.isNull("developerClockSimulatedAtMillis")) {
                        setObj.optLong("developerClockSimulatedAtMillis")
                    } else null
                )
            } else {
                developerBackup = DeveloperClock.BackupState(false, false, false, null)
            }

            if (setObj != null && setObj.optBoolean("hasAppSettings", true)) settings = AppSettings(
                id = setObj.optLong("id", 1L),
                accentColor = setObj.optString("accentColor", "SYSTEM"),
                displayMode = setObj.optString("displayMode", "SYSTEM"),
                isDndAutoEnabled = setObj.optBoolean("isDndAutoEnabled", false),
                dndMode = setObj.optString("dndMode", "DND"),
                dndRestoreMode = setObj.optString("dndRestoreMode", "RESTORE_PREVIOUS"),
                opacityWidget = setObj.optDouble("opacityWidget", 1.0).toFloat(),
                offHoursWidgetMode = setObj.optString("offHoursWidgetMode", "NOT_IN_SCHOOL"),
                widgetBackgroundColor = setObj.optString("widgetBackgroundColor", "SYSTEM"),
                navigationBarMode = setObj.optString("navigationBarMode", "FLOATING"),
                navigationBarAppearance = setObj.optString("navigationBarAppearance", "GLASSMORPHISM"),
                navigationBarHaptics = setObj.optBoolean("navigationBarHaptics", true),
                hapticStrength = setObj.optString("hapticStrength", "MEDIUM"),
                isGaussianBlurEnabled = setObj.optBoolean("isGaussianBlurEnabled", true),
                blurRadius = setObj.optDouble("blurRadius", 24.0).toFloat(),
                isGlassmorphismEnabled = setObj.optBoolean("isGlassmorphismEnabled", true),
                pillOpacity = setObj.optDouble("pillOpacity", 0.85).toFloat(),
                isPillBlurEnabled = setObj.optBoolean("isPillBlurEnabled", true),
                pillStyle = setObj.optString("pillStyle", "PILL"),
                navBarBackgroundColor = setObj.optString("navBarBackgroundColor", "SYSTEM"),
                navBarHighlighterColor = setObj.optString("navBarHighlighterColor", "SYSTEM"),
                navBarHighlighterOpacity = setObj.optDouble("navBarHighlighterOpacity", 0.85).toFloat().coerceIn(0.1f, 1f),
                isNavBarHighlighterBlurEnabled = setObj.optBoolean("isNavBarHighlighterBlurEnabled", false),
                disableAnimations = setObj.optBoolean("disableAnimations", false),
                disableNavBarAutohide = setObj.optBoolean("disableNavBarAutohide", false),
                liquidGlassDistortionStrength = setObj.optDouble("liquidGlassDistortionStrength", 1.0).toFloat().coerceIn(0f, 2f),
                glassReflectionStrength = setObj.optDouble("glassReflectionStrength", 1.0).toFloat().coerceIn(0f, 2f),
                glassReflectionSensitivity = setObj.optDouble("glassReflectionSensitivity", 1.0).toFloat().coerceIn(0.2f, 2.5f),
                liquidGlassBounciness = setObj.optDouble("liquidGlassBounciness", 0.5).toFloat().coerceIn(0f, 1f),
                activeSchoolDays = setObj.optString("activeSchoolDays", "1,2,3,4,5"),
                focusMinutes = setObj.optInt("focusMinutes", 25),
                shortBreakMinutes = setObj.optInt("shortBreakMinutes", 5),
                longBreakMinutes = setObj.optInt("longBreakMinutes", 15),
                focusIntervalsBeforeLongBreak = setObj.optInt("focusIntervalsBeforeLongBreak", 4),
                focusTargetRounds = setObj.optInt("focusTargetRounds", 4),
                focusAutoStartBreaks = setObj.optBoolean("focusAutoStartBreaks", false),
                focusAutoStartWork = setObj.optBoolean("focusAutoStartWork", false),
                focusAlertMethod = setObj.optString("focusAlertMethod", "NOTIFICATION"),
                focusAlertTone = setObj.optString("focusAlertTone", "DEFAULT"),
                reminderNotificationsEnabled = setObj.optBoolean("reminderNotificationsEnabled", true),
                defaultReminderLeadMinutes = setObj.optInt("defaultReminderLeadMinutes", 0).coerceIn(0, 10_080),
                onboardingCompleted = setObj.optBoolean("onboardingCompleted", false),
                winterBreakStartIso = setObj.optString("winterBreakStartIso", setObj.optString("winterBreakStart", "")),
                winterBreakEndIso = setObj.optString("winterBreakEndIso", setObj.optString("winterBreakEnd", "")),
                summerBreakStartIso = setObj.optString("summerBreakStartIso", setObj.optString("summerBreakStart", "")),
                summerBreakEndIso = setObj.optString("summerBreakEndIso", setObj.optString("summerBreakEnd", "")),
                permanentHolidays = setObj.optString("permanentHolidays", "")
            )
        }

        val academicImport = BackupAcademicCalendarImporter.parse(root.toString(), includeHolidaysAndBreaks)
        academicImport.warnings.forEach { warning ->
            android.util.Log.w("BtbBackupManager", warning)
        }
        val importedAcademicCalendar = academicImport.calendarDates
        val holidayOverrides = academicImport.holidayOverrides
        val hasHolidayOverrides = academicImport.hasHolidayOverridesSection

        val remindersToPreserve = if (includeSchedule && !includePersonalData) {
            db.reminderDao().getAllRemindersSync()
        } else emptyList()
        val subjectNamesBeforeImport = if (remindersToPreserve.isNotEmpty()) {
            db.subjectDao().getAllSubjectsSync().associate { it.id to it.name }
        } else emptyMap()

        db.withTransaction {
            if (includeSchedule) {
                db.scheduleDao().clearAllScheduleItems()
                db.periodConfigDao().clearAllPeriodConfigs()
                db.subjectDao().clearAllSubjects()
            }
            if (includePersonalData) {
                if (root.has("reminders")) db.reminderDao().clearAllReminders()
                if (root.has("quickShifts")) db.quickShiftDao().clearAllQuickShifts()
                if (root.has("calendarOverrides")) {
                    if (root.optInt("version", 0) >= 8) db.calendarDateOverrideDao().clearAbsences()
                    else db.calendarDateOverrideDao().clearAll()
                }
                if (root.has("dailyUsageStats")) db.dailyUsageStatDao().clearAll()
                if (root.has("focusSessionHistory")) db.focusSessionHistoryDao().clearAll()
            }

            val oldToNewIdMap = mutableMapOf<Long, Long>()
            if (includeSchedule) {
                // Deduplicate subjects by normalized name so re-imports never create duplicate rows
                // (e.g., identical subject names with slightly different teacher spelling/casing).
                val canonicalByName = LinkedHashMap<String, Pair<Subject, MutableList<Long>>>()
                subjects.forEach { subject ->
                    val normKey = subject.name.trim().lowercase()
                    val existing = canonicalByName[normKey]
                    if (existing == null) {
                        val ids = mutableListOf<Long>()
                        if (subject.id > 0L) ids.add(subject.id)
                        canonicalByName[normKey] = subject.copy(id = 0L) to ids
                    } else {
                        val (canon, ids) = existing
                        val merged = canon.copy(
                            classroom = canon.classroom.ifBlank { subject.classroom },
                            teacher = canon.teacher.ifBlank { subject.teacher },
                            note = canon.note.ifBlank { subject.note }
                        )
                        if (subject.id > 0L) ids.add(subject.id)
                        canonicalByName[normKey] = merged to ids
                    }
                }
                canonicalByName.values.forEach { (mergedSubject, oldIds) ->
                    val savedId = db.subjectDao().insertSubject(mergedSubject)
                    oldIds.forEach { oldId -> oldToNewIdMap[oldId] = savedId }
                }
            } else if (includePersonalData) {
                val existingSubjects = db.subjectDao().getAllSubjectsSync()
                subjectReferences.forEach { source ->
                    val existing = existingSubjects.firstOrNull {
                        it.id == source.id && it.name.equals(source.name, ignoreCase = true)
                    } ?: existingSubjects.firstOrNull { it.name.equals(source.name, ignoreCase = true) }
                    val targetId = existing?.id ?: db.subjectDao().insertSubject(
                        source.copy(id = 0L)
                    )
                    if (source.id > 0L) oldToNewIdMap[source.id] = targetId
                }
            }

            if (includeSchedule) {
                if (finalPeriodConfigs.isNotEmpty()) {
                    val mappedConfigs = finalPeriodConfigs.map {
                        it.copy(id = 0, profileId = targetProfileId ?: it.profileId)
                    }
                    db.periodConfigDao().insertPeriodConfigs(mappedConfigs)
                }

                val mappedScheduleItems = scheduleItems.map { item ->
                    val mappedSubId = oldToNewIdMap[item.subjectId] ?: item.subjectId
                    item.copy(id = 0, profileId = targetProfileId ?: item.profileId, subjectId = mappedSubId)
                }
                if (mappedScheduleItems.isNotEmpty()) db.scheduleDao().insertScheduleItems(mappedScheduleItems)
            }

            if (includePersonalData) {
                if (root.has("reminders")) {
                    val mappedReminders = reminders.map { reminder ->
                        reminder.copy(
                            id = reminder.id,
                            subjectId = reminder.subjectId?.let { sourceId ->
                                oldToNewIdMap[sourceId] ?: if (!includeSchedule) sourceId else null
                            }
                        )
                    }
                    if (mappedReminders.isNotEmpty()) db.reminderDao().insertReminders(mappedReminders)
                }
                if (root.has("quickShifts")) {
                    val validQuickShifts = quickShifts.filter { it.dateIso.isNotBlank() }.map { it.copy(id = 0) }
                    if (validQuickShifts.isNotEmpty()) db.quickShiftDao().insertQuickShifts(validQuickShifts)
                }
                if (root.has("calendarOverrides")) {
                    calendarOverrides.filter { it.dateIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
                        .forEach { db.calendarDateOverrideDao().save(it) }
                }
                if (root.has("dailyUsageStats")) db.dailyUsageStatDao().insertAll(dailyUsageStats)
                if (root.has("focusSessionHistory")) {
                    db.focusSessionHistoryDao().insertAll(focusHistory)
                }
            } else if (remindersToPreserve.isNotEmpty()) {
                val subjectsByName = db.subjectDao().getAllSubjectsSync()
                    .associateBy { it.name.trim().lowercase() }
                val preserved = remindersToPreserve.map { reminder ->
                    val oldSubjectName = reminder.subjectId?.let(subjectNamesBeforeImport::get)
                    val newSubjectId = oldSubjectName?.trim()?.lowercase()
                        ?.let { subjectsByName[it]?.id }
                    reminder.copy(subjectId = newSubjectId)
                }
                db.reminderDao().insertReminders(preserved)
            }

            if (hasHolidayOverrides && (root.optInt("version", 0) >= 8 || !(includePersonalData && root.has("calendarOverrides")))) {
                db.calendarDateOverrideDao().clearHolidays()
                if (holidayOverrides.isNotEmpty()) db.calendarDateOverrideDao().saveAll(holidayOverrides)
            }

            if (includeShift && root.has("shiftRotation")) {
                if (rotation != null) db.shiftRotationDao().insertOrUpdateShiftRotation(rotation)
                else db.shiftRotationDao().clearShiftRotation()
            }
            val shouldImportSettings = includeSettings && root.has("appSettings")
            val shouldClearSettings = shouldImportSettings && settings == null
            if (shouldImportSettings || importedAcademicCalendar != null) {
                if (shouldClearSettings && importedAcademicCalendar == null && includeHolidaysAndBreaks) {
                    db.appSettingsDao().clearSettings()
                } else {
                    val currentSettings = db.appSettingsDao().getSettingsSync() ?: AppSettings()
                    val baseSettings = when {
                        settings != null -> settings.copy(
                            winterBreakStartIso = currentSettings.winterBreakStartIso,
                            winterBreakEndIso = currentSettings.winterBreakEndIso,
                            summerBreakStartIso = currentSettings.summerBreakStartIso,
                            summerBreakEndIso = currentSettings.summerBreakEndIso,
                            permanentHolidays = currentSettings.permanentHolidays
                        )
                        shouldClearSettings -> AppSettings().copy(
                            winterBreakStartIso = currentSettings.winterBreakStartIso,
                            winterBreakEndIso = currentSettings.winterBreakEndIso,
                            summerBreakStartIso = currentSettings.summerBreakStartIso,
                            summerBreakEndIso = currentSettings.summerBreakEndIso,
                            permanentHolidays = currentSettings.permanentHolidays
                        )
                        else -> currentSettings
                    }
                    val settingsWithCalendar = importedAcademicCalendar?.let { calendar ->
                        baseSettings.copy(
                            winterBreakStartIso = calendar.winterStartDate,
                            winterBreakEndIso = calendar.winterEndDate,
                            summerBreakStartIso = calendar.summerStartDate,
                            summerBreakEndIso = calendar.summerEndDate,
                            permanentHolidays = AcademicCalendarJsonParser.encodePermanentHolidays(calendar.permanentHolidays)
                        )
                    } ?: baseSettings
                    db.appSettingsDao().insertOrUpdateSettings(settingsWithCalendar)
                }
            }
        }

        developerBackup?.let { backup ->
            DeveloperClock.restoreBackupState(backup)
        }
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    private suspend fun importAsNewProfile(
        context: Context,
        root: JSONObject,
        jsonStr: String
    ): BackupImportResult {
        val profileDao = BellTimeProfilesDatabase.getDatabase(context).scheduleProfileDao()
        val existingProfiles = profileDao.getAllProfilesSync()
        val baseName = root.optString("profileName").trim().ifBlank { "Imported Profile" }
        var profileName = baseName
        var suffix = 2
        while (existingProfiles.any { it.name.equals(profileName, ignoreCase = true) }) {
            profileName = "$baseName ($suffix)"
            suffix++
        }

        val profileId = profileDao.insertProfile(ScheduleProfile(name = profileName))
        var profileDatabase: BellTimeDatabase? = null
        try {
            profileDatabase = BellTimeDatabase.openDatabaseForProfile(context, profileId)
            restoreBackupFromJsonString(jsonStr, profileDatabase, profileId)
            profileDatabase.close()
            profileDatabase = null
            profileDao.setActiveProfile(profileId)
            return BackupImportResult(profileName, createdNewProfile = true)
        } catch (error: Throwable) {
            profileDatabase?.close()
            profileDao.deleteProfileById(profileId)
            context.deleteDatabase(BellTimeDatabase.databaseNameForProfile(profileId))
            throw error
        }
    }
}
