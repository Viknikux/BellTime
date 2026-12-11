package com.viknikux.belltime.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SupervisedUserCircle
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.viknikux.belltime.util.TimeUtils
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.viknikux.belltime.data.entity.ScheduleProfile
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.ui.components.BackupImportChoiceDialog
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.ui.theme.SYSTEM_ACCENT_COLOR
import com.viknikux.belltime.util.BackupImportTarget
import com.viknikux.belltime.util.BtbBackupManager
import com.viknikux.belltime.util.BackupExportOptions
import com.viknikux.belltime.util.ProfileRestartManager
import kotlinx.coroutines.launch

private val PresetAccentColors = listOf(
    "#6750A4", // Purple
    "#006A60", // Teal
    "#9A2500", // Terracotta
    "#3F51B5", // Indigo
    "#E91E63", // Pink
    "#2196F3"  // Blue
)

private val PresetWidgetBackgroundColors = listOf(
    "#20212A", "#2A2140", "#18353A", "#3C252A", "#243529", "#283749"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToDeveloperMode: () -> Unit = {},
    onNavigateToShiftRotation: () -> Unit = {},
    onSettingsPageChanged: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory()),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val developerClockState by DeveloperClock.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selectedSettingsPage by remember { mutableStateOf<String?>(null) }
    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var importingBackup by remember { mutableStateOf(false) }
    var showExportOptions by remember { mutableStateOf(false) }
    var selectedExportOptions by remember { mutableStateOf(BackupExportOptions()) }
    var exportOptionsDraft by remember { mutableStateOf(BackupExportOptions()) }
    var widgetHexDraft by remember(state.widgetBackgroundColor) {
        mutableStateOf(state.widgetBackgroundColor.takeUnless { it == "SYSTEM" }.orEmpty())
    }

    LaunchedEffect(selectedSettingsPage) {
        onSettingsPageChanged()
    }

    fun runBackupImport(uri: Uri, target: BackupImportTarget) {
        if (importingBackup) return
        importingBackup = true
        scope.launch {
            val res = BtbBackupManager.importBackup(context, uri, target)
            importingBackup = false
            pendingBackupUri = null
            res.fold(
                onSuccess = { imported ->
                    Toast.makeText(context, "Backup imported into ${imported.profileName}.", Toast.LENGTH_SHORT).show()
                    if (imported.createdNewProfile) {
                        GlanceUpdateReceiver.cancelAlarms(context)
                        LiveGlanceForegroundService.stop(context)
                        ProfileRestartManager.restart(context)
                    } else {
                        GlanceUpdateReceiver.enqueueUpdate(context)
                    }
                },
                onFailure = { error ->
                    Toast.makeText(context, "Import failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    fun requestBackupImport(uri: Uri) {
        scope.launch {
            val hasData = runCatching { BtbBackupManager.hasUserData() }.getOrElse { error ->
                Toast.makeText(context, "Could not check saved data: ${error.message}", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (hasData) pendingBackupUri = uri
            else runBackupImport(uri, BackupImportTarget.CURRENT_PROFILE)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BtbBackupManager.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = BtbBackupManager.exportBackup(context, uri, selectedExportOptions)
                if (res.isSuccess) {
                    Toast.makeText(context, "Backup (.btb) saved successfully!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Export failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            requestBackupImport(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkDndPermission(context)
    }

    Scaffold(
                modifier = modifier
    ) { innerPadding ->
        BackHandler(enabled = selectedSettingsPage != null) { selectedSettingsPage = null }
        AnimatedContent(
            targetState = selectedSettingsPage,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            transitionSpec = {
                if (state.disableAnimations) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val enteringDetail = initialState == null && targetState != null
                    val direction = if (enteringDetail) -1 else 1
                    (slideInHorizontally(tween(240)) { it * direction } + fadeIn(tween(160))) togetherWith
                        (slideOutHorizontally(tween(240)) { -it * direction } + fadeOut(tween(120)))
                }
            },
            label = "settings-pages"
        ) { page ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (page == null) {
                Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedSettingsPage = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to settings"
                        )
                    }
                    Text(
                        when (page) {
                            "BELL_SCHEDULE_AND_DAYS" -> "Bell Schedule and days"
                            "PERSONALISATION" -> "Personalisation"
                            "NOTIFICATION_WIDGET" -> "Notification and Widget behavior"
                            else -> "Settings"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (page == null) {
                // Schedule Profiles Manager Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SupervisedUserCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Schedule Profiles Manager",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = { showCreateProfileDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New", fontWeight = FontWeight.Bold)
                            }
                        }

                        Text(
                            text = "Create, rename, or switch between multiple timetable schedules instantly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.profiles.forEach { profile ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (profile.isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.switchProfile(profile.id) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(if (profile.isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (profile.isSelected) {
                                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary))
                                                }
                                            }
                                            Text(
                                                text = profile.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (profile.isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        if (state.profiles.size > 1) {
                                            IconButton(
                                                onClick = { viewModel.deleteProfile(profile) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "Delete profile",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (page == null) {
                SettingsDestinationCard(
                    title = "Bell Schedule and days",
                    description = "Set master bell times and choose active school days.",
                    icon = Icons.Rounded.Schedule,
                    onClick = { selectedSettingsPage = "BELL_SCHEDULE_AND_DAYS" }
                )
                SettingsDestinationCard(
                    title = "Personalisation",
                    description = "Theme, accent color, navigation bar style, blur, and haptics.",
                    icon = Icons.Rounded.Palette,
                    onClick = { selectedSettingsPage = "PERSONALISATION" }
                )
                SettingsDestinationCard(
                    title = "Notification and Widget behavior",
                    description = "Choose widget appearance and notification automation behavior.",
                    icon = Icons.Rounded.Widgets,
                    onClick = { selectedSettingsPage = "NOTIFICATION_WIDGET" }
                )
                SettingsDestinationCard(
                    title = "Shift Rotation Setup",
                    description = "Configure alternating shifts and their dates.",
                    icon = Icons.Rounded.Repeat,
                    onClick = onNavigateToShiftRotation
                )
            }

            if (page == "BELL_SCHEDULE_AND_DAYS") {
                // Master Bell Schedule Card (Shift 1 & Shift 2)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Master Bell Schedule (${state.activeProfileName})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Immutable slot timeframes for Shift 1 and Shift 2. All period slots dynamically resolve their start and end times from these slot definitions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.selectedMasterShift == 1,
                                onClick = { viewModel.setSelectedMasterShift(1) },
                                label = { Text("Shift 1") }
                            )
                            FilterChip(
                                selected = state.selectedMasterShift == 2,
                                onClick = { viewModel.setSelectedMasterShift(2) },
                                label = { Text("Shift 2") }
                            )
                        }

                        val shiftConfigs = state.periodConfigs.filter {
                            it.shiftType == state.selectedMasterShift || it.shiftType == 0
                        }.sortedBy { it.periodNumber }

                        if (shiftConfigs.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                shiftConfigs.forEach { cfg ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Period ${cfg.periodNumber}: ${TimeUtils.formatMinutesToTime(cfg.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(cfg.endTimeMinutes)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        IconButton(
                                            onClick = { viewModel.deletePeriodConfig(cfg) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete period config",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        var periodNumText by remember { mutableStateOf("1") }
                        var startTimeText by remember { mutableStateOf("08:00 AM") }
                        var endTimeText by remember { mutableStateOf("08:45 AM") }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = periodNumText,
                                onValueChange = { periodNumText = it },
                                label = { Text("Period #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = startTimeText,
                                onValueChange = { startTimeText = it },
                                label = { Text("Start Time") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = endTimeText,
                                onValueChange = { endTimeText = it },
                                label = { Text("End Time") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Button(
                            onClick = {
                                val pNum = periodNumText.toIntOrNull() ?: 1
                                val startMin = TimeUtils.parseTimeToMinutes(startTimeText)
                                val endMin = TimeUtils.parseTimeToMinutes(endTimeText)
                                viewModel.savePeriodConfig(pNum, state.selectedMasterShift, startMin, endMin)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Master Period Timeframe", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (page == "BELL_SCHEDULE_AND_DAYS") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("School Days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Choose which days use your regular school timetable.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").forEachIndexed { index, day ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(day, style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = index + 1 in state.activeSchoolDays, onCheckedChange = { viewModel.setSchoolDayEnabled(index + 1, it) })
                            }
                        }
                    }
                }

            }

            if (page == null) {
                // Backup & Restore (.btb) Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "BellTime Backup (.btb)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Text(
                            text = "Choose which parts of this profile to save in a portable .btb backup, or restore a backup.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportOptionsDraft = selectedExportOptions
                                    showExportOptions = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(imageVector = Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export .btb", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { importLauncher.launch("*/*") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(imageVector = Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import .btb", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (page == "PERSONALISATION") {
                NavigationBarSettingsCard(state = state, viewModel = viewModel)
                BlurAndGlassmorphismSettingsCard(state = state, viewModel = viewModel)

                // Visual Customization Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Visual Theme & Accent Color",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Accent Color Preset",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.accentColor.equals(SYSTEM_ACCENT_COLOR, ignoreCase = true),
                                onClick = { viewModel.setAccentColor(SYSTEM_ACCENT_COLOR) },
                                label = { Text("System accent") }
                            )
                            Text(
                                text = "Use your device's wallpaper colors when supported",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PresetAccentColors.forEach { hex ->
                                val parsedColor = parseHexColor(hex)
                                val isSelected = state.accentColor.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(parsedColor)
                                        .border(
                                            width = if (isSelected) 3.dp else 0.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setAccentColor(hex) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "App Display Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val modes = listOf(
                            "SYSTEM" to "System",
                            "LIGHT" to "Light",
                            "DARK" to "Dark",
                            "OLED" to "OLED Black",
                            "TIME_CYCLE" to "Time Cycle"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                modes.take(3).forEach { (key, label) ->
                                    FilterChip(
                                        selected = state.displayMode == key,
                                        onClick = { viewModel.setDisplayMode(key) },
                                        label = { Text(label) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                modes.drop(3).forEach { (key, label) ->
                                    FilterChip(
                                        selected = state.displayMode == key,
                                        onClick = { viewModel.setDisplayMode(key) },
                                        label = { Text(label) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Disable Animations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Turn off screen and navigation bar motion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = state.disableAnimations, onCheckedChange = viewModel::setDisableAnimations)
                    }
                }
            }

            if (page == "NOTIFICATION_WIDGET") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Reminder behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Send an alert at each reminder’s selected time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = state.reminderNotificationsEnabled, onCheckedChange = viewModel::setReminderNotificationsEnabled)
                        }
                        Text("Default alert timing for new reminders", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "At time", 5 to "5 min", 60 to "1 hour", 1_440 to "1 day").forEach { (minutes, label) ->
                                FilterChip(
                                    selected = state.defaultReminderLeadMinutes == minutes,
                                    onClick = { viewModel.setDefaultReminderLeadMinutes(minutes) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Widget Customization Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Glance Home Widget",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                GlanceUpdateReceiver.enqueueUpdate(context)
                                Toast.makeText(context, "Refreshing BellTime widget…", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Refresh widget")
                        }

                        Text("Widget background color", style = MaterialTheme.typography.bodyMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.widgetBackgroundColor == "SYSTEM",
                                onClick = { viewModel.setWidgetBackgroundColor("SYSTEM") },
                                label = { Text("System") }
                            )
                            PresetWidgetBackgroundColors.forEachIndexed { index, color ->
                                FilterChip(
                                    selected = state.widgetBackgroundColor.equals(color, ignoreCase = true),
                                    onClick = { viewModel.setWidgetBackgroundColor(color) },
                                    label = { Text("Color ${index + 1}") },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier.size(16.dp).clip(CircleShape)
                                                .background(parseHexColor(color))
                                        )
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = widgetHexDraft,
                                onValueChange = { widgetHexDraft = it.take(9) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Custom HEX") },
                                singleLine = true
                            )
                            OutlinedButton(
                                onClick = {
                                    val value = widgetHexDraft.trim()
                                    if (value.matches(Regex("#?(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))) {
                                        viewModel.setWidgetBackgroundColor(if (value.startsWith('#')) value else "#$value")
                                    }
                                }
                            ) { Text("Apply") }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Background Opacity",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "${(state.opacityWidget * 100).toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = state.opacityWidget,
                            onValueChange = { viewModel.setOpacityWidget(it, persist = false) },
                            onValueChangeFinished = viewModel::persistSettings,
                            valueRange = 0.2f..1.0f
                        )

                        Text(
                            text = "Off-Hours Display Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val offHoursModes = listOf(
                            "NOT_IN_SCHOOL" to "Not in School",
                            "SHOW_REMINDERS" to "Reminders",
                            "HIDDEN" to "Hidden / Minimal"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            offHoursModes.forEach { (key, label) ->
                                FilterChip(
                                    selected = state.offHoursWidgetMode == key,
                                    onClick = { viewModel.setOffHoursWidgetMode(key) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (page == "NOTIFICATION_WIDGET") {
                // DND & Sound Automation Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoNotDisturbOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "DND & Sound Automation",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Auto-toggle silent/DND mode when school starts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Switch(
                                checked = state.isDndAutoEnabled,
                                onCheckedChange = { viewModel.setDndAutoEnabled(it) }
                            )
                        }

                        if (state.isDndAutoEnabled) {
                            Text(
                                text = "Automation Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val dndModes = listOf(
                                "DND" to "DND Mode",
                                "SILENT" to "Silent",
                                "VIBRATE" to "Vibrate Only"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                dndModes.forEach { (key, label) ->
                                    FilterChip(
                                        selected = state.dndMode == key,
                                        onClick = { viewModel.setDndMode(key) },
                                        label = { Text(label) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Text(
                                text = "End of School Restore Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val restoreModes = listOf(
                                "RESTORE_PREVIOUS" to "Restore Previous",
                                "NORMAL" to "Preset Normal Profile"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                restoreModes.forEach { (key, label) ->
                                    FilterChip(
                                        selected = state.dndRestoreMode == key,
                                        onClick = { viewModel.setDndRestoreMode(key) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (state.dndMode == "DND" && !state.hasDndPermission) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Permission Required",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Text(
                                                text = "Grant Notification Policy Access for automatic DND toggling.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                                context.startActivity(intent)
                                            }
                                        ) {
                                            Text("Grant", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (page == null) {
                OutlinedButton(onClick = onNavigateToAbout, modifier = Modifier.fillMaxWidth()) {
                    Text("About BellTime")
                }
                if (developerClockState.developerModeUnlocked) {
                    OutlinedButton(onClick = onNavigateToDeveloperMode, modifier = Modifier.fillMaxWidth()) {
                        Text("Developer Mode")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        }
    }

    if (state.isSwitchingProfile) {
        Dialog(onDismissRequest = {}) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Switching profile…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showCreateProfileDialog) {
        CreateProfileDialog(
            onDismiss = { showCreateProfileDialog = false },
            onCreate = { name ->
                showCreateProfileDialog = false
                viewModel.createProfile(name)
            }
        )
    }

    pendingBackupUri?.let { uri ->
        BackupImportChoiceDialog(
            onOverwrite = { runBackupImport(uri, BackupImportTarget.CURRENT_PROFILE) },
            onAddAsNewProfile = { runBackupImport(uri, BackupImportTarget.NEW_PROFILE) },
            onCancel = { pendingBackupUri = null },
            isBusy = importingBackup
        )
    }

    if (showExportOptions) {
        AlertDialog(
            onDismissRequest = { showExportOptions = false },
            title = { Text("Choose backup contents") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BackupOptionToggle("Shift", exportOptionsDraft.includeShift) {
                        exportOptionsDraft = exportOptionsDraft.copy(includeShift = it)
                    }
                    BackupOptionToggle("Schedule", exportOptionsDraft.includeSchedule) {
                        exportOptionsDraft = exportOptionsDraft.copy(includeSchedule = it)
                    }
                    BackupOptionToggle("Personal data", exportOptionsDraft.includePersonalData) {
                        exportOptionsDraft = exportOptionsDraft.copy(includePersonalData = it)
                    }
                    BackupOptionToggle("Settings & Developer Mode", exportOptionsDraft.includeSettings) {
                        exportOptionsDraft = exportOptionsDraft.copy(includeSettings = it)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (!exportOptionsDraft.hasAnySelection) {
                        Toast.makeText(context, "Select at least one section to export.", Toast.LENGTH_SHORT).show()
                    } else {
                        selectedExportOptions = exportOptionsDraft
                        showExportOptions = false
                        exportLauncher.launch(BtbBackupManager.suggestedFileName(state.activeProfileName))
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showExportOptions = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun NavigationBarSettingsCard(state: SettingsUiState, viewModel: SettingsViewModel) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Navigation Bar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Set floating or docked style, transparency or live blur of the screen behind it, and haptics.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.navigationBarMode == "FLOATING",
                    onClick = { viewModel.setNavigationBarMode("FLOATING") },
                    label = { Text("Floating pill") }
                )
                FilterChip(
                    selected = state.navigationBarMode == "DOCKED",
                    onClick = { viewModel.setNavigationBarMode("DOCKED") },
                    label = { Text("Docked") }
                )
            }
            Text("Bar appearance", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("TRANSPARENT" to "Transparent", "OPAQUE" to "Opaque", "BLUR" to "Live blur").forEach { (value, label) ->
                    FilterChip(
                        selected = state.navigationBarAppearance == value,
                        onClick = { viewModel.setNavigationBarAppearance(value) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text("Floating Pill Style Preset", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("FLOATING" to "Floating", "ROUNDED" to "Rounded", "COMPACT" to "Compact").forEach { (value, label) ->
                    FilterChip(
                        selected = state.pillStyle == value,
                        onClick = { viewModel.setPillStyle(value) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Floating Pill Backdrop Blur", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Apply live blur effect under the floating navigation bar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.isPillBlurEnabled, onCheckedChange = viewModel::setPillBlurEnabled)
            }
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Floating Pill Translucency & Opacity", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${(state.pillOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = state.pillOpacity,
                    onValueChange = { viewModel.setPillOpacity(it, false) },
                    onValueChangeFinished = { viewModel.persistSettings() },
                    valueRange = 0.2f..1.0f
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Navigation haptics", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Pulse when selecting or dragging between tabs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.navigationBarHaptics, onCheckedChange = viewModel::setNavigationBarHaptics)
            }
        }
    }
}

@Composable
private fun BlurAndGlassmorphismSettingsCard(state: SettingsUiState, viewModel: SettingsViewModel) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BlurOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Gaussian Blur & Glassmorphism",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Customize backdrop blur intensity and glassmorphism visual effects across the app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Gaussian Blur Effects", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Enable screen background blur behind translucent elements.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.isGaussianBlurEnabled, onCheckedChange = viewModel::setGaussianBlurEnabled)
            }

            if (state.isGaussianBlurEnabled) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Blur Radius", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${state.blurRadius.toInt()} dp",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = state.blurRadius,
                        onValueChange = { viewModel.setBlurRadius(it, false) },
                        onValueChangeFinished = { viewModel.persistSettings() },
                        valueRange = 4f..48f,
                        steps = 21
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Glassmorphism Effects", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Apply frosted glass sheen and highlighted translucent borders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.isGlassmorphismEnabled, onCheckedChange = viewModel::setGlassmorphismEnabled)
            }
        }
    }
}

@Composable
private fun BackupOptionToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateProfileDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var profileName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Schedule Profile") },
        text = {
            OutlinedTextField(
                value = profileName,
                onValueChange = { profileName = it },
                label = { Text("Profile Name (e.g. Exam Schedule)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = {
            Button(
                onClick = { if (profileName.isNotBlank()) onCreate(profileName) }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.replace("#", "")
        val colorInt = if (clean.length == 6) {
            ("FF" + clean).toLong(16).toInt()
        } else {
            clean.toLong(16).toInt()
        }
        Color(colorInt)
    } catch (e: Exception) {
        Color(0xFF6750A4)
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    BellTimeTheme {
        SettingsScreen()
    }
}

@Composable
private fun SettingsDestinationCard(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
