package com.viknikux.belltime.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.viknikux.belltime.data.dao.ScheduleProfileDao
import com.viknikux.belltime.data.entity.ScheduleProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

@Database(
    entities = [ScheduleProfile::class],
    version = 2,
    exportSchema = false
)
abstract class BellTimeProfilesDatabase : RoomDatabase() {
    abstract fun scheduleProfileDao(): ScheduleProfileDao

    companion object {
        @Volatile
        private var INSTANCE: BellTimeProfilesDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(`schedule_profiles`)").use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                    }
                }

                if (columns.isEmpty()) {
                    db.execSQL(
                        "CREATE TABLE schedule_profiles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isSelected INTEGER NOT NULL)"
                    )
                } else if ("isSelected" !in columns) {
                    val idColumn = if ("id" in columns) "id" else "rowid"
                    val nameColumn = if ("name" in columns) "name" else "'Default Profile'"
                    db.execSQL("DROP TABLE IF EXISTS schedule_profiles_new")
                    db.execSQL(
                        "CREATE TABLE schedule_profiles_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isSelected INTEGER NOT NULL)"
                    )
                    db.execSQL(
                        "INSERT INTO schedule_profiles_new (id, name, isSelected) SELECT $idColumn, $nameColumn, 0 FROM schedule_profiles"
                    )
                    db.execSQL("DROP TABLE schedule_profiles")
                    db.execSQL("ALTER TABLE schedule_profiles_new RENAME TO schedule_profiles")
                }
            }
        }

        /** Profile schema version 3 was a version-only bump; downgrade safely without data loss. */
        private val MIGRATION_3_2 = object : Migration(3, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        fun getDatabase(context: Context): BellTimeProfilesDatabase {
            INSTANCE?.let { return it }
            return synchronized(this) {
                INSTANCE?.let { return@synchronized it }

                val appContext = context.applicationContext ?: context
                val instance = Room.databaseBuilder(
                    appContext,
                    BellTimeProfilesDatabase::class.java,
                    "belltime_profiles_master.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_3_2)
                    .build()

                try {
                    // Initialize before publishing the singleton so startup services cannot
                    // observe an empty profile list halfway through legacy-profile migration.
                    runBlocking(Dispatchers.IO) {
                        val legacyProfiles = readLegacyProfiles(appContext)
                        instance.runInTransaction {
                            val dao = instance.scheduleProfileDao()
                            var currentProfiles = dao.getAllProfilesSyncBlocking()
                            if (currentProfiles.isEmpty() && legacyProfiles.isNotEmpty()) {
                                legacyProfiles.forEach { profile ->
                                    dao.insertProfileSync(profile.copy(isSelected = false))
                                }
                                currentProfiles = dao.getAllProfilesSyncBlocking()
                            }

                            val profiles = currentProfiles
                            if (profiles.isEmpty()) {
                                dao.insertProfileSync(
                                    ScheduleProfile(name = "Default Profile", isSelected = true)
                                )
                            } else {
                                val selectedId = profiles.firstOrNull { it.isSelected }?.id
                                    ?: profiles.first().id
                                dao.setActiveProfileSync(selectedId)
                            }
                        }
                    }
                } catch (error: Throwable) {
                    instance.close()
                    throw error
                }

                INSTANCE = instance
                instance
            }
        }

        private fun readLegacyProfiles(context: Context): List<ScheduleProfile> {
            val appContext = context.applicationContext ?: context
            val oldDatabaseFile = appContext.getDatabasePath("belltime_database")
            if (!oldDatabaseFile.exists()) return emptyList()

            val legacyDatabase = try {
                SQLiteDatabase.openDatabase(
                    oldDatabaseFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                )
            } catch (_: Exception) {
                return emptyList()
            }

            return try {
                val hasLegacyTable = legacyDatabase.rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'schedule_profiles'",
                    null
                ).use { it.moveToFirst() }
                if (!hasLegacyTable) return emptyList()

                val columns = mutableSetOf<String>()
                legacyDatabase.rawQuery("PRAGMA table_info(`schedule_profiles`)", null).use { cursor ->
                    val nameColumn = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameColumn >= 0) columns += cursor.getString(nameColumn)
                    }
                }

                val idColumn = if ("id" in columns) "id" else "rowid"
                val nameColumn = if ("name" in columns) "name" else "'Default Profile'"
                val selectedColumn = if ("isSelected" in columns) "isSelected" else "0"
                legacyDatabase.rawQuery(
                    "SELECT $idColumn, $nameColumn, $selectedColumn FROM schedule_profiles",
                    null
                ).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            add(
                                ScheduleProfile(
                                    id = cursor.getLong(0),
                                    name = cursor.getString(1),
                                    isSelected = cursor.getInt(2) != 0
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            } finally {
                legacyDatabase.close()
            }
        }

        /** Finds old per-profile databases whose profile rows were lost from the master DB. */
        private fun findProfileDatabaseIds(context: Context): List<Long> =
            context.databaseList().mapNotNull { fileName ->
                PROFILE_DATABASE_NAME.matchEntire(fileName)?.groupValues?.getOrNull(1)?.toLongOrNull()
            }.filter { it > 1L }.distinct()

        private fun hasProfileData(context: Context, profileId: Long): Boolean {
            val file = context.getDatabasePath(BellTimeDatabase.databaseNameForProfile(profileId))
            if (!file.exists() || file.length() == 0L) return false
            return runCatching {
                SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    val hasContentRows = PROFILE_DATA_TABLES.any { table ->
                        val exists = db.rawQuery(
                            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
                            arrayOf(table)
                        ).use { it.moveToFirst() }
                        exists && db.rawQuery("SELECT 1 FROM `$table` LIMIT 1", null).use { it.moveToFirst() }
                    }
                    val hasSettingsTable = db.rawQuery(
                        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'app_settings' LIMIT 1",
                        null
                    ).use { it.moveToFirst() }
                    val hasCustomSettings = hasSettingsTable && db.rawQuery(
                        "SELECT 1 FROM app_settings WHERE accentColor != 'SYSTEM' OR displayMode != 'SYSTEM' OR " +
                            "isDndAutoEnabled != 0 OR dndMode != 'DND' OR dndRestoreMode != 'RESTORE_PREVIOUS' OR " +
                            "opacityWidget != 1.0 OR offHoursWidgetMode != 'NOT_IN_SCHOOL' LIMIT 1",
                        null
                    ).use { it.moveToFirst() }
                    hasContentRows || hasCustomSettings
                }
            }.getOrDefault(false)
        }

        private fun profileDatabaseLastModified(context: Context, profileId: Long): Long =
            context.getDatabasePath(BellTimeDatabase.databaseNameForProfile(profileId)).lastModified()

        private val PROFILE_DATABASE_NAME = Regex("belltime_profile_(\\d+)\\.db")
        private val PROFILE_DATA_TABLES = listOf(
            "subjects",
            "schedule_items",
            "period_configs",
            "shift_rotations",
            "quick_shifts",
            "reminders",
            "calendar_date_overrides",
            "focus_session",
            "focus_session_history"
        )
    }
}
