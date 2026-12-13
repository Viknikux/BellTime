package com.viknikux.belltime.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute : NavKey

@Serializable
data object TimetableRoute : NavKey

@Serializable
data object QuickShiftRoute : NavKey

@Serializable
data object OnboardingRoute : NavKey

@Serializable
data object ShiftRotationRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object NavigationBarSettingsRoute : NavKey

@Serializable
data object AcademicSettingsRoute : NavKey

@Serializable
data object AboutRoute : NavKey

@Serializable
data object DeveloperModeRoute : NavKey

@Serializable
data class FocusTimerRoute(val reminderId: Long? = null) : NavKey

@Serializable
data class StudyRoute(val initialReminderId: Long? = null) : NavKey

@Serializable
data class BackupImportRoute(
    val cacheId: String? = null,
    val displayName: String = "BellTime Backup",
    val errorMessage: String? = null
) : NavKey
