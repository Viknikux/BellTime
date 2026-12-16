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
    version = 3,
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
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()

                try {
                    // Initialize before publishing the singleton so startup services cannot
                    // observe an empty profile list halfway through legacy-profile migration.
                    runBlocking(Dispatchers.IO) {
                        val legacyProfiles = readLegacyProfiles(appContext)
                        instance.runInTransaction {
                            val dao = instance.scheduleProfileDao()
                            val currentProfiles = dao.getAllProfilesSyncBlocking()
                            if (currentProfiles.isEmpty()) {
                                legacyProfiles.forEach { profile ->
                                    dao.insertProfileSync(profile.copy(isSelected = false))
                                }
                            }

                            val profiles = dao.getAllProfilesSyncBlocking()
                            if (profiles.isEmpty()) {
                                dao.insertProfileSync(
                                    ScheduleProfile(name = "Default Profile", isSelected = true)
                                )
                            } else {
                                val selected = profiles.firstOrNull { it.isSelected } ?: profiles.first()
                                dao.setActiveProfileSync(selected.id)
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
    }
}
