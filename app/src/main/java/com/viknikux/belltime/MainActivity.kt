package com.viknikux.belltime

import android.content.Intent
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.glance.appwidget.updateAll
import com.viknikux.belltime.ui.navigation.BackupImportRoute
import com.viknikux.belltime.ui.navigation.BellTimeNavHost
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.BtbBackupManager
import com.viknikux.belltime.util.ProfileRestartManager
import com.viknikux.belltime.util.shouldShowProfileOnboarding
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.widget.BellTimeWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val incomingBackupRoute = mutableStateOf<BackupImportRoute?>(null)
    private val resolvedInitialRoute = mutableStateOf<String?>(null)
    private var incomingBackupJob: Job? = null
    @Volatile private var initialStateLoading = true

    private var wentToBackground = false
    private var ignoreNextStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { initialStateLoading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        ignoreNextStart = true
        if (savedInstanceState == null) recordColdAppOpen()
        val initialRoute = intent?.getStringExtra(ProfileRestartManager.EXTRA_INITIAL_ROUTE)
        val restoredRoute = savedInstanceState?.getString(KEY_RESOLVED_ROUTE)
        if (restoredRoute != null) {
            resolvedInitialRoute.value = restoredRoute
            initialStateLoading = false
        }

        setContent {
            val settingsFlow = BellTimeApplication.instance.settingsRepository.settings
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val incomingRoute by incomingBackupRoute
            val resolvedRoute by resolvedInitialRoute
            LaunchedEffect(restoredRoute) {
                if (restoredRoute != null) return@LaunchedEffect
                val initialDestination = withContext(Dispatchers.IO) {
                    runCatching {
                        val db = BellTimeApplication.instance.database
                        // Wait for Room's initial emissions so the first real screen
                        // is composed from the active profile's persisted data.
                        val savedSettings = db.appSettingsDao().getSettings().first()
                        val configuredSchedule = db.scheduleDao().getAllScheduleItemsWithSubject().first()
                        db.periodConfigDao().getAllPeriodConfigs().first()
                        db.shiftRotationDao().getShiftRotation().first()
                        db.quickShiftDao().getAllQuickShifts().first()
                        db.reminderDao().getAllReminders().first()
                        db.calendarDateOverrideDao().observeAll().first()
                        db.focusSessionDao().observe().first()

                        val explicitlyRequestedOnboarding = initialRoute.equals("onboarding", ignoreCase = true)
                        val needsOnboarding = shouldShowProfileOnboarding(
                            hasConfiguredTimetable = configuredSchedule.isNotEmpty(),
                            onboardingCompleted = savedSettings?.onboardingCompleted == true
                        )
                        when {
                            explicitlyRequestedOnboarding || needsOnboarding -> "onboarding"
                            else -> initialRoute ?: "dashboard"
                        }
                    }
                        .getOrElse { initialRoute ?: "dashboard" }
                }
                if (resolvedInitialRoute.value == null) {
                    resolvedInitialRoute.value = initialDestination
                }
                // Let Navigation 3 and its initial screen state consume those emissions
                // before releasing the system splash.
                delay(160)
                initialStateLoading = false
                launch(Dispatchers.IO) {
                    runCatching { BellTimeWidget().updateAll(applicationContext) }
                }
            }

            BellTimeTheme(
                displayMode = settings?.displayMode ?: "SYSTEM",
                accentColorHex = settings?.accentColor
            ) {
                resolvedRoute?.let { destination ->
                    BellTimeNavHost(
                        modifier = Modifier.fillMaxSize(),
                        initialRoute = destination,
                        incomingBackupRoute = incomingRoute,
                        onIncomingBackupRouteConsumed = { incomingBackupRoute.value = null }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (ignoreNextStart) {
            ignoreNextStart = false
            return
        }
        if (wentToBackground) {
            wentToBackground = false
            recordWarmAppOpen()
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            wentToBackground = true
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        resolvedInitialRoute.value?.let { outState.putString(KEY_RESOLVED_ROUTE, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && !wentToBackground && !ignoreNextStart) {
            recordWarmAppOpen()
        }
    }

    private fun recordColdAppOpen() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                BellTimeApplication.instance.database.dailyUsageStatDao()
                    .incrementOpenCount(TimeUtils.getTodayIsoDate())
            }
        }
    }

    private fun recordWarmAppOpen() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                BellTimeApplication.instance.database.dailyUsageStatDao()
                    .incrementWarmOpenCount(TimeUtils.getTodayIsoDate())
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        incomingBackupJob?.cancel()
        incomingBackupJob = lifecycleScope.launch(Dispatchers.IO) {
            val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "BellTime Backup"
            val route = BtbBackupManager.cacheIncomingBackup(applicationContext, uri).fold(
                onSuccess = { cached -> BackupImportRoute(cached.cacheId, cached.displayName) },
                onFailure = { error ->
                    BackupImportRoute(
                        displayName = displayName,
                        errorMessage = error.message ?: "This file could not be opened as a BellTime backup."
                    )
                }
            )
            withContext(Dispatchers.Main) { incomingBackupRoute.value = route }
        }
    }

    companion object {
        private const val KEY_RESOLVED_ROUTE = "resolved_initial_route"
    }
}

