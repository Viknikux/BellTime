package com.viknikux.belltime.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.automation.DndAutomationManager
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.ScheduleProfile
import com.viknikux.belltime.data.repository.PeriodConfigRepository
import com.viknikux.belltime.data.repository.ScheduleProfileRepository
import com.viknikux.belltime.data.repository.SettingsRepository
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.ProfileRestartManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

data class SettingsUiState(
    val accentColor: String = "SYSTEM",
    val displayMode: String = "SYSTEM",
    val isDndAutoEnabled: Boolean = false,
    val dndMode: String = "DND",
    val dndRestoreMode: String = "RESTORE_PREVIOUS",
    val opacityWidget: Float = 1.0f,
    val offHoursWidgetMode: String = "NOT_IN_SCHOOL",
    val widgetBackgroundColor: String = "SYSTEM",
    val navigationBarMode: String = "FLOATING",
    val disableAnimations: Boolean = false,
    val disableNavBarAutohide: Boolean = false,
    val liquidGlassDistortionStrength: Float = 1.0f,
    val glassReflectionStrength: Float = 1.0f,
    val glassReflectionSensitivity: Float = 1.0f,
    val liquidGlassBounciness: Float = 0.5f,
    val navigationBarAppearance: String = "GLASSMORPHISM",
    val navigationBarHaptics: Boolean = true,
    val hapticStrength: String = "MEDIUM",
    val isGaussianBlurEnabled: Boolean = true,
    val blurRadius: Float = 24.0f,
    val isGlassmorphismEnabled: Boolean = true,
    val pillOpacity: Float = 0.85f,
    val isPillBlurEnabled: Boolean = true,
    val pillStyle: String = "PILL",
    val navBarBackgroundColor: String = "SYSTEM",
    val navBarHighlighterColor: String = "SYSTEM",
    val navBarHighlighterOpacity: Float = 0.85f,
    val isNavBarHighlighterBlurEnabled: Boolean = false,
    val activeSchoolDays: Set<Int> = setOf(1, 2, 3, 4, 5),
    val reminderNotificationsEnabled: Boolean = true,
    val defaultReminderLeadMinutes: Int = 0,
    val winterBreakStartIso: String = "",
    val winterBreakEndIso: String = "",
    val summerBreakStartIso: String = "",
    val summerBreakEndIso: String = "",
    val permanentHolidays: String = "",
    val hasDndPermission: Boolean = false,
    val profiles: List<ScheduleProfile> = emptyList(),
    val periodConfigs: List<PeriodConfig> = emptyList(),
    val selectedMasterShift: Int = 1,
    val isSwitchingProfile: Boolean = false
) {
    val activeProfileName: String
        get() = profiles.find { it.isSelected }?.name ?: "Default Profile"
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val profileRepository: ScheduleProfileRepository,
    private val periodConfigRepository: PeriodConfigRepository
) : ViewModel() {

    private val settingsWriteMutex = Mutex()

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
        loadProfiles()
        loadPeriodConfigs()
    }

    private fun loadPeriodConfigs() {
        viewModelScope.launch {
            periodConfigRepository.allPeriodConfigs.collect { configs ->
                _uiState.update { it.copy(periodConfigs = configs) }
            }
        }
    }

    private fun loadSettings() {
        viewModelScope.launch {
            settingsRepository.settings.collect { loaded ->
                val settings = loaded ?: AppSettings()
                val normalizedPillStyle = when (settings.pillStyle.uppercase()) {
                "SQUIRCLE", "ROUNDED" -> "SQUIRCLE"
                "RECTANGLE", "COMPACT" -> "RECTANGLE"
                else -> "PILL"
            }
            val normalizedBarMode = if (settings.navigationBarMode == "DOCKED") "DOCKED" else "FLOATING"
            val storedAppearance = settings.navigationBarAppearance.uppercase()
            val normalizedAppearance = if (
                normalizedBarMode == "DOCKED" &&
                storedAppearance in setOf("GLASSMORPHISM", "LIQUID_GLASS")
            ) {
                "BLUR"
            } else {
                storedAppearance
            }
            _uiState.update {
                it.copy(
                    accentColor = settings.accentColor,
                    displayMode = settings.displayMode,
                    isDndAutoEnabled = settings.isDndAutoEnabled,
                    dndMode = settings.dndMode,
                    dndRestoreMode = settings.dndRestoreMode,
                    opacityWidget = settings.opacityWidget,
                    offHoursWidgetMode = settings.offHoursWidgetMode,
                    widgetBackgroundColor = settings.widgetBackgroundColor,
                    navigationBarMode = normalizedBarMode,
                    disableAnimations = settings.disableAnimations,
                    disableNavBarAutohide = settings.disableNavBarAutohide,
                    liquidGlassDistortionStrength = settings.liquidGlassDistortionStrength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f,
                    glassReflectionStrength = settings.glassReflectionStrength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f,
                    glassReflectionSensitivity = settings.glassReflectionSensitivity.takeIf(Float::isFinite)?.coerceIn(0.2f, 2.5f) ?: 1f,
                    liquidGlassBounciness = settings.liquidGlassBounciness.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.5f,
                    navigationBarAppearance = normalizedAppearance,
                    navigationBarHaptics = settings.navigationBarHaptics,
                    hapticStrength = settings.hapticStrength,
                    isGaussianBlurEnabled = settings.isGaussianBlurEnabled,
                    blurRadius = settings.blurRadius.takeIf(Float::isFinite)?.coerceIn(4f, 48f) ?: 24f,
                    isGlassmorphismEnabled = settings.isGlassmorphismEnabled,
                    pillOpacity = settings.pillOpacity.takeIf(Float::isFinite)?.coerceIn(0.1f, 1f) ?: 0.85f,
                    isPillBlurEnabled = settings.isPillBlurEnabled,
                    pillStyle = normalizedPillStyle,
                    navBarBackgroundColor = settings.navBarBackgroundColor,
                    navBarHighlighterColor = settings.navBarHighlighterColor,
                    navBarHighlighterOpacity = settings.navBarHighlighterOpacity.coerceIn(0.1f, 1f),
                    isNavBarHighlighterBlurEnabled = settings.isNavBarHighlighterBlurEnabled,
                    reminderNotificationsEnabled = settings.reminderNotificationsEnabled,
                    defaultReminderLeadMinutes = settings.defaultReminderLeadMinutes,
                    winterBreakStartIso = settings.winterBreakStartIso,
                    winterBreakEndIso = settings.winterBreakEndIso,
                    summerBreakStartIso = settings.summerBreakStartIso,
                    summerBreakEndIso = settings.summerBreakEndIso,
                    permanentHolidays = settings.permanentHolidays,
                    activeSchoolDays = settings.activeSchoolDays.split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet()
                )
            }
                if (normalizedAppearance != storedAppearance || normalizedBarMode != settings.navigationBarMode) {
                    persistCurrentSettings()
                }
            }
        }
    }

    private fun loadProfiles() {
        viewModelScope.launch {
            val list = profileRepository.getAllProfilesSync()
            if (list.isEmpty()) {
                val defaultId = profileRepository.insertProfile(ScheduleProfile(name = "Default Profile", isSelected = true))
                _uiState.update { it.copy(profiles = listOf(ScheduleProfile(id = defaultId, name = "Default Profile", isSelected = true))) }
            } else {
                _uiState.update { it.copy(profiles = list) }
            }
        }
    }

    fun createProfile(name: String) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                val app = BellTimeApplication.instance
                _uiState.update { it.copy(isSwitchingProfile = true) }
                GlanceUpdateReceiver.cancelAlarms(app)
                LiveGlanceForegroundService.stop(app)

                profileRepository.insertAndActivateProfile(
                    ScheduleProfile(name = name.trim(), isSelected = false)
                )
                ProfileRestartManager.restart(app)
            }
        }
    }

    fun renameProfile(profile: ScheduleProfile, newName: String) {
        viewModelScope.launch {
            if (newName.isNotBlank()) {
                profileRepository.updateProfile(profile.copy(name = newName.trim()))
                loadProfiles()
            }
        }
    }

    fun switchProfile(profileId: Long) {
        viewModelScope.launch {
            val profiles = profileRepository.getAllProfilesSync()
            if (profiles.none { it.id == profileId } || profiles.firstOrNull { it.isSelected }?.id == profileId) {
                return@launch
            }

            val app = BellTimeApplication.instance
            _uiState.update { it.copy(isSwitchingProfile = true) }
            GlanceUpdateReceiver.cancelAlarms(app)
            LiveGlanceForegroundService.stop(app)

            profileRepository.setActiveProfile(profileId)
            ProfileRestartManager.restart(app)
        }
    }

    fun deleteProfile(profile: ScheduleProfile) {
        viewModelScope.launch {
            val profiles = profileRepository.getAllProfilesSync()
            if (profiles.size > 1) {
                val deletingActiveProfile = profiles.firstOrNull { it.isSelected }?.id == profile.id
                val replacementProfile = if (deletingActiveProfile) {
                    profiles.firstOrNull { it.id != profile.id }
                } else {
                    null
                }

                if (deletingActiveProfile && replacementProfile == null) return@launch

                if (deletingActiveProfile) {
                    val app = BellTimeApplication.instance
                    _uiState.update { it.copy(isSwitchingProfile = true) }
                    GlanceUpdateReceiver.cancelAlarms(app)
                    LiveGlanceForegroundService.stop(app)
                    profileRepository.deleteProfileAndActivate(profile.id, replacementProfile!!.id)
                    deleteProfileDatabaseFiles(app, profile.id)
                    ProfileRestartManager.restart(app)
                } else {
                    val app = BellTimeApplication.instance
                    profileRepository.deleteProfile(profile)
                    deleteProfileDatabaseFiles(app, profile.id)
                    loadProfiles()
                }
            }
        }
    }

    private fun deleteProfileDatabaseFiles(app: BellTimeApplication, profileId: Long) {
        if (profileId <= 1L) return
        val dbName = com.viknikux.belltime.data.database.BellTimeDatabase.databaseNameForProfile(profileId)
        runCatching { app.deleteDatabase(dbName) }
        val dbFile = app.getDatabasePath(dbName)
        listOf(dbFile, java.io.File("${dbFile.path}-wal"), java.io.File("${dbFile.path}-shm"), java.io.File("${dbFile.path}-journal"))
            .forEach { file -> runCatching { if (file.exists()) file.delete() } }
    }

    fun persistSettings() {
        viewModelScope.launch {
            persistCurrentSettings()
        }
    }

    suspend fun persistCurrentSettings() {
        settingsWriteMutex.withLock {
            val state = _uiState.value
            val existing = settingsRepository.getSettingsSync() ?: AppSettings()
            val settings = existing.copy(
                accentColor = state.accentColor,
                displayMode = state.displayMode,
                isDndAutoEnabled = state.isDndAutoEnabled,
                dndMode = state.dndMode,
                dndRestoreMode = state.dndRestoreMode,
                opacityWidget = state.opacityWidget,
                offHoursWidgetMode = state.offHoursWidgetMode,
                widgetBackgroundColor = state.widgetBackgroundColor,
                navigationBarMode = state.navigationBarMode,
                disableAnimations = state.disableAnimations,
                disableNavBarAutohide = state.disableNavBarAutohide,
                liquidGlassDistortionStrength = state.liquidGlassDistortionStrength,
                glassReflectionStrength = state.glassReflectionStrength,
                glassReflectionSensitivity = state.glassReflectionSensitivity,
                liquidGlassBounciness = state.liquidGlassBounciness,
                navigationBarAppearance = state.navigationBarAppearance,
                navigationBarHaptics = state.navigationBarHaptics,
                hapticStrength = state.hapticStrength,
                isGaussianBlurEnabled = state.isGaussianBlurEnabled,
                blurRadius = state.blurRadius,
                isGlassmorphismEnabled = state.isGlassmorphismEnabled,
                pillOpacity = state.pillOpacity,
                isPillBlurEnabled = state.isPillBlurEnabled,
                pillStyle = state.pillStyle,
                navBarBackgroundColor = state.navBarBackgroundColor,
                navBarHighlighterColor = state.navBarHighlighterColor,
                navBarHighlighterOpacity = state.navBarHighlighterOpacity,
                isNavBarHighlighterBlurEnabled = state.isNavBarHighlighterBlurEnabled,
                activeSchoolDays = state.activeSchoolDays.sorted().joinToString(","),
                reminderNotificationsEnabled = state.reminderNotificationsEnabled,
                defaultReminderLeadMinutes = state.defaultReminderLeadMinutes,
                winterBreakStartIso = state.winterBreakStartIso,
                winterBreakEndIso = state.winterBreakEndIso,
                summerBreakStartIso = state.summerBreakStartIso,
                summerBreakEndIso = state.summerBreakEndIso,
                permanentHolidays = state.permanentHolidays
            )
            settingsRepository.saveSettings(settings)
        }
        GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
    }

    fun setWinterBreak(startIso: String, endIso: String) {
        _uiState.update { it.copy(winterBreakStartIso = startIso, winterBreakEndIso = endIso) }
        persistSettings()
    }

    fun setSummerBreak(startIso: String, endIso: String) {
        _uiState.update { it.copy(summerBreakStartIso = startIso, summerBreakEndIso = endIso) }
        persistSettings()
    }

    fun setPermanentHolidays(holidays: String) {
        _uiState.update { it.copy(permanentHolidays = holidays) }
        persistSettings()
    }

    fun setAcademicCalendarDates(
        winterStart: String,
        winterEnd: String,
        summerStart: String,
        summerEnd: String,
        permanentHolidays: String
    ) {
        _uiState.update {
            it.copy(
                winterBreakStartIso = winterStart,
                winterBreakEndIso = winterEnd,
                summerBreakStartIso = summerStart,
                summerBreakEndIso = summerEnd,
                permanentHolidays = permanentHolidays
            )
        }
        persistSettings()
    }

    fun checkDndPermission(context: Context) {
        val hasPermission = DndAutomationManager.hasNotificationPolicyPermission(context)
        _uiState.update { it.copy(hasDndPermission = hasPermission) }
    }

    fun setAccentColor(color: String) {
        _uiState.update { it.copy(accentColor = color) }
        persistSettings()
    }

    fun setDisplayMode(mode: String) {
        _uiState.update { it.copy(displayMode = mode) }
        BellTimeApplication.instance.getSharedPreferences("belltime_theme", android.content.Context.MODE_PRIVATE)
            .edit().putString("display_mode", mode).apply()
        persistSettings()
    }

    fun setDndAutoEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isDndAutoEnabled = enabled) }
        persistSettings()
    }

    fun setDndMode(mode: String) {
        _uiState.update { it.copy(dndMode = mode) }
        persistSettings()
    }

    fun setDndRestoreMode(mode: String) {
        _uiState.update { it.copy(dndRestoreMode = mode) }
        persistSettings()
    }

    fun setOpacityWidget(opacity: Float, persist: Boolean = true) {
        _uiState.update { it.copy(opacityWidget = opacity) }
        if (persist) persistSettings()
    }

    fun setOffHoursWidgetMode(mode: String) {
        _uiState.update { it.copy(offHoursWidgetMode = mode) }
        persistSettings()
    }

    fun setWidgetBackgroundColor(color: String) {
        val normalized = if (color.equals("SYSTEM", ignoreCase = true) || color.isBlank()) "SYSTEM" else color.trim()
        _uiState.update { it.copy(widgetBackgroundColor = normalized) }
        persistSettings()
    }

    fun setNavigationBarMode(mode: String) {
        val normalizedMode = if (mode == "DOCKED") "DOCKED" else "FLOATING"
        _uiState.update { current ->
            current.copy(
                navigationBarMode = normalizedMode,
                navigationBarAppearance = if (
                    normalizedMode == "DOCKED" &&
                    current.navigationBarAppearance in setOf("GLASSMORPHISM", "LIQUID_GLASS")
                ) {
                    "BLUR"
                } else current.navigationBarAppearance
            )
        }
        persistSettings()
    }

    fun setDisableAnimations(disabled: Boolean) {
        _uiState.update { it.copy(disableAnimations = disabled) }
        persistSettings()
    }

    fun setDisableNavBarAutohide(disabled: Boolean) {
        _uiState.update { it.copy(disableNavBarAutohide = disabled) }
        persistSettings()
    }

    fun setLiquidGlassDistortionStrength(strength: Float, persist: Boolean = true) {
        _uiState.update { it.copy(liquidGlassDistortionStrength = strength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f) }
        if (persist) persistSettings()
    }

    fun setGlassReflectionStrength(strength: Float, persist: Boolean = true) {
        _uiState.update { it.copy(glassReflectionStrength = strength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f) }
        if (persist) persistSettings()
    }

    fun setGlassReflectionSensitivity(sensitivity: Float, persist: Boolean = true) {
        _uiState.update { it.copy(glassReflectionSensitivity = sensitivity.takeIf(Float::isFinite)?.coerceIn(0.2f, 2.5f) ?: 1f) }
        if (persist) persistSettings()
    }

    fun setLiquidGlassBounciness(bounciness: Float, persist: Boolean = true) {
        _uiState.update { it.copy(liquidGlassBounciness = bounciness.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.5f) }
        if (persist) persistSettings()
    }

    fun setNavigationBarAppearance(appearance: String) {
        val requested = appearance.uppercase().takeIf {
            it in setOf("TRANSPARENT", "OPAQUE", "BLUR", "GLASSMORPHISM", "LIQUID_GLASS", "CUSTOM")
        } ?: "TRANSPARENT"
        val selected = if (
            _uiState.value.navigationBarMode == "DOCKED" &&
            requested in setOf("GLASSMORPHISM", "LIQUID_GLASS")
        ) "BLUR" else requested
        _uiState.update { it.copy(navigationBarAppearance = selected) }
        persistSettings()
    }

    fun setNavigationBarHaptics(enabled: Boolean) {
        _uiState.update { it.copy(navigationBarHaptics = enabled) }
        persistSettings()
    }

    fun setHapticStrength(strength: String) {
        val selected = strength.uppercase().takeIf { it in setOf("LIGHT", "MEDIUM", "HEAVY") } ?: "MEDIUM"
        _uiState.update { it.copy(hapticStrength = selected) }
        persistSettings()
    }

    fun setGaussianBlurEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isGaussianBlurEnabled = enabled) }
        persistSettings()
    }

    fun setBlurRadius(radius: Float, persist: Boolean = true) {
        _uiState.update { it.copy(blurRadius = radius.takeIf(Float::isFinite)?.coerceIn(4f, 48f) ?: 24f) }
        if (persist) persistSettings()
    }

    fun setGlassmorphismEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isGlassmorphismEnabled = enabled) }
        persistSettings()
    }

    fun setPillOpacity(opacity: Float, persist: Boolean = true) {
        _uiState.update { it.copy(pillOpacity = opacity.takeIf(Float::isFinite)?.coerceIn(0.1f, 1f) ?: 0.85f) }
        if (persist) persistSettings()
    }

    fun setPillBlurEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isPillBlurEnabled = enabled) }
        persistSettings()
    }

    fun setPillStyle(style: String) {
        val selected = style.uppercase().takeIf { it in setOf("PILL", "SQUIRCLE", "RECTANGLE") } ?: "PILL"
        _uiState.update { it.copy(pillStyle = selected) }
        persistSettings()
    }

    fun setNavBarBackgroundColor(color: String) {
        val normalized = if (color.equals("SYSTEM", ignoreCase = true) || color.isBlank()) "SYSTEM" else color.trim()
        _uiState.update { it.copy(navBarBackgroundColor = normalized) }
        persistSettings()
    }

    fun setNavBarHighlighterColor(color: String) {
        val normalized = if (color.equals("SYSTEM", ignoreCase = true) || color.isBlank()) "SYSTEM" else color.trim()
        _uiState.update { it.copy(navBarHighlighterColor = normalized) }
        persistSettings()
    }

    fun setNavBarHighlighterOpacity(opacity: Float, persist: Boolean = true) {
        val safeOpacity = opacity.takeIf(Float::isFinite)?.coerceIn(0.1f, 1f) ?: 0.85f
        _uiState.update { it.copy(navBarHighlighterOpacity = safeOpacity) }
        if (persist) persistSettings()
    }

    fun setNavBarHighlighterBlurEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isNavBarHighlighterBlurEnabled = enabled) }
        persistSettings()
    }

    fun setSchoolDayEnabled(day: Int, enabled: Boolean) {
        if (day !in 1..7) return
        _uiState.update { state ->
            state.copy(activeSchoolDays = if (enabled) state.activeSchoolDays + day else state.activeSchoolDays - day)
        }
        persistSettings()
    }

    fun setReminderNotificationsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(reminderNotificationsEnabled = enabled) }
        persistSettings()
    }

    fun setDefaultReminderLeadMinutes(minutes: Int) {
        _uiState.update { it.copy(defaultReminderLeadMinutes = minutes.coerceIn(0, 10_080)) }
        persistSettings()
    }

    fun setSelectedMasterShift(shift: Int) {
        _uiState.update { it.copy(selectedMasterShift = shift) }
    }

    fun savePeriodConfig(periodNumber: Int, shiftType: Int, startTimeMinutes: Int, endTimeMinutes: Int) {
        viewModelScope.launch {
            val existing = periodConfigRepository.getAllPeriodConfigsSync().firstOrNull {
                it.periodNumber == periodNumber && it.shiftType == shiftType
            }
            if (existing != null) {
                periodConfigRepository.updatePeriodConfig(
                    existing.copy(startTimeMinutes = startTimeMinutes, endTimeMinutes = endTimeMinutes)
                )
            } else {
                periodConfigRepository.insertPeriodConfig(
                    PeriodConfig(
                        periodNumber = periodNumber,
                        shiftType = shiftType,
                        startTimeMinutes = startTimeMinutes,
                        endTimeMinutes = endTimeMinutes
                    )
                )
            }
            GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
        }
    }

    fun deletePeriodConfig(config: PeriodConfig) {
        viewModelScope.launch {
            periodConfigRepository.deletePeriodConfig(config)
            GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
        }
    }

    fun replacePeriodConfigsForShift(shiftType: Int, configs: List<PeriodConfig>) {
        viewModelScope.launch {
            val existing = periodConfigRepository.getAllPeriodConfigsSync()
                .filter { it.shiftType == shiftType }
            existing.forEach { periodConfigRepository.deletePeriodConfig(it) }
            if (configs.isNotEmpty()) {
                periodConfigRepository.insertPeriodConfigs(configs.map { it.copy(id = 0L, shiftType = shiftType) })
            }
            GlanceUpdateReceiver.enqueueUpdate(BellTimeApplication.instance)
        }
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = BellTimeApplication.instance
                return SettingsViewModel(app.settingsRepository, app.scheduleProfileRepository, app.periodConfigRepository) as T
            }
        }
    }
}
