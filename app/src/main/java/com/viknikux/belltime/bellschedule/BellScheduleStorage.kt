package com.viknikux.belltime.bellschedule

import android.content.Context
import com.viknikux.belltime.data.entity.PeriodConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serialization, schema migration, built-in presets, and lightweight local storage
 * for [ScheduleProfile].
 */
object BellScheduleStorage {
    private const val PREFS_NAME = "bell_schedule_profiles_v1"

    fun presetProfile(
        preset: BellSchedulePreset,
        shiftType: Int,
        dayStartMin: Int = if (shiftType == 2) 13 * 60 + 30 else 8 * 60,
        periodCount: Int = 7
    ): ScheduleProfile {
        val id = "shift_$shiftType"
        val shiftName = "Shift $shiftType"
        return when (preset) {
            BellSchedulePreset.UNIFORM -> ScheduleProfile(
                id = id,
                shiftName = shiftName,
                dayStartMin = dayStartMin,
                periodCount = periodCount,
                defaultDurationMin = 40,
                defaultBreakAfterMin = 5,
                rules = emptyList(),
                breakRules = listOf(BreakRule(afterPeriod = 2, minutes = 15)),
                overrides = emptyMap()
            )
            BellSchedulePreset.FRONT_LOADED_SPLIT -> ScheduleProfile(
                id = id,
                shiftName = shiftName,
                dayStartMin = dayStartMin,
                periodCount = periodCount,
                defaultDurationMin = 40,
                defaultBreakAfterMin = 5,
                rules = listOf(
                    DurationRule(fromPeriod = 1, toPeriod = 3, minutes = 45),
                    DurationRule(fromPeriod = 4, toPeriod = null, minutes = 40)
                ),
                breakRules = listOf(BreakRule(afterPeriod = 3, minutes = 15)),
                overrides = emptyMap()
            )
            BellSchedulePreset.CUSTOM -> ScheduleProfile(
                id = id,
                shiftName = shiftName,
                dayStartMin = dayStartMin,
                periodCount = periodCount,
                defaultDurationMin = 40,
                defaultBreakAfterMin = 5,
                rules = listOf(
                    DurationRule(fromPeriod = 1, toPeriod = 3, minutes = 45),
                    DurationRule(fromPeriod = 4, toPeriod = null, minutes = 40)
                ),
                breakRules = listOf(
                    BreakRule(afterPeriod = 2, minutes = 10),
                    BreakRule(afterPeriod = 4, minutes = 15)
                ),
                overrides = emptyMap()
            )
        }
    }

    /** Migrates legacy Room [PeriodConfig] rows into a versioned [ScheduleProfile] without losing custom times. */
    fun migrateLegacyPeriodConfigs(
        configs: List<PeriodConfig>,
        shiftType: Int,
        id: String = "shift_$shiftType",
        shiftName: String = "Shift $shiftType"
    ): ScheduleProfile {
        val sorted = configs.sortedBy { it.periodNumber }
        if (sorted.isEmpty()) {
            return presetProfile(BellSchedulePreset.UNIFORM, shiftType)
        }
        val durations = sorted.map { (it.endTimeMinutes - it.startTimeMinutes).coerceAtLeast(1) }
        val modeDuration = durations.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 40
        val gaps = sorted.zipWithNext { a, b -> (b.startTimeMinutes - a.endTimeMinutes).coerceAtLeast(0) }
        val modeBreak = gaps.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 5

        val overrides = mutableMapOf<Int, PeriodOverride>()
        sorted.forEachIndexed { idx, cfg ->
            val duration = durations[idx]
            val gapAfter = gaps.getOrNull(idx)
            val needsDuration = duration != modeDuration
            val needsBreak = gapAfter != null && gapAfter != modeBreak
            val expectedStart = if (idx == 0) cfg.startTimeMinutes else sorted[idx - 1].endTimeMinutes + (gaps.getOrNull(idx - 1) ?: modeBreak)
            val needsStart = idx > 0 && cfg.startTimeMinutes != expectedStart
            if (needsDuration || needsBreak || needsStart) {
                overrides[cfg.periodNumber] = PeriodOverride(
                    periodNumber = cfg.periodNumber,
                    startMin = cfg.startTimeMinutes.takeIf { needsStart },
                    durationMin = duration.takeIf { needsDuration },
                    breakAfterMin = gapAfter?.takeIf { needsBreak }
                )
            }
        }
        return ScheduleProfile(
            id = id,
            shiftName = shiftName,
            dayStartMin = sorted.first().startTimeMinutes,
            periodCount = sorted.maxOf { it.periodNumber },
            defaultDurationMin = modeDuration,
            defaultBreakAfterMin = modeBreak,
            rules = emptyList(),
            breakRules = emptyList(),
            overrides = overrides,
            version = ScheduleProfile.CURRENT_VERSION
        )
    }

