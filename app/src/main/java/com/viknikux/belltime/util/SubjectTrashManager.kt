package com.viknikux.belltime.util

import android.content.Context
import androidx.room.withTransaction
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import org.json.JSONArray
import org.json.JSONObject

data class SubjectTrashEntry(
    val subject: Subject,
    val deletedAtMillis: Long,
    val scheduleItems: List<ScheduleItem>,
    val linkedReminderIds: List<Long>
) {
    val daysUntilExpiry: Int
        get() = (((EXPIRY_MILLIS - (System.currentTimeMillis() - deletedAtMillis)).coerceAtLeast(0L) + 86_399_999L) / 86_400_000L).toInt()

    companion object { const val EXPIRY_MILLIS = 7L * 24L * 60L * 60L * 1000L }
}

/** Keeps a seven-day, profile-scoped undo snapshot while removing subjects from the live timetable. */
object SubjectTrashManager {
    private const val PREFS = "belltime_subject_trash"
    private const val ASK_BEFORE_DELETE = "ask_before_subject_delete"

    suspend fun deleteSubject(context: Context, subjectId: Long): Result<Unit> = runCatching {
        val app = BellTimeApplication.instance
        val db = app.database
        val subject = db.subjectDao().getSubjectById(subjectId) ?: error("Subject no longer exists.")
        val slots = db.scheduleDao().getScheduleItemsForSubjectSync(subjectId)
        val reminderIds = db.reminderDao().getRemindersForSubjectSync(subjectId).map { it.id }
        val entry = SubjectTrashEntry(subject, System.currentTimeMillis(), slots, reminderIds)
        val profileId = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()?.id ?: 1L
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = trashKey(profileId)
        val trash = readEntries(prefs.getString(key, null)).toMutableList()
        trash.removeAll { it.subject.id == subjectId }
        trash.add(entry)
        prefs.edit().putString(key, encodeEntries(trash)).apply()

        try {
            db.withTransaction { db.subjectDao().deleteSubjectById(subjectId) }
        } catch (error: Throwable) {
            trash.removeAll { it.subject.id == subjectId }
            prefs.edit().putString(key, encodeEntries(trash)).apply()
            throw error
        }
    }

    suspend fun restoreSubject(context: Context, subjectId: Long): Result<Unit> = runCatching {
        val app = BellTimeApplication.instance
        val profileId = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()?.id ?: 1L
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = trashKey(profileId)
        val entries = readEntries(prefs.getString(key, null)).toMutableList()
        val entry = entries.firstOrNull { it.subject.id == subjectId } ?: error("This undo item expired.")
        require(System.currentTimeMillis() - entry.deletedAtMillis <= SubjectTrashEntry.EXPIRY_MILLIS) {
            "This undo item expired after seven days."
        }
        val db = app.database
        db.withTransaction {
            db.subjectDao().insertSubject(entry.subject)
            if (entry.scheduleItems.isNotEmpty()) db.scheduleDao().insertScheduleItems(entry.scheduleItems)
            entry.linkedReminderIds.forEach { db.reminderDao().relinkSubject(it, subjectId) }
        }
        entries.removeAll { it.subject.id == subjectId }
        prefs.edit().putString(key, encodeEntries(entries)).apply()
    }

    suspend fun getEntries(context: Context): List<SubjectTrashEntry> {
        val app = BellTimeApplication.instance
        val profileId = app.profilesDatabase.scheduleProfileDao().getActiveProfileSync()?.id ?: 1L
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = trashKey(profileId)
        val all = readEntries(prefs.getString(key, null))
        val active = all.filter { System.currentTimeMillis() - it.deletedAtMillis <= SubjectTrashEntry.EXPIRY_MILLIS }
        if (active.size != all.size) prefs.edit().putString(key, encodeEntries(active)).apply()
        return active.sortedByDescending { it.deletedAtMillis }
    }

    fun askBeforeDelete(context: Context): Boolean = context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(ASK_BEFORE_DELETE, true)

    fun setAskBeforeDelete(context: Context, ask: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ASK_BEFORE_DELETE, ask).apply()
    }

    private fun trashKey(profileId: Long) = "trash_profile_$profileId"

    private fun encodeEntries(entries: List<SubjectTrashEntry>): String = JSONArray().apply {
        entries.forEach { entry ->
            put(JSONObject().apply {
                put("deletedAt", entry.deletedAtMillis)
                put("subject", JSONObject().apply {
                    put("id", entry.subject.id)
                    put("name", entry.subject.name)
                    put("color", entry.subject.colorHex)
                    put("classroom", entry.subject.classroom)
                    put("teacher", entry.subject.teacher)
                    put("note", entry.subject.note)
                })
                put("slots", JSONArray().apply {
                    entry.scheduleItems.forEach { slot -> put(JSONObject().apply {
                        put("id", slot.id)
                        put("profileId", slot.profileId)
                        put("day", slot.dayOfWeek)
                        put("subjectId", slot.subjectId)
                        put("period", slot.periodIndex)
                        put("shift", slot.shiftType)
                        put("classroom", slot.classroom)
                    }) }
                })
                put("reminders", JSONArray().apply { entry.linkedReminderIds.forEach(::put) })
            })
        }
    }.toString()

    private fun readEntries(serialized: String?): List<SubjectTrashEntry> = try {
        val array = JSONArray(serialized ?: return emptyList())
        buildList {
            for (index in 0 until array.length()) {
                val value = array.optJSONObject(index) ?: continue
                val subjectJson = value.optJSONObject("subject") ?: continue
                val subject = Subject(
                    id = subjectJson.optLong("id"),
                    name = subjectJson.optString("name"),
                    colorHex = subjectJson.optString("color", "#6750A4"),
                    classroom = subjectJson.optString("classroom"),
                    teacher = subjectJson.optString("teacher"),
                    note = subjectJson.optString("note")
                )
                val slotsJson = value.optJSONArray("slots") ?: JSONArray()
                val slots = buildList {
                    for (slotIndex in 0 until slotsJson.length()) {
                        val slot = slotsJson.optJSONObject(slotIndex) ?: continue
                        add(ScheduleItem(
                            id = slot.optLong("id"),
                            profileId = slot.optLong("profileId"),
                            dayOfWeek = slot.optInt("day"),
                            subjectId = slot.optLong("subjectId"),
                            periodIndex = slot.optInt("period"),
                            shiftType = slot.optInt("shift"),
                            classroom = slot.optString("classroom")
                        ))
                    }
                }
                val reminderJson = value.optJSONArray("reminders") ?: JSONArray()
                val reminderIds = buildList { for (i in 0 until reminderJson.length()) add(reminderJson.optLong(i)) }
                add(SubjectTrashEntry(subject, value.optLong("deletedAt"), slots, reminderIds))
            }
        }
    } catch (_: Exception) { emptyList() }
}
