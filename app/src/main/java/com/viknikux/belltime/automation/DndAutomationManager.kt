package com.viknikux.belltime.automation

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.viknikux.belltime.data.entity.AppSettings

object DndAutomationManager {

    private const val PREFS_NAME = "belltime_dnd_prefs"
    private const val KEY_IS_APPLIED = "is_dnd_applied"
    private const val KEY_PREV_FILTER = "prev_interruption_filter"
    private const val KEY_PREV_RINGER = "prev_ringer_mode"

    fun hasNotificationPolicyPermission(context: Context): Boolean {
        return try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.isNotificationPolicyAccessGranted == true
        } catch (e: Exception) {
            false
        }
    }

    fun applyAutomation(context: Context, isSchoolActive: Boolean, settings: AppSettings) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isApplied = prefs.getBoolean(KEY_IS_APPLIED, false)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

            if (isSchoolActive) {
                if (!settings.isDndAutoEnabled) return

                if (!isApplied) {
                    val currentFilter = try {
                        notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
                    } catch (e: Exception) {
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    }

                    val currentRinger = try {
                        audioManager.ringerMode
                    } catch (e: Exception) {
                        AudioManager.RINGER_MODE_NORMAL
                    }

                    prefs.edit()
                        .putBoolean(KEY_IS_APPLIED, true)
                        .putInt(KEY_PREV_FILTER, currentFilter)
                        .putInt(KEY_PREV_RINGER, currentRinger)
                        .apply()
                }

                when (settings.dndMode) {
                    "DND" -> {
                        if (hasNotificationPolicyPermission(context) && notificationManager != null) {
                            try {
                                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                            } catch (e: Exception) {
                                try {
                                    audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                                } catch (e2: Exception) {
                                    e2.printStackTrace()
                                }
                            }
                        } else {
                            try {
                                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                    "SILENT" -> {
                        try {
                            audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    "VIBRATE" -> {
                        try {
                            audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            } else {
                if (isApplied) {
                    val prevFilter = prefs.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
                    val prevRinger = prefs.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL)

                    if (settings.dndRestoreMode == "RESTORE_PREVIOUS") {
                        if (hasNotificationPolicyPermission(context) && notificationManager != null) {
                            try {
                                notificationManager.setInterruptionFilter(prevFilter)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        try {
                            audioManager.ringerMode = prevRinger
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    } else {
                        // NORMAL profile
                        if (hasNotificationPolicyPermission(context) && notificationManager != null) {
                            try {
                                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        try {
                            audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    prefs.edit()
                        .putBoolean(KEY_IS_APPLIED, false)
                        .apply()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
