package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey
    val id: Long = 1,
    val accentColor: String = "SYSTEM",
    val displayMode: String = "SYSTEM", // "SYSTEM", "LIGHT", "DARK", "OLED", "OLED_PLUS", "TIME_CYCLE"
    val isDndAutoEnabled: Boolean = false,
    val dndMode: String = "DND", // "DND", "SILENT", "VIBRATE"
    val dndRestoreMode: String = "RESTORE_PREVIOUS", // "RESTORE_PREVIOUS", "NORMAL"
    val opacityWidget: Float = 1.0f,
    val offHoursWidgetMode: String = "NOT_IN_SCHOOL", // "NOT_IN_SCHOOL", "SHOW_REMINDERS", "HIDDEN"
    @ColumnInfo(defaultValue = "'SYSTEM'") val widgetBackgroundColor: String = "SYSTEM",
    @ColumnInfo(defaultValue = "'FLOATING'") val navigationBarMode: String = "FLOATING", // "FLOATING", "DOCKED"
    @ColumnInfo(defaultValue = "0") val disableAnimations: Boolean = false,
    @ColumnInfo(defaultValue = "0") val disableNavBarAutohide: Boolean = false,
    @ColumnInfo(defaultValue = "1.0") val liquidGlassDistortionStrength: Float = 1.0f,
    @ColumnInfo(defaultValue = "1.0") val glassReflectionStrength: Float = 1.0f,
    @ColumnInfo(defaultValue = "1.0") val glassReflectionSensitivity: Float = 1.0f,
    @ColumnInfo(defaultValue = "0.5") val liquidGlassBounciness: Float = 0.5f,
    @ColumnInfo(defaultValue = "'GLASSMORPHISM'") val navigationBarAppearance: String = "GLASSMORPHISM", // TRANSPARENT, OPAQUE, BLUR, GLASSMORPHISM
    @ColumnInfo(defaultValue = "1") val navigationBarHaptics: Boolean = true,
    @ColumnInfo(defaultValue = "'MEDIUM'") val hapticStrength: String = "MEDIUM", // LIGHT, MEDIUM, HEAVY
    @ColumnInfo(defaultValue = "1") val isGaussianBlurEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "24.0") val blurRadius: Float = 24.0f,
    @ColumnInfo(defaultValue = "1") val isGlassmorphismEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0.85") val pillOpacity: Float = 0.85f,
    @ColumnInfo(defaultValue = "1") val isPillBlurEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "'PILL'") val pillStyle: String = "PILL", // PILL, SQUIRCLE, RECTANGLE
    @ColumnInfo(defaultValue = "'SYSTEM'") val navBarBackgroundColor: String = "SYSTEM",
    @ColumnInfo(defaultValue = "'SYSTEM'") val navBarHighlighterColor: String = "SYSTEM",
    @ColumnInfo(defaultValue = "0.85") val navBarHighlighterOpacity: Float = 0.85f,
    @ColumnInfo(defaultValue = "0") val isNavBarHighlighterBlurEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "'1,2,3,4,5'") val activeSchoolDays: String = "1,2,3,4,5", // ISO day numbers: Monday=1 ... Sunday=7
    @ColumnInfo(defaultValue = "25") val focusMinutes: Int = 25,
    @ColumnInfo(defaultValue = "5") val shortBreakMinutes: Int = 5,
    @ColumnInfo(defaultValue = "15") val longBreakMinutes: Int = 15,
    @ColumnInfo(defaultValue = "4") val focusIntervalsBeforeLongBreak: Int = 4,
    @ColumnInfo(defaultValue = "4") val focusTargetRounds: Int = 4, // 0 means continuous
    @ColumnInfo(defaultValue = "0") val focusAutoStartBreaks: Boolean = false,
    @ColumnInfo(defaultValue = "0") val focusAutoStartWork: Boolean = false,
    @ColumnInfo(defaultValue = "'NOTIFICATION'") val focusAlertMethod: String = "NOTIFICATION", // SOUND, VIBRATION, VISUAL, NOTIFICATION
    @ColumnInfo(defaultValue = "'DEFAULT'") val focusAlertTone: String = "DEFAULT",
    @ColumnInfo(defaultValue = "1") val reminderNotificationsEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0") val defaultReminderLeadMinutes: Int = 0,
    @ColumnInfo(defaultValue = "0") val onboardingCompleted: Boolean = false,
    @ColumnInfo(defaultValue = "''") val winterBreakStartIso: String = "",
    @ColumnInfo(defaultValue = "''") val winterBreakEndIso: String = "",
    @ColumnInfo(defaultValue = "''") val summerBreakStartIso: String = "",
    @ColumnInfo(defaultValue = "''") val summerBreakEndIso: String = "",
    @ColumnInfo(defaultValue = "''") val permanentHolidays: String = ""
)
