package com.viknikux.belltime.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.viknikux.belltime.data.dao.*
import com.viknikux.belltime.data.entity.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

@Database(
    entities = [
        Subject::class,
        ScheduleItem::class,
        PeriodConfig::class,
        ShiftRotation::class,
        QuickShift::class,
        Reminder::class,
        AppSettings::class,
        CalendarDateOverride::class,
        FocusSession::class,
        DailyUsageStat::class,
        FocusSessionHistory::class
    ],
    version = 24,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class BellTimeDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun periodConfigDao(): PeriodConfigDao
    abstract fun shiftRotationDao(): ShiftRotationDao
    abstract fun quickShiftDao(): QuickShiftDao
    abstract fun reminderDao(): ReminderDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun calendarDateOverrideDao(): CalendarDateOverrideDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun dailyUsageStatDao(): DailyUsageStatDao
    abstract fun focusSessionHistoryDao(): FocusSessionHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: BellTimeDatabase? = null
        private var currentProfileId: Long = -1L

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`quick_shifts`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                    }
                }

                if (columns.isEmpty()) {
                    db.execSQL(
                        "CREATE TABLE quick_shifts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dateIso TEXT NOT NULL, overrideScheduleJson TEXT, quickShiftMinutes INTEGER NOT NULL)"
                    )
                    return
                }

                val idColumn = if ("id" in columns) "id" else "rowid"
                val dateColumn = if ("dateIso" in columns) "dateIso" else "'1970-01-01'"
                val overrideColumn = if ("overrideScheduleJson" in columns) "overrideScheduleJson" else "NULL"
                val offsetColumn = when {
                    "quickShiftMinutes" in columns -> "quickShiftMinutes"
                    "durationAdjustmentMinutes" in columns -> "durationAdjustmentMinutes"
                    else -> "0"
                }

                db.execSQL("DROP TABLE IF EXISTS quick_shifts_new")
                db.execSQL(
                    "CREATE TABLE quick_shifts_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dateIso TEXT NOT NULL, overrideScheduleJson TEXT, quickShiftMinutes INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO quick_shifts_new (id, dateIso, overrideScheduleJson, quickShiftMinutes) SELECT $idColumn, $dateColumn, $overrideColumn, $offsetColumn FROM quick_shifts"
                )
                db.execSQL("DROP TABLE quick_shifts")
                db.execSQL("ALTER TABLE quick_shifts_new RENAME TO quick_shifts")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if (columns.isEmpty()) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS app_settings (id INTEGER NOT NULL PRIMARY KEY, accentColor TEXT NOT NULL, displayMode TEXT NOT NULL, isDndAutoEnabled INTEGER NOT NULL, dndMode TEXT NOT NULL, dndRestoreMode TEXT NOT NULL, opacityWidget REAL NOT NULL, offHoursWidgetMode TEXT NOT NULL)")
                }
                val additions = listOf(
                    "navigationBarMode TEXT NOT NULL DEFAULT 'FLOATING'",
                    "activeSchoolDays TEXT NOT NULL DEFAULT '1,2,3,4,5'",
                    "focusMinutes INTEGER NOT NULL DEFAULT 25",
                    "shortBreakMinutes INTEGER NOT NULL DEFAULT 5",
                    "longBreakMinutes INTEGER NOT NULL DEFAULT 15",
                    "focusIntervalsBeforeLongBreak INTEGER NOT NULL DEFAULT 4",
                    "focusTargetRounds INTEGER NOT NULL DEFAULT 4",
                    "focusAutoStartBreaks INTEGER NOT NULL DEFAULT 0",
                    "focusAutoStartWork INTEGER NOT NULL DEFAULT 0",
                    "focusAlertMethod TEXT NOT NULL DEFAULT 'NOTIFICATION'",
                    "focusAlertTone TEXT NOT NULL DEFAULT 'DEFAULT'"
                )
                val names = listOf("navigationBarMode", "activeSchoolDays", "focusMinutes", "shortBreakMinutes", "longBreakMinutes", "focusIntervalsBeforeLongBreak", "focusTargetRounds", "focusAutoStartBreaks", "focusAutoStartWork", "focusAlertMethod", "focusAlertTone")
                additions.forEachIndexed { index, definition ->
                    if (names[index] !in columns) db.execSQL("ALTER TABLE app_settings ADD COLUMN $definition")
                }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS calendar_date_overrides (dateIso TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, note TEXT NOT NULL, updatedAtMillis INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS focus_session (id INTEGER NOT NULL PRIMARY KEY, status TEXT NOT NULL, subjectId INTEGER, subjectName TEXT NOT NULL, taskTitle TEXT NOT NULL, reminderId INTEGER, phase TEXT NOT NULL, phaseEndsAtMillis INTEGER NOT NULL, pausedRemainingMillis INTEGER NOT NULL, phaseDurationMillis INTEGER NOT NULL, focusRoundsCompleted INTEGER NOT NULL, targetRounds INTEGER NOT NULL, workMinutes INTEGER NOT NULL, shortBreakMinutes INTEGER NOT NULL, longBreakMinutes INTEGER NOT NULL, intervalsBeforeLongBreak INTEGER NOT NULL, autoStartBreaks INTEGER NOT NULL, autoStartWork INTEGER NOT NULL, alertMethod TEXT NOT NULL, alertTone TEXT NOT NULL)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`reminders`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("focusMinutesLogged" !in columns) {
                    db.execSQL("ALTER TABLE reminders ADD COLUMN focusMinutesLogged INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE focus_session ADD COLUMN sessionToken TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE focus_session ADD COLUMN startedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS daily_usage_stats (dateIso TEXT NOT NULL PRIMARY KEY, openCount INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS focus_session_history (sessionToken TEXT NOT NULL PRIMARY KEY, startedAtMillis INTEGER NOT NULL, endedAtMillis INTEGER NOT NULL, subjectName TEXT NOT NULL, taskTitle TEXT NOT NULL, reminderId INTEGER, focusMinutes INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val reminderColumns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`reminders`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) reminderColumns += cursor.getString(nameColumn)
                }
                val reminderAdditions = listOf(
                    "remindBeforeMinutes INTEGER NOT NULL DEFAULT 0",
                    "customTypeLabel TEXT",
                    "linkedDayOfWeek INTEGER",
                    "linkedPeriodIndex INTEGER",
                    "linkedShiftType INTEGER"
                )
                val reminderNames = listOf("remindBeforeMinutes", "customTypeLabel", "linkedDayOfWeek", "linkedPeriodIndex", "linkedShiftType")
                reminderAdditions.forEachIndexed { index, definition ->
                    if (reminderNames[index] !in reminderColumns) db.execSQL("ALTER TABLE reminders ADD COLUMN $definition")
                }

                val settingsColumns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) settingsColumns += cursor.getString(nameColumn)
                }
                if ("reminderNotificationsEnabled" !in settingsColumns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN reminderNotificationsEnabled INTEGER NOT NULL DEFAULT 1")
                }
                if ("defaultReminderLeadMinutes" !in settingsColumns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN defaultReminderLeadMinutes INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("widgetBackgroundColor" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN widgetBackgroundColor TEXT NOT NULL DEFAULT 'SYSTEM'")
                }
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("onboardingCompleted" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN onboardingCompleted INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE app_settings SET accentColor = 'SYSTEM' WHERE UPPER(accentColor) = '#6750A4'")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_settings ADD COLUMN disableAnimations INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val reminderColumns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`reminders`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) reminderColumns += cursor.getString(nameColumn)
                }
                if ("note" !in reminderColumns) {
                    db.execSQL("ALTER TABLE reminders ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("navigationBarAppearance" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN navigationBarAppearance TEXT NOT NULL DEFAULT 'GLASSMORPHISM'")
                }
                if ("navigationBarHaptics" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN navigationBarHaptics INTEGER NOT NULL DEFAULT 1")
                }
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("isGaussianBlurEnabled" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN isGaussianBlurEnabled INTEGER NOT NULL DEFAULT 1")
                }
                if ("blurRadius" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN blurRadius REAL NOT NULL DEFAULT 24.0")
                }
                if ("isGlassmorphismEnabled" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN isGlassmorphismEnabled INTEGER NOT NULL DEFAULT 1")
                }
                if ("pillOpacity" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN pillOpacity REAL NOT NULL DEFAULT 0.85")
                }
                if ("isPillBlurEnabled" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN isPillBlurEnabled INTEGER NOT NULL DEFAULT 1")
                }
                if ("pillStyle" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN pillStyle TEXT NOT NULL DEFAULT 'PILL'")
                }
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("hapticStrength" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN hapticStrength TEXT NOT NULL DEFAULT 'MEDIUM'")
                }
                if ("navBarBackgroundColor" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN navBarBackgroundColor TEXT NOT NULL DEFAULT 'SYSTEM'")
                }
                if ("navBarHighlighterColor" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN navBarHighlighterColor TEXT NOT NULL DEFAULT 'SYSTEM'")
                }
            }
        }

        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("navBarHighlighterOpacity" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN navBarHighlighterOpacity REAL NOT NULL DEFAULT 0.85")
                }
                if ("isNavBarHighlighterBlurEnabled" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN isNavBarHighlighterBlurEnabled INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("winterBreakStartIso" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN winterBreakStartIso TEXT NOT NULL DEFAULT ''")
                }
                if ("winterBreakEndIso" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN winterBreakEndIso TEXT NOT NULL DEFAULT ''")
                }
                if ("summerBreakStartIso" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN summerBreakStartIso TEXT NOT NULL DEFAULT ''")
                }
                if ("summerBreakEndIso" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN summerBreakEndIso TEXT NOT NULL DEFAULT ''")
                }
                if ("permanentHolidays" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN permanentHolidays TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        /** Adds multi-alert offsets while preserving every existing reminder row. */
        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`reminders`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("remindBeforeMinutesListJson" !in columns) {
                    db.execSQL("ALTER TABLE reminders ADD COLUMN remindBeforeMinutesListJson TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        /**
         * Stable v20 has no multi-alert column. Rebuild only the reminders table when
         * downgrading, copying all legacy fields and leaving every reminder intact.
         */
        private val MIGRATION_21_20 = object : Migration(21, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`reminders`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("remindBeforeMinutesListJson" !in columns) return

                db.execSQL("DROP TABLE IF EXISTS reminders_stable")
                db.execSQL(
                    "CREATE TABLE reminders_stable (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "subjectId INTEGER, title TEXT NOT NULL, type TEXT NOT NULL, " +
                        "dueDateMillis INTEGER NOT NULL, isCompleted INTEGER NOT NULL, " +
                        "focusMinutesLogged INTEGER NOT NULL DEFAULT 0, " +
                        "remindBeforeMinutes INTEGER NOT NULL DEFAULT 0, " +
                        "customTypeLabel TEXT, linkedDayOfWeek INTEGER, linkedPeriodIndex INTEGER, " +
                        "linkedShiftType INTEGER, note TEXT NOT NULL DEFAULT '', " +
                        "FOREIGN KEY(subjectId) REFERENCES subjects(id) ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "INSERT INTO reminders_stable (id, subjectId, title, type, dueDateMillis, isCompleted, " +
                        "focusMinutesLogged, remindBeforeMinutes, customTypeLabel, linkedDayOfWeek, " +
                        "linkedPeriodIndex, linkedShiftType, note) " +
                        "SELECT id, subjectId, title, type, dueDateMillis, isCompleted, focusMinutesLogged, " +
                        "remindBeforeMinutes, customTypeLabel, linkedDayOfWeek, linkedPeriodIndex, linkedShiftType, note " +
                        "FROM reminders"
                )
                db.execSQL("DROP TABLE reminders")
                db.execSQL("ALTER TABLE reminders_stable RENAME TO reminders")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_subjectId ON reminders(subjectId)")
            }
        }

        private val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`daily_usage_stats`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                // Rebuild without SQL DEFAULT because DailyUsageStat.warmOpenCount has no
                // @ColumnInfo(defaultValue = ...). Leaving DEFAULT 0 causes Room's TableInfo
                // check to crash on update from v20/v21 while keeping fresh v24 installs identical.
                db.execSQL("DROP TABLE IF EXISTS daily_usage_stats_new")
                db.execSQL(
                    "CREATE TABLE daily_usage_stats_new (" +
                        "dateIso TEXT NOT NULL PRIMARY KEY, " +
                        "openCount INTEGER NOT NULL, " +
                        "warmOpenCount INTEGER NOT NULL)"
                )
                if (columns.isNotEmpty()) {
                    val warmExpr = if ("warmOpenCount" in columns) "warmOpenCount" else "0"
                    db.execSQL(
                        "INSERT INTO daily_usage_stats_new (dateIso, openCount, warmOpenCount) " +
                            "SELECT dateIso, openCount, $warmExpr FROM daily_usage_stats"
                    )
                    db.execSQL("DROP TABLE daily_usage_stats")
                }
                db.execSQL("ALTER TABLE daily_usage_stats_new RENAME TO daily_usage_stats")
            }
        }

        private val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }
                if ("disableNavBarAutohide" !in columns) {
                    db.execSQL("ALTER TABLE app_settings ADD COLUMN disableNavBarAutohide INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`app_settings`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                }

                // Rebuild app_settings to match AppSettings.kt exactly for upgraders from v16–v23.
                // Earlier MIGRATION_15_16 created navigationBarAppearance with DEFAULT 'TRANSPARENT',
                // whereas Room expects DEFAULT 'GLASSMORPHISM'. Rebuilding preserves all user values
                // verbatim without triggering a destructive migration.
                fun colOr(name: String, fallback: String): String =
                    if (name in columns) "COALESCE(`$name`, $fallback)" else fallback

                db.execSQL("DROP TABLE IF EXISTS app_settings_new")
                db.execSQL(
                    "CREATE TABLE app_settings_new (" +
                        "id INTEGER NOT NULL PRIMARY KEY, " +
                        "accentColor TEXT NOT NULL, " +
                        "displayMode TEXT NOT NULL, " +
                        "isDndAutoEnabled INTEGER NOT NULL, " +
                        "dndMode TEXT NOT NULL, " +
                        "dndRestoreMode TEXT NOT NULL, " +
                        "opacityWidget REAL NOT NULL, " +
                        "offHoursWidgetMode TEXT NOT NULL, " +
                        "widgetBackgroundColor TEXT NOT NULL DEFAULT 'SYSTEM', " +
                        "navigationBarMode TEXT NOT NULL DEFAULT 'FLOATING', " +
                        "disableAnimations INTEGER NOT NULL DEFAULT 0, " +
                        "disableNavBarAutohide INTEGER NOT NULL DEFAULT 0, " +
                        "liquidGlassDistortionStrength REAL NOT NULL DEFAULT 1.0, " +
                        "glassReflectionStrength REAL NOT NULL DEFAULT 1.0, " +
                        "glassReflectionSensitivity REAL NOT NULL DEFAULT 1.0, " +
                        "liquidGlassBounciness REAL NOT NULL DEFAULT 0.5, " +
                        "navigationBarAppearance TEXT NOT NULL DEFAULT 'GLASSMORPHISM', " +
                        "navigationBarHaptics INTEGER NOT NULL DEFAULT 1, " +
                        "hapticStrength TEXT NOT NULL DEFAULT 'MEDIUM', " +
                        "isGaussianBlurEnabled INTEGER NOT NULL DEFAULT 1, " +
                        "blurRadius REAL NOT NULL DEFAULT 24.0, " +
                        "isGlassmorphismEnabled INTEGER NOT NULL DEFAULT 1, " +
                        "pillOpacity REAL NOT NULL DEFAULT 0.85, " +
                        "isPillBlurEnabled INTEGER NOT NULL DEFAULT 1, " +
                        "pillStyle TEXT NOT NULL DEFAULT 'PILL', " +
                        "navBarBackgroundColor TEXT NOT NULL DEFAULT 'SYSTEM', " +
                        "navBarHighlighterColor TEXT NOT NULL DEFAULT 'SYSTEM', " +
                        "navBarHighlighterOpacity REAL NOT NULL DEFAULT 0.85, " +
                        "isNavBarHighlighterBlurEnabled INTEGER NOT NULL DEFAULT 0, " +
                        "activeSchoolDays TEXT NOT NULL DEFAULT '1,2,3,4,5', " +
                        "focusMinutes INTEGER NOT NULL DEFAULT 25, " +
                        "shortBreakMinutes INTEGER NOT NULL DEFAULT 5, " +
                        "longBreakMinutes INTEGER NOT NULL DEFAULT 15, " +
                        "focusIntervalsBeforeLongBreak INTEGER NOT NULL DEFAULT 4, " +
                        "focusTargetRounds INTEGER NOT NULL DEFAULT 4, " +
                        "focusAutoStartBreaks INTEGER NOT NULL DEFAULT 0, " +
                        "focusAutoStartWork INTEGER NOT NULL DEFAULT 0, " +
                        "focusAlertMethod TEXT NOT NULL DEFAULT 'NOTIFICATION', " +
                        "focusAlertTone TEXT NOT NULL DEFAULT 'DEFAULT', " +
                        "reminderNotificationsEnabled INTEGER NOT NULL DEFAULT 1, " +
                        "defaultReminderLeadMinutes INTEGER NOT NULL DEFAULT 0, " +
                        "onboardingCompleted INTEGER NOT NULL DEFAULT 0, " +
                        "winterBreakStartIso TEXT NOT NULL DEFAULT '', " +
                        "winterBreakEndIso TEXT NOT NULL DEFAULT '', " +
                        "summerBreakStartIso TEXT NOT NULL DEFAULT '', " +
                        "summerBreakEndIso TEXT NOT NULL DEFAULT '', " +
                        "permanentHolidays TEXT NOT NULL DEFAULT '')"
                )

                if (columns.isNotEmpty()) {
                    db.execSQL(
                        "INSERT INTO app_settings_new (" +
                            "id, accentColor, displayMode, isDndAutoEnabled, dndMode, dndRestoreMode, " +
                            "opacityWidget, offHoursWidgetMode, widgetBackgroundColor, navigationBarMode, " +
                            "disableAnimations, disableNavBarAutohide, liquidGlassDistortionStrength, " +
                            "glassReflectionStrength, glassReflectionSensitivity, liquidGlassBounciness, " +
                            "navigationBarAppearance, navigationBarHaptics, hapticStrength, " +
                            "isGaussianBlurEnabled, blurRadius, isGlassmorphismEnabled, pillOpacity, " +
                            "isPillBlurEnabled, pillStyle, navBarBackgroundColor, navBarHighlighterColor, " +
                            "navBarHighlighterOpacity, isNavBarHighlighterBlurEnabled, activeSchoolDays, " +
                            "focusMinutes, shortBreakMinutes, longBreakMinutes, focusIntervalsBeforeLongBreak, " +
                            "focusTargetRounds, focusAutoStartBreaks, focusAutoStartWork, focusAlertMethod, " +
                            "focusAlertTone, reminderNotificationsEnabled, defaultReminderLeadMinutes, " +
                            "onboardingCompleted, winterBreakStartIso, winterBreakEndIso, " +
                            "summerBreakStartIso, summerBreakEndIso, permanentHolidays" +
                            ") SELECT " +
                            listOf(
                                colOr("id", "1"),
                                colOr("accentColor", "'SYSTEM'"),
                                colOr("displayMode", "'SYSTEM'"),
                                colOr("isDndAutoEnabled", "0"),
                                colOr("dndMode", "'DND'"),
                                colOr("dndRestoreMode", "'RESTORE_PREVIOUS'"),
                                colOr("opacityWidget", "1.0"),
                                colOr("offHoursWidgetMode", "'NOT_IN_SCHOOL'"),
                                colOr("widgetBackgroundColor", "'SYSTEM'"),
                                colOr("navigationBarMode", "'FLOATING'"),
                                colOr("disableAnimations", "0"),
                                colOr("disableNavBarAutohide", "0"),
                                colOr("liquidGlassDistortionStrength", "1.0"),
                                colOr("glassReflectionStrength", "1.0"),
                                colOr("glassReflectionSensitivity", "1.0"),
                                colOr("liquidGlassBounciness", "0.5"),
                                colOr("navigationBarAppearance", "'GLASSMORPHISM'"),
                                colOr("navigationBarHaptics", "1"),
                                colOr("hapticStrength", "'MEDIUM'"),
                                colOr("isGaussianBlurEnabled", "1"),
                                colOr("blurRadius", "24.0"),
                                colOr("isGlassmorphismEnabled", "1"),
                                colOr("pillOpacity", "0.85"),
                                colOr("isPillBlurEnabled", "1"),
                                colOr("pillStyle", "'PILL'"),
                                colOr("navBarBackgroundColor", "'SYSTEM'"),
                                colOr("navBarHighlighterColor", "'SYSTEM'"),
                                colOr("navBarHighlighterOpacity", "0.85"),
                                colOr("isNavBarHighlighterBlurEnabled", "0"),
                                colOr("activeSchoolDays", "'1,2,3,4,5'"),
                                colOr("focusMinutes", "25"),
                                colOr("shortBreakMinutes", "5"),
                                colOr("longBreakMinutes", "15"),
                                colOr("focusIntervalsBeforeLongBreak", "4"),
                                colOr("focusTargetRounds", "4"),
                                colOr("focusAutoStartBreaks", "0"),
                                colOr("focusAutoStartWork", "0"),
                                colOr("focusAlertMethod", "'NOTIFICATION'"),
                                colOr("focusAlertTone", "'DEFAULT'"),
                                colOr("reminderNotificationsEnabled", "1"),
                                colOr("defaultReminderLeadMinutes", "0"),
                                colOr("onboardingCompleted", "0"),
                                colOr("winterBreakStartIso", "''"),
                                colOr("winterBreakEndIso", "''"),
                                colOr("summerBreakStartIso", "''"),
                                colOr("summerBreakEndIso", "''"),
                                colOr("permanentHolidays", "''")
                            ).joinToString(", ") +
                            " FROM app_settings"
                    )
                    db.execSQL("DROP TABLE app_settings")
                }
                db.execSQL("ALTER TABLE app_settings_new RENAME TO app_settings")
            }
        }

        fun getDatabase(context: Context): BellTimeDatabase {
            val appContext = context.applicationContext ?: context
            return synchronized(this) {
                // This Room query must run off the main thread. Falling back to profile 1
                // after a main-thread query failure could silently open the wrong database.
                val activeId = runBlocking(Dispatchers.IO) {
                    val dao = BellTimeProfilesDatabase.getDatabase(appContext)
                        .scheduleProfileDao()
                    val profiles = dao.getAllProfilesSync()
                    val selected = profiles.firstOrNull { it.isSelected }
                    when {
                        selected != null -> selected.id
                        profiles.isNotEmpty() -> profiles.first().id.also(dao::setActiveProfileSync)
                        else -> dao.insertProfileSync(
                            ScheduleProfile(name = "Default Profile", isSelected = true)
                        )
                    }
                }

                val current = INSTANCE
                if (current != null && currentProfileId == activeId) {
                    return@synchronized current
                }
                try {
                    current?.close()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                val instance = openDatabaseForProfile(appContext, activeId)
                currentProfileId = activeId
                INSTANCE = instance
                instance
            }
        }

        /** Opens a profile database without changing the active profile singleton. */
        fun openDatabaseForProfile(context: Context, profileId: Long): BellTimeDatabase {
            val dbName = databaseNameForProfile(profileId)
            val appContext = context.applicationContext ?: context
            return Room.databaseBuilder(
                appContext,
                BellTimeDatabase::class.java,
                dbName
            )
                .addMigrations(
                    MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
                    MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
                    MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
                    MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20,
                    MIGRATION_20_21, MIGRATION_21_20, MIGRATION_21_22, MIGRATION_22_23,
                    MIGRATION_23_24
                )
                .build()
        }

        fun databaseNameForProfile(profileId: Long): String =
            if (profileId <= 1L) "belltime_database" else "belltime_profile_$profileId.db"

        fun resetInstance() {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                INSTANCE = null
                currentProfileId = -1L
            }
        }
    }
}
