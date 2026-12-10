package com.viknikux.belltime.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A persisted, user-controlled clock for exercising date- and timetable-dependent behavior. */
object DeveloperClock {
    data class State(
        val developerModeUnlocked: Boolean = false,
        val developerModeEnabled: Boolean = false,
        val enabled: Boolean = false,
        val simulatedAtMillis: Long = 0L,
        val realAnchorMillis: Long = 0L
    )

    data class BackupState(
        val developerModeUnlocked: Boolean,
        val developerModeEnabled: Boolean,
        val clockSimulationEnabled: Boolean,
        val simulatedAtMillis: Long?
    )

    private const val PREFERENCES_NAME = "developer_clock"
    private const val KEY_DEVELOPER_MODE_UNLOCKED = "developer_mode_unlocked"
    private const val KEY_DEVELOPER_MODE_ENABLED = "developer_mode_enabled"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SIMULATED_AT = "simulated_at_millis"
    private const val KEY_REAL_ANCHOR = "real_anchor_millis"

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()
    @Volatile private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        val appContext = context.applicationContext ?: context
        val prefs = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences = prefs
        val clockEnabled = prefs.getBoolean(KEY_ENABLED, false)
        val modeEnabled = prefs.getBoolean(KEY_DEVELOPER_MODE_ENABLED, clockEnabled)
        _state.value = State(
            // Older builds persisted the clock but did not persist the developer-mode unlock.
            developerModeUnlocked = prefs.getBoolean(KEY_DEVELOPER_MODE_UNLOCKED, modeEnabled),
            developerModeEnabled = modeEnabled,
            enabled = clockEnabled,
            simulatedAtMillis = prefs.getLong(KEY_SIMULATED_AT, 0L),
            realAnchorMillis = prefs.getLong(KEY_REAL_ANCHOR, 0L)
        )
    }

    fun nowMillis(): Long {
        val current = _state.value
        if (!current.enabled) return System.currentTimeMillis()
        val elapsedRealMillis = (System.currentTimeMillis() - current.realAnchorMillis).coerceAtLeast(0L)
        return current.simulatedAtMillis + elapsedRealMillis
    }

    fun setSimulation(simulatedAtMillis: Long) {
        val current = State(
            developerModeUnlocked = true,
            developerModeEnabled = true,
            enabled = true,
            simulatedAtMillis = simulatedAtMillis,
            realAnchorMillis = System.currentTimeMillis()
        )
        persist(current)
        _state.value = current
    }

    fun enableDeveloperMode() {
        val current = _state.value.copy(
            developerModeUnlocked = true,
            developerModeEnabled = true
        )
        persist(current)
        _state.value = current
    }

    fun useDeviceTime() {
        val current = _state.value.copy(
            enabled = false,
            simulatedAtMillis = 0L,
            realAnchorMillis = 0L
        )
        persist(current)
        _state.value = current
    }

    fun disableDeveloperMode() {
        val current = State()
        persist(current)
        _state.value = current
    }

    fun exportBackupState(): BackupState {
        val current = _state.value
        return BackupState(
            developerModeUnlocked = current.developerModeUnlocked,
            developerModeEnabled = current.developerModeEnabled,
            clockSimulationEnabled = current.enabled,
            simulatedAtMillis = current.simulatedAtMillis.takeIf { current.enabled }?.let { nowMillis() }
        )
    }

    fun restoreBackupState(backup: BackupState) {
        val modeEnabled = backup.developerModeUnlocked && backup.developerModeEnabled
        val simulationEnabled = modeEnabled &&
            backup.clockSimulationEnabled && backup.simulatedAtMillis != null
        val current = State(
            developerModeUnlocked = backup.developerModeUnlocked,
            developerModeEnabled = modeEnabled,
            enabled = simulationEnabled,
            simulatedAtMillis = backup.simulatedAtMillis.takeIf { simulationEnabled } ?: 0L,
            realAnchorMillis = if (simulationEnabled) System.currentTimeMillis() else 0L
        )
        persist(current)
        _state.value = current
    }

    private fun persist(state: State) {
        preferences?.edit()
            ?.putBoolean(KEY_DEVELOPER_MODE_UNLOCKED, state.developerModeUnlocked)
            ?.putBoolean(KEY_DEVELOPER_MODE_ENABLED, state.developerModeEnabled)
            ?.putBoolean(KEY_ENABLED, state.enabled)
            ?.putLong(KEY_SIMULATED_AT, state.simulatedAtMillis)
            ?.putLong(KEY_REAL_ANCHOR, state.realAnchorMillis)
            ?.apply()
    }
}
