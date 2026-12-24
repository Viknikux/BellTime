package com.viknikux.belltime.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.viknikux.belltime.ui.navigation.liquid.LiquidGlassSupport
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.abs
import androidx.compose.ui.geometry.Offset
import com.viknikux.belltime.BellTimeApplication
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import com.viknikux.belltime.ui.dashboard.DashboardScreen
import com.viknikux.belltime.ui.dashboard.DashboardViewModel
import com.viknikux.belltime.ui.backup.BackupImportScreen
import com.viknikux.belltime.ui.components.BackupImportChoiceDialog
import com.viknikux.belltime.ui.focus.FocusTimerScreen
import com.viknikux.belltime.ui.focus.FocusTimerViewModel
import com.viknikux.belltime.ui.onboarding.OnboardingScreen
import com.viknikux.belltime.ui.onboarding.OnboardingFlowScreen
import com.viknikux.belltime.ui.onboarding.OnboardingViewModel
import com.viknikux.belltime.ui.quickshift.QuickShiftScreen
import com.viknikux.belltime.ui.quickshift.QuickShiftViewModel
import com.viknikux.belltime.ui.settings.SettingsScreen
import com.viknikux.belltime.ui.settings.NavigationBarSettingsScreen
import com.viknikux.belltime.ui.settings.AcademicSettingsScreen
import com.viknikux.belltime.ui.settings.SettingsViewModel
import com.viknikux.belltime.ui.settings.AboutScreen
import com.viknikux.belltime.ui.settings.DeveloperModeScreen
import com.viknikux.belltime.ui.shiftrotation.ShiftRotationScreen
import com.viknikux.belltime.ui.shiftrotation.ShiftRotationViewModel
import com.viknikux.belltime.ui.timetable.TimetableScreen
import com.viknikux.belltime.ui.timetable.TimetableEditorScreen
import com.viknikux.belltime.ui.study.StudyScreen
import com.viknikux.belltime.ui.timetable.TimetableViewModel
import com.viknikux.belltime.service.FocusTimerService
import com.viknikux.belltime.util.BtbBackupManager
import com.viknikux.belltime.util.BackupImportTarget
import com.viknikux.belltime.util.ProfileRestartManager
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.data.entity.AppSettings


private fun toNavKey(key: Any?): NavKey {
    return when (key) {
        is NavKey -> key
        is String -> when (key.lowercase()) {
            "dashboard", "glance", "dashboardroute" -> DashboardRoute
            "timetable", "schedule", "timetableroute" -> TimetableRoute
            "quickshift", "quick_shift", "quickshiftroute" -> QuickShiftRoute
            "shiftrotation", "rotation", "shiftrotationroute" -> ShiftRotationRoute
            "settings", "settingsroute" -> SettingsRoute
            "navigationbarsettings", "navigation_bar_settings", "navbarsettings" -> NavigationBarSettingsRoute
            "academicsettings", "academic_settings", "academicsettingsroute" -> AcademicSettingsRoute
            "about", "aboutroute" -> AboutRoute
            "developermode", "developermoderoute" -> DeveloperModeRoute
            "focus", "focustimer", "focustimerroute" -> FocusTimerRoute()
            "study", "studyroute" -> StudyRoute()
            "onboarding", "onboardingroute" -> OnboardingRoute
            else -> DashboardRoute
        }
        else -> {
            val str = key?.toString()?.lowercase() ?: ""
            when {
                str.contains("timetable") -> TimetableRoute
                str.contains("quickshift") -> QuickShiftRoute
                str.contains("shiftrotation") -> ShiftRotationRoute
                str.contains("navigationbarsettings") || str.contains("navbarsettings") -> NavigationBarSettingsRoute
                str.contains("academic") -> AcademicSettingsRoute
                str.contains("settings") -> SettingsRoute
                str.contains("about") -> AboutRoute
                str.contains("developer") -> DeveloperModeRoute
                str.contains("focus") -> FocusTimerRoute()
                str.contains("study") -> StudyRoute()
                str.contains("onboarding") -> OnboardingRoute
                else -> DashboardRoute
            }
        }
    }
}

private fun getRouteIndex(key: Any?): Int {
    return when (toNavKey(key)) {
        is DashboardRoute -> 0
        is TimetableRoute -> 1
        is QuickShiftRoute -> 2
        is StudyRoute -> 3
        is FocusTimerRoute -> 3
        is SettingsRoute -> 4
        is NavigationBarSettingsRoute -> 40
        is AboutRoute -> 41
        is DeveloperModeRoute -> 42
        is AcademicSettingsRoute -> 43
        is ShiftRotationRoute -> 44
        is OnboardingRoute -> 6
        is BackupImportRoute -> 7
        else -> 0
    }
}