    fun toJson(profile: ScheduleProfile): String {
        val root = JSONObject().apply {
            put("version", profile.version)
            put("id", profile.id)
            put("shiftName", profile.shiftName)
            put("dayStartMin", profile.dayStartMin)
            put("periodCount", profile.periodCount)
            put("defaultDurationMin", profile.defaultDurationMin)
            put("defaultBreakAfterMin", profile.defaultBreakAfterMin)
            put("rules", JSONArray().apply {
                profile.rules.forEach { rule ->
                    put(JSONObject().apply {
                        put("fromPeriod", rule.fromPeriod)
                        if (rule.toPeriod != null) put("toPeriod", rule.toPeriod)
                        put("minutes", rule.minutes)
                    })
                }
            })
            put("breakRules", JSONArray().apply {
                profile.breakRules.forEach { rule ->
                    put(JSONObject().apply {
                        put("afterPeriod", rule.afterPeriod)
                        put("minutes", rule.minutes)
                    })
                }
            })
            put("overrides", JSONObject().apply {
                profile.overrides.forEach { (period, ov) ->
                    put(period.toString(), JSONObject().apply {
                        put("periodNumber", ov.periodNumber)
                        if (ov.startMin != null) put("startMin", ov.startMin)
                        if (ov.durationMin != null) put("durationMin", ov.durationMin)
                        if (ov.breakAfterMin != null) put("breakAfterMin", ov.breakAfterMin)
                        put("locked", ov.locked)
                    })
                }
            })
        }
        return root.toString()
    }

    fun fromJson(json: String): ScheduleProfile? = runCatching {
        val root = JSONObject(json)
        val version = root.optInt("version", 0)
        // Migrate v0 (legacy) seamlessly to current version
        val rules = buildList {
            val arr = root.optJSONArray("rules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    DurationRule(
                        fromPeriod = obj.optInt("fromPeriod", 1),
                        toPeriod = if (obj.has("toPeriod") && !obj.isNull("toPeriod")) obj.optInt("toPeriod") else null,
                        minutes = obj.optInt("minutes", 40)
                    )
                )
            }
        }
        val breakRules = buildList {
            val arr = root.optJSONArray("breakRules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    BreakRule(
                        afterPeriod = obj.optInt("afterPeriod", 1),
                        minutes = obj.optInt("minutes", 5)
                    )
                )
            }
        }
        val overrides = mutableMapOf<Int, PeriodOverride>()
        val ovObj = root.optJSONObject("overrides")
        if (ovObj != null) {
            val keys = ovObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = ovObj.optJSONObject(key) ?: continue
                val pNum = key.toIntOrNull() ?: obj.optInt("periodNumber", 0)
                if (pNum <= 0) continue
                overrides[pNum] = PeriodOverride(
                    periodNumber = pNum,
                    startMin = if (obj.has("startMin") && !obj.isNull("startMin")) obj.optInt("startMin") else null,
                    durationMin = if (obj.has("durationMin") && !obj.isNull("durationMin")) obj.optInt("durationMin") else null,
                    breakAfterMin = if (obj.has("breakAfterMin") && !obj.isNull("breakAfterMin")) obj.optInt("breakAfterMin") else null,
                    locked = obj.optBoolean("locked", false)
                )
            }
        }
        ScheduleProfile(
            id = root.optString("id", "shift_1"),
            shiftName = root.optString("shiftName", "Shift 1"),
            dayStartMin = root.optInt("dayStartMin", 8 * 60),
            periodCount = root.optInt("periodCount", 7),
            defaultDurationMin = root.optInt("defaultDurationMin", 40),
            defaultBreakAfterMin = root.optInt("defaultBreakAfterMin", 5),
            rules = rules,
            breakRules = breakRules,
            overrides = overrides,
            version = maxOf(version, ScheduleProfile.CURRENT_VERSION)
        )
    }.getOrNull()

    fun saveProfile(context: Context, shiftType: Int, profile: ScheduleProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("shift_$shiftType", toJson(profile))
            .apply()
    }

    fun loadProfile(context: Context, shiftType: Int): ScheduleProfile? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("shift_$shiftType", null) ?: return null
        return fromJson(raw)
    }
}