internal fun routeMovesForward(initialKey: Any?, targetKey: Any?): Boolean =
    getRouteIndex(targetKey) >= getRouteIndex(initialKey)

@Composable
fun BellTimeNavHost(
    modifier: Modifier = Modifier,
    initialRoute: String? = null,
    incomingBackupRoute: BackupImportRoute? = null,
    onIncomingBackupRouteConsumed: () -> Unit = {}
) {
    val backStack = rememberNavBackStack(toNavKey(initialRoute))
    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    var wasOnboarding by remember { mutableStateOf(false) }
    LaunchedEffect(incomingBackupRoute) {
        incomingBackupRoute?.let { route ->
            if (backStack.lastOrNull() != route) backStack.add(route)
            onIncomingBackupRouteConsumed()
        }
    }
    val appSettings by BellTimeApplication.instance.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val rawCurrentKey = backStack.lastOrNull() ?: DashboardRoute
    val currentKey = toNavKey(rawCurrentKey)
    LaunchedEffect(currentKey) {
        val isOnboarding = currentKey is OnboardingRoute
        if (wasOnboarding && !isOnboarding && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        wasOnboarding = isOnboarding
    }

    val bottomNavItems = remember {
        listOf(
            BottomNavItem(DashboardRoute, "Glance", Icons.Rounded.Home),
            BottomNavItem(TimetableRoute, "Timetable", Icons.Rounded.CalendarMonth),
            BottomNavItem(QuickShiftRoute, "QuickShift", Icons.Rounded.ElectricBolt),
            BottomNavItem(StudyRoute(), "Study", Icons.Rounded.Timer),
            BottomNavItem(SettingsRoute, "Settings", Icons.Rounded.Settings)
        )
    }

    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory())
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    val dashboardViewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.factory())
    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val isQuickShiftActive = dashboardState.quickShiftActive != null

    val density = LocalDensity.current
    val navBarHeightPx = with(density) { 100.dp.toPx() }
    val isDocked = settingsState.navigationBarMode == "DOCKED"
    val disableAnimations = settingsState.disableAnimations
    val disableNavBarAutohide = settingsState.disableNavBarAutohide
    // Blur is only attached to the bar when selected. Enable the legacy renderer too so the
    // explicit blur option remains a real backdrop blur on older supported Android versions.
    val hazeState = rememberHazeState(blurEnabled = true)
    val useLiquidBackdropLayer = !isDocked &&
        settingsState.navigationBarAppearance.equals("LIQUID_GLASS", ignoreCase = true) &&
        LiquidGlassSupport.isRuntimeShaderSupported
    val backdropLayer: GraphicsLayer? = if (useLiquidBackdropLayer) rememberGraphicsLayer() else null
    val dockContentClearance = if (isDocked && currentKey !is OnboardingRoute) {
        with(density) { DOCKED_NAV_BAR_HEIGHT_DP.dp + WindowInsets.navigationBars.getBottom(this).toDp() }
    } else {
        0.dp
    }
    var navBarOffset by remember { mutableFloatStateOf(0f) }
    var scrollDistancePx by remember { mutableFloatStateOf(0f) }
    var scrollDirection by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentKey, isDocked, disableNavBarAutohide) {
        // Start each destination with the floating bar fully visible, including on back navigation.
        navBarOffset = 0f
    }

    val nestedScrollConnection = remember(isDocked, navBarHeightPx, disableAnimations, disableNavBarAutohide) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isDocked || disableNavBarAutohide) {
                    navBarOffset = 0f
                    scrollDistancePx = 0f
                    return Offset.Zero
                }
                if (disableAnimations) {
                    val thresholdPx = with(density) { 28.dp.toPx() }
                    val direction = available.y.compareTo(0f)
                    if (direction != 0) {
                        if (direction != scrollDirection) scrollDistancePx = 0f
                        scrollDirection = direction
                        scrollDistancePx += kotlin.math.abs(available.y)
                        if (scrollDistancePx >= thresholdPx) {
                            navBarOffset = if (direction < 0) -navBarHeightPx else 0f
                            scrollDistancePx = 0f
                        }
                    }
                } else {
                    navBarOffset = (navBarOffset + available.y * 1.2f).coerceIn(-navBarHeightPx, 0f)
                }
                return Offset.Zero
            }
        }
    }

    val animatedNavBarOffset by animateFloatAsState(
        targetValue = if (isDocked || disableNavBarAutohide) 0f else navBarOffset,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "navBarOffset"
    )
    val navBarDisplayOffset = if (appSettings?.disableAnimations == true) {
        if (isDocked || disableNavBarAutohide) 0f else navBarOffset
    } else {
        animatedNavBarOffset
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
    ) {
        // NavDisplay renders edge-to-edge behind and beneath the floating pill with directional sliding transitions
        androidx.compose.runtime.CompositionLocalProvider(
            LocalBottomNavScrollPadding provides if (isDocked || disableNavBarAutohide) 120.dp else 24.dp
        ) {
        NavDisplay(
            backStack = backStack,
            onBack = {
                if (backStack.size > 1) {
                    backStack.removeLastOrNull()
                }
            },
            transitionSpec = {
                if (appSettings?.disableAnimations == true) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val movingForward = routeMovesForward(initialState.key, targetState.key)

                    val enterX = if (movingForward) { fullWidth: Int -> fullWidth } else { fullWidth: Int -> -fullWidth }
                    val exitX = if (movingForward) { fullWidth: Int -> -fullWidth } else { fullWidth: Int -> fullWidth }

                    slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        initialOffsetX = enterX
                    ) + fadeIn(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
                    ) togetherWith slideOutHorizontally(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        targetOffsetX = exitX
                    ) + fadeOut(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
                    )
                }
            },
            popTransitionSpec = {
                if (appSettings?.disableAnimations == true) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    // Direction follows tab order for both push and pop. A Study -> QuickShift
                    // transition is the exact inverse of QuickShift -> Study.
                    val movingForward = routeMovesForward(initialState.key, targetState.key)
                    val enterX = if (movingForward) { fullWidth: Int -> fullWidth } else { fullWidth: Int -> -fullWidth }
                    val exitX = if (movingForward) { fullWidth: Int -> -fullWidth } else { fullWidth: Int -> fullWidth }

                    slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        initialOffsetX = enterX
                    ) + fadeIn(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
                    ) togetherWith slideOutHorizontally(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        targetOffsetX = exitX
                    ) + fadeOut(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
                    )
                }
            },
            entryProvider = { rawKey ->
                val key = toNavKey(rawKey)
                when (key) {
                    is DashboardRoute -> NavEntry(rawKey) {
                        DashboardScreen(
                            state = dashboardState,
                            onNavigateToQuickShift = { backStack.add(QuickShiftRoute) },
                            onNavigateToOnboarding = { backStack.add(OnboardingRoute) },
                            onToggleReminderCompletion = { reminder -> dashboardViewModel.toggleReminderCompletion(reminder) },
                            onClearQuickShift = { dashboardViewModel.clearTodayQuickShift() },
                            onStartReminderFocus = { reminder -> backStack.add(FocusTimerRoute(reminder.id)) },
                            onNavigateToFocus = { backStack.add(FocusTimerRoute()) },
                            onFocusAction = { action -> FocusTimerService.dispatch(BellTimeApplication.instance, action) }
                        )
                    }

                    is TimetableRoute -> NavEntry(key) {
                        val timetableViewModel: TimetableViewModel = viewModel(factory = TimetableViewModel.factory())
                        TimetableEditorScreen(viewModel = timetableViewModel)
                    }

                    is QuickShiftRoute -> NavEntry(key) {
                        val quickShiftViewModel: QuickShiftViewModel = viewModel(factory = QuickShiftViewModel.factory())
                        val state by quickShiftViewModel.uiState.collectAsStateWithLifecycle()
                        QuickShiftScreen(
                            state = state,
                            onQuickShiftMinutesChanged = quickShiftViewModel::setQuickShiftMinutes,
                            onQuickShiftMinutesPreview = quickShiftViewModel::previewQuickShiftMinutes,
                            onMovePeriodUp = quickShiftViewModel::movePeriodUp,
                            onMovePeriodDown = quickShiftViewModel::movePeriodDown,
                            onRemovePeriod = quickShiftViewModel::removePeriod,
                            onAddTempPeriod = quickShiftViewModel::addTempPeriodForToday,
                            onUpdatePeriodClassroom = quickShiftViewModel::updatePeriodClassroom,
                            onResetQuickShift = quickShiftViewModel::resetTodayQuickShift,
                            onSelectDate = quickShiftViewModel::selectDate,
                            onResetToToday = quickShiftViewModel::resetToToday,
                            onDeleteScheduled = quickShiftViewModel::deleteScheduledQuickShift,
                            onNavigateBack = { backStack.removeLastOrNull() }
                        )
                    }

                    is OnboardingRoute -> NavEntry(key) {
                        val onboardingViewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.factory())
                        val state by onboardingViewModel.uiState.collectAsStateWithLifecycle()
                        val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory())
                        val rotationViewModel: ShiftRotationViewModel = viewModel(factory = ShiftRotationViewModel.factory())
                        val rotationState by rotationViewModel.uiState.collectAsStateWithLifecycle()
                        val onboardingScope = rememberCoroutineScope()
                        var pendingOnboardingBackupUri by remember { mutableStateOf<Uri?>(null) }
                        var importingOnboardingBackup by remember { mutableStateOf(false) }
                        val exitOnboarding: () -> Unit = {
                            onboardingScope.launch {
                                settingsViewModel.persistCurrentSettings()
                                rotationViewModel.persistCurrentRotation()
                                val app = BellTimeApplication.instance
                                val saved = app.settingsRepository.getSettingsSync() ?: AppSettings()
                                app.settingsRepository.saveSettings(saved.copy(onboardingCompleted = true))
                                backStack.clear()
                                backStack.add(DashboardRoute)
                            }
                            Unit
                        }
                        fun importOnboardingBackup(uri: Uri, target: BackupImportTarget) {
                            if (importingOnboardingBackup) return
                            importingOnboardingBackup = true
                            onboardingScope.launch {
                                val result = BtbBackupManager.importBackup(context, uri, target)
                                importingOnboardingBackup = false
                                pendingOnboardingBackupUri = null
                                result.fold(
                                    onSuccess = { imported ->
                                        Toast.makeText(context, "Backup imported into ${imported.profileName}.", Toast.LENGTH_SHORT).show()
                                        if (imported.createdNewProfile) {
                                            GlanceUpdateReceiver.cancelAlarms(context)
                                            LiveGlanceForegroundService.stop(context)
                                            ProfileRestartManager.restart(context)
                                        } else {
                                            GlanceUpdateReceiver.enqueueUpdate(context)
                                            exitOnboarding()
                                        }
                                    },
                                    onFailure = { error ->
                                        Toast.makeText(context, "Import failed: ${error.message}", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        }
                        fun requestOnboardingBackupImport(uri: Uri) {
                            onboardingScope.launch {
                                val hasData = runCatching { BtbBackupManager.hasUserData() }.getOrElse { error ->
                                    Toast.makeText(context, "Could not check saved data: ${error.message}", Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                                if (hasData) pendingOnboardingBackupUri = uri
                                else importOnboardingBackup(uri, BackupImportTarget.CURRENT_PROFILE)
                            }
                        }
                        val onboardingBackupPicker = rememberLauncherForActivityResult(
                            ActivityResultContracts.GetContent()
                        ) { uri -> if (uri != null) requestOnboardingBackupImport(uri) }
                        val timetableViewModel: TimetableViewModel = viewModel(factory = TimetableViewModel.factory())
                        OnboardingFlowScreen(
                            hasConfiguredTimetable = state.existingScheduleItems.isNotEmpty(),
                            hasBellSchedule = state.masterPeriodConfigs.isNotEmpty(),
                            aiImportContent = {
                                OnboardingScreen(
                                    state = state,
                                    onTabSelected = onboardingViewModel::setSelectedTab,
                                    onJsonInputChanged = onboardingViewModel::setJsonInput,
                                    onLoadSampleJson = onboardingViewModel::loadSampleJson,
                                    onImportJsonSchedule = onboardingViewModel::importJsonSchedule,
                                    onDismissImportDialog = onboardingViewModel::dismissImportDialog,
                                    onDismissShiftWarning = onboardingViewModel::dismissShiftWarning,
                                    onMasterBellShiftChanged = onboardingViewModel::setMasterBellShift,
                                    onMasterPeriodNumberChanged = onboardingViewModel::updateNewMasterPeriodNumber,
                                    onMasterStartTimeChanged = onboardingViewModel::updateNewMasterStartTime,
                                    onMasterEndTimeChanged = onboardingViewModel::updateNewMasterEndTime,
                                    onSaveMasterPeriodConfig = onboardingViewModel::saveMasterPeriodConfig,
                                    onDeleteMasterPeriodConfig = onboardingViewModel::deleteMasterPeriodConfig,
                                    onSubjectNameChanged = onboardingViewModel::updateNewSubjectName,
                                    onSubjectColorChanged = onboardingViewModel::updateNewSubjectColorHex,
                                    onSubjectClassroomChanged = onboardingViewModel::updateNewSubjectClassroom,
                                    onSubjectTeacherChanged = onboardingViewModel::updateNewSubjectTeacher,
                                    onSubjectNoteChanged = onboardingViewModel::updateNewSubjectNote,
                                    onAddSubject = onboardingViewModel::addSubjectManual,
                                    onDeleteSubject = onboardingViewModel::deleteSubjectManual,
                                    onSlotDayChanged = onboardingViewModel::updateNewSlotDayOfWeek,
                                    onSlotSubjectIdChanged = onboardingViewModel::updateNewSlotSubjectId,
                                    onSlotStartTimeChanged = onboardingViewModel::updateNewSlotStartTime,
                                    onSlotEndTimeChanged = onboardingViewModel::updateNewSlotEndTime,
                                    onSlotPeriodIndexChanged = onboardingViewModel::updateNewSlotPeriodIndex,
                                    onSlotShiftTypeChanged = onboardingViewModel::updateNewSlotShiftType,
                                    onAddSlot = onboardingViewModel::addScheduleSlotManual,
                                    onDeleteSlot = onboardingViewModel::deleteScheduleSlotManual,
                                    onNavigateBack = exitOnboarding,
                                    embedded = true,
                                    fixedTab = 0,
                                    showBackupImportButton = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            timetableSetupContent = {
                                TimetableEditorScreen(
                                    viewModel = timetableViewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            bellScheduleContent = { onBack ->
                                SettingsScreen(
                                    onNavigateBack = onBack,
                                    initialPage = "BELL_SCHEDULE_AND_DAYS",
                                    singlePageMode = true,
                                    viewModel = settingsViewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            shiftRotationContent = { _ ->
                                ShiftRotationScreen(
                                    state = rotationState,
                                    modifier = Modifier.fillMaxSize(),
                                    embedded = true,
                                    onRotationTypeChanged = rotationViewModel::setRotationType,
                                    onCurrentShiftChanged = rotationViewModel::setCurrentShift,
                                    onShiftStartDateChanged = rotationViewModel::setShiftStartDate,
                                    onShiftEndDateChanged = rotationViewModel::setShiftEndDate
                                )
                            },
                            holidaysBreaksContent = { onBack ->
                                AcademicSettingsScreen(
                                    onNavigateBack = onBack,
                                    viewModel = settingsViewModel,
                                    showHeader = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            personalisationContent = { onBack ->
                                SettingsScreen(
                                    onNavigateBack = onBack,
                                    initialPage = "PERSONALISATION",
                                    singlePageMode = true,
                                    viewModel = settingsViewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            onChooseBackupImport = { onboardingBackupPicker.launch("*/*") },
                            onSkip = exitOnboarding,
                            onFinish = exitOnboarding
                        )
                        pendingOnboardingBackupUri?.let { uri ->
                            BackupImportChoiceDialog(
                                onOverwrite = { importOnboardingBackup(uri, BackupImportTarget.CURRENT_PROFILE) },
                                onAddAsNewProfile = { importOnboardingBackup(uri, BackupImportTarget.NEW_PROFILE) },
                                onCancel = { pendingOnboardingBackupUri = null },
                                isBusy = importingOnboardingBackup
                            )
                        }
                    }

                    is ShiftRotationRoute -> NavEntry(key) {
                        val shiftRotationViewModel: ShiftRotationViewModel = viewModel(factory = ShiftRotationViewModel.factory())
                        val state by shiftRotationViewModel.uiState.collectAsStateWithLifecycle()
                        ShiftRotationScreen(
                            state = state,
                            onRotationTypeChanged = shiftRotationViewModel::setRotationType,
                            onCurrentShiftChanged = shiftRotationViewModel::setCurrentShift,
                            onShiftStartDateChanged = shiftRotationViewModel::setShiftStartDate,
                            onShiftEndDateChanged = shiftRotationViewModel::setShiftEndDate,
                            onNavigateBack = { backStack.removeLastOrNull() }
                        )
                    }

                    is SettingsRoute -> NavEntry(key) {
                        SettingsScreen(
                            onNavigateBack = { backStack.removeLastOrNull() },
                            onNavigateToAbout = { backStack.add(AboutRoute) },
                            onNavigateToDeveloperMode = { backStack.add(DeveloperModeRoute) },
                            onNavigateToShiftRotation = { backStack.add(ShiftRotationRoute) },
                            onNavigateToAcademicSettings = { backStack.add(AcademicSettingsRoute) },
                            onSettingsPageChanged = { navBarOffset = 0f }
                        )
                    }

                    is NavigationBarSettingsRoute -> NavEntry(key) {
                        NavigationBarSettingsScreen(
                            viewModel = settingsViewModel,
                            onNavigateBack = { backStack.removeLastOrNull() }
                        )
                    }

                    is AcademicSettingsRoute -> NavEntry(key) {
                        AcademicSettingsScreen(
                            onNavigateBack = { backStack.removeLastOrNull() },
                            viewModel = settingsViewModel
                        )
                    }

                    is AboutRoute -> NavEntry(key) {
                        AboutScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onOpenDeveloperMode = { backStack.add(DeveloperModeRoute) }
                        )
                    }

                    is DeveloperModeRoute -> NavEntry(key) {
                        DeveloperModeScreen(onBack = { backStack.removeLastOrNull() })
                    }

                    is FocusTimerRoute -> NavEntry(key) {
                        val focusTimerViewModel: FocusTimerViewModel = viewModel(factory = FocusTimerViewModel.factory())
                        FocusTimerScreen(
                            initialReminderId = key.reminderId,
                            onBack = { backStack.removeLastOrNull() },
                            viewModel = focusTimerViewModel
                        )
                    }

                    is StudyRoute -> NavEntry(key) {
                        StudyScreen(
                            initialReminderId = key.initialReminderId,
                            onStartReminderFocus = { reminderId -> backStack.add(FocusTimerRoute(reminderId)) },
                            onSectionChanged = { navBarOffset = 0f }
                        )
                    }

                    is BackupImportRoute -> NavEntry(key) {
                        BackupImportScreen(
                            route = key,
                            onClose = {
                                BtbBackupManager.deleteCachedIncomingBackup(context, key.cacheId)
                                if (backStack.lastOrNull() == key && backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                }
                            }
                        )
                    }

                    else -> error("Unknown navigation key: $key")
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = dockContentClearance)
                .then(
                    if (backdropLayer != null) {
                        Modifier.drawWithContent {
                            backdropLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(backdropLayer)
                        }
                    } else Modifier
                )
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
        )
        }

        // Floating pill navigation bar
        if (currentKey !is OnboardingRoute) {
            FloatingPillNavigationBar(
                bottomNavItems = bottomNavItems,
                currentKey = currentKey,
                animatedNavBarOffset = navBarDisplayOffset,
                onTabSelected = { targetRoute: NavKey ->
                    if (targetRoute == currentKey) return@FloatingPillNavigationBar
                    val isRootTabStack = backStack.size == 2 &&
                        backStack.firstOrNull() == DashboardRoute &&
                        bottomNavItems.any { it.route == backStack.lastOrNull() }
                    if (isRootTabStack) {
                        backStack[1] = targetRoute
                    } else {
                        backStack.clear()
                        backStack.add(DashboardRoute)
                        if (targetRoute != DashboardRoute) backStack.add(targetRoute)
                    }
                },
                isDocked = isDocked,
                isQuickShiftActive = isQuickShiftActive,
                disableAnimations = settingsState.disableAnimations,
                appearance = settingsState.navigationBarAppearance,
                hapticsEnabled = settingsState.navigationBarHaptics,
                hapticStrength = settingsState.hapticStrength,
                pillOpacity = settingsState.pillOpacity,
                isPillBlurEnabled = settingsState.isPillBlurEnabled,
                pillStyle = settingsState.pillStyle,
                navBarBackgroundColor = settingsState.navBarBackgroundColor,
                navBarHighlighterColor = settingsState.navBarHighlighterColor,
                navBarHighlighterOpacity = settingsState.navBarHighlighterOpacity,
                isNavBarHighlighterBlurEnabled = settingsState.isNavBarHighlighterBlurEnabled,
                blurRadius = settingsState.blurRadius,
                hazeState = hazeState,
                backdropLayer = backdropLayer,
                liquidGlassDistortionStrength = settingsState.liquidGlassDistortionStrength,
                glassReflectionStrength = settingsState.glassReflectionStrength,
                glassReflectionSensitivity = settingsState.glassReflectionSensitivity,
                liquidGlassBounciness = settingsState.liquidGlassBounciness,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
