package com.viknikux.belltime.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.ui.components.BackupImportChoiceDialog
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.AiScheduleParser
import com.viknikux.belltime.util.BackupImportTarget
import com.viknikux.belltime.util.BtbBackupManager
import com.viknikux.belltime.util.ProfileRestartManager
import com.viknikux.belltime.util.TimeUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    state: OnboardingUiState = OnboardingUiState(),
    onTabSelected: (Int) -> Unit = {},
    onJsonInputChanged: (String) -> Unit = {},
    onLoadSampleJson: () -> Unit = {},
    onImportJsonSchedule: (() -> Unit) -> Unit = {},
    onDismissImportDialog: () -> Unit = {},
    onDismissShiftWarning: () -> Unit = {},

    onMasterBellShiftChanged: (Int) -> Unit = {},
    onMasterPeriodNumberChanged: (Int) -> Unit = {},
    onMasterStartTimeChanged: (String) -> Unit = {},
    onMasterEndTimeChanged: (String) -> Unit = {},
    onSaveMasterPeriodConfig: () -> Unit = {},
    onDeleteMasterPeriodConfig: (PeriodConfig) -> Unit = {},

    onSubjectNameChanged: (String) -> Unit = {},
    onSubjectColorChanged: (String) -> Unit = {},
    onSubjectClassroomChanged: (String) -> Unit = {},
    onSubjectTeacherChanged: (String) -> Unit = {},
    onSubjectNoteChanged: (String) -> Unit = {},
    onAddSubject: () -> Unit = {},
    onDeleteSubject: (Long) -> Unit = {},

    onSlotDayChanged: (Int) -> Unit = {},
    onSlotSubjectIdChanged: (Long) -> Unit = {},
    onSlotStartTimeChanged: (String) -> Unit = {},
    onSlotEndTimeChanged: (String) -> Unit = {},
    onSlotPeriodIndexChanged: (Int) -> Unit = {},
    onSlotShiftTypeChanged: (Int) -> Unit = {},
    onAddSlot: () -> Unit = {},
    onDeleteSlot: (Long) -> Unit = {},

    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    fixedTab: Int? = null,
    showBackupImportButton: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val activeTab = fixedTab ?: state.selectedTab
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var importingBackup by remember { mutableStateOf(false) }
    val daysOfWeek = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val colorOptions = listOf("#4CAF50", "#2196F3", "#9C27B0", "#FF9800", "#E91E63", "#009688", "#3F51B5", "#FF5722")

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

    val btbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            requestBackupImport(uri)
        }
    }

    var pendingBackAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingBackAction?.invoke()
        pendingBackAction = null
    }

    val requestNotificationPermissionAndBack: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingBackAction = onNavigateBack
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onNavigateBack()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!embedded) TextButton(onClick = requestNotificationPermissionAndBack) { Text("Back") }
            if (fixedTab == null) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (embedded) 0.dp else 16.dp, vertical = 8.dp)
                ) {
                    listOf("AI Import", "Manual", "Backup").forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = activeTab == index,
                            onClick = { onTabSelected(index) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                            icon = {}
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (activeTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = if (embedded) 0.dp else 16.dp, top = 4.dp, end = if (embedded) 0.dp else 16.dp, bottom = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (activeTab == 2) {
                    // --- TAB 2: BTB BACKUP IMPORT ---
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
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
                                    text = "Restore BellTime Backup (.btb)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Text(
                                text = "Select a previously exported .btb backup file to instantly restore all subjects, schedule slots, shift rotation rules, and app preferences.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )

                            Button(
                                onClick = { btbLauncher.launch("*/*") },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Import .btb File", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (activeTab == 0) {
                    // --- TAB 0: AI JSON IMPORT ---
                    val missingShiftMessage = remember(state.existingScheduleItems, state.masterPeriodConfigs) {
                        val s1 = state.existingScheduleItems.any { it.shiftType == 1 || it.shiftType == 0 } || state.masterPeriodConfigs.any { it.shiftType == 1 || it.shiftType == 0 }
                        val s2 = state.existingScheduleItems.any { it.shiftType == 2 || it.shiftType == 0 } || state.masterPeriodConfigs.any { it.shiftType == 2 || it.shiftType == 0 }
                        if (state.existingScheduleItems.isNotEmpty() || state.masterPeriodConfigs.isNotEmpty()) {
                            if (s1 && !s2) "Warning: Shift 2 has no schedule data."
                            else if (!s1 && s2) "Warning: Shift 1 has no schedule data."
                            else null
                        } else {
                            null
                        }
                    }

                    if (missingShiftMessage != null && !state.shiftWarningDismissed) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = missingShiftMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                IconButton(onClick = onDismissShiftWarning) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss warning",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Import Schedule via ChatGPT / Gemini",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Text(
                                text = "Copy our AI prompt template below, paste it into ChatGPT, Claude, or Gemini along with a photo or text of your timetable, then paste the resulting JSON back here!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(AiScheduleParser.getAiImportPrompt()))
                                        Toast.makeText(context, "AI Prompt copied to clipboard!", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Prompt")
                                }

                                Button(
                                    onClick = onLoadSampleJson,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ElectricBolt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Load Sample")
                                }
                            }

                            if (showBackupImportButton) {
                                OutlinedButton(
                                    onClick = { btbLauncher.launch("*/*") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(imageVector = Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Or Import .btb Backup File")
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Paste Timetable JSON Output",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedTextField(
                                value = state.jsonInput,
                                onValueChange = onJsonInputChanged,
                                placeholder = { Text("Paste JSON generated by ChatGPT or Gemini here (auto-parses on paste)...") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                shape = RoundedCornerShape(16.dp)
                            )

                            if (state.statusMessage.isNotBlank()) {
                                Text(
                                    text = state.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (state.existingScheduleItems.isNotEmpty() || state.statusMessage.contains("import", ignoreCase = true) || state.statusMessage.contains("parsed", ignoreCase = true)) {
                                Button(
                                    onClick = requestNotificationPermissionAndBack,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Text("Next / Done", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    // --- TAB 1: MANUAL BUILDER ---
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Master Bell Schedule (Period Timeframes)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Configure start and end times for each period slot per shift.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Shift selector
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.masterBellShift == 1,
                                    onClick = { onMasterBellShiftChanged(1) },
                                    label = { Text("Shift 1") }
                                )
                                FilterChip(
                                    selected = state.masterBellShift == 2,
                                    onClick = { onMasterBellShiftChanged(2) },
                                    label = { Text("Shift 2") }
                                )
                            }

                            // Active period configs list for selected shift
                            val currentShiftConfigs = state.masterPeriodConfigs.filter {
                                it.shiftType == state.masterBellShift || it.shiftType == 0
                            }.sortedBy { it.periodNumber }

                            if (currentShiftConfigs.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    currentShiftConfigs.forEach { cfg ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Period ${cfg.periodNumber}: ${TimeUtils.formatMinutesToTime(cfg.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(cfg.endTimeMinutes)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            IconButton(
                                                onClick = { onDeleteMasterPeriodConfig(cfg) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "Delete config",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.newMasterPeriodNumber.toString(),
                                    onValueChange = { it.toIntOrNull()?.let { p -> onMasterPeriodNumberChanged(p) } },
                                    label = { Text("Period #") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = state.newMasterStartTimeStr,
                                    onValueChange = onMasterStartTimeChanged,
                                    label = { Text("Start Time") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = state.newMasterEndTimeStr,
                                    onValueChange = onMasterEndTimeChanged,
                                    label = { Text("End Time") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }

                            Button(
                                onClick = onSaveMasterPeriodConfig,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Master Period Timeframe")
                            }
                        }
                    }

                    // 1. Add Subject Card
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "1. Add Subject",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = state.newSubjectName,
                                onValueChange = onSubjectNameChanged,
                                label = { Text("Subject Name (e.g. Mathematics)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.newSubjectClassroom,
                                    onValueChange = onSubjectClassroomChanged,
                                    label = { Text("Room/Lab") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                OutlinedTextField(
                                    value = state.newSubjectTeacher,
                                    onValueChange = onSubjectTeacherChanged,
                                    label = { Text("Teacher") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }

                            Text("Select Color Tag", style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                colorOptions.forEach { hex ->
                                    val isSelected = state.newSubjectColorHex.equals(hex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(hex))
                                            .border(
                                                width = if (isSelected) 3.dp else 0.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                shape = CircleShape
                                            )
                                            .clickable { onSubjectColorChanged(hex) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = onAddSubject,
                                enabled = state.newSubjectName.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Subject")
                            }
                        }
                    }

                    // Existing Subjects list
                    if (state.existingSubjects.isNotEmpty()) {
                        Text(
                            text = "Created Subjects (${state.existingSubjects.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        state.existingSubjects.forEach { sub ->
                            val color = parseHexColor(sub.colorHex)
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()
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
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                        Column {
                                            Text(text = sub.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            if (sub.classroom.isNotBlank() || sub.teacher.isNotBlank()) {
                                                Text(
                                                    text = listOf(sub.classroom, sub.teacher).filter { it.isNotBlank() }.joinToString(" • "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    IconButton(onClick = { onDeleteSubject(sub.id) }) {
                                        Icon(imageVector = Icons.Rounded.Delete, contentDescription = "Delete subject", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    // 2. Add Schedule Slot Card
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "2. Add Class Slot to Day",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            // Day selector
                            Text("Select Day", style = MaterialTheme.typography.bodySmall)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                (1..7).forEach { day ->
                                    val isSelected = state.newSlotDayOfWeek == day
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSlotDayChanged(day) },
                                        label = {
                                            Text(
                                                daysOfWeek.getOrElse(day - 1) { "$day" },
                                                maxLines = 1,
                                                softWrap = false,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minWidth = 52.dp)
                                    )
                                }
                            }

                            // Subject dropdown
                            if (state.existingSubjects.isNotEmpty()) {
                                var expanded by remember { mutableStateOf(false) }
                                val selectedSub = state.existingSubjects.firstOrNull { it.id == state.newSlotSubjectId } ?: state.existingSubjects.first()

                                ExposedDropdownMenuBox(
                                    expanded = expanded,
                                    onExpandedChange = { expanded = !expanded },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = selectedSub.name,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Subject") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                        modifier = Modifier
                                            .menuAnchor()
                                            .fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    ExposedDropdownMenu(
                                        expanded = expanded,
                                        onDismissRequest = { expanded = false },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        state.existingSubjects.forEach { sub ->
                                            DropdownMenuItem(
                                                text = { Text(sub.name) },
                                                onClick = {
                                                    onSlotSubjectIdChanged(sub.id)
                                                    expanded = false
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = state.newSlotStartTimeStr,
                                onValueChange = onSlotStartTimeChanged,
                                label = { Text("Start Time") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = state.newSlotEndTimeStr,
                                onValueChange = onSlotEndTimeChanged,
                                label = { Text("End Time") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            OutlinedTextField(
                                value = state.newSlotPeriodIndex.toString(),
                                onValueChange = { it.toIntOrNull()?.let { p -> onSlotPeriodIndexChanged(p) } },
                                label = { Text("Period #") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Shift Type", style = MaterialTheme.typography.bodySmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0 to "All", 1 to "S1", 2 to "S2").forEach { (type, label) ->
                                        FilterChip(
                                            selected = state.newSlotShiftType == type,
                                            onClick = { onSlotShiftTypeChanged(type) },
                                            label = { Text(label, maxLines = 1, softWrap = false) },
                                            modifier = Modifier.defaultMinSize(minWidth = 52.dp)
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onAddSlot,
                                enabled = state.existingSubjects.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(imageVector = Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Period Slot to Schedule")
                            }
                        }
                    }

                    // Existing Slots list
                    if (state.existingScheduleItems.isNotEmpty()) {
                        Text(
                            text = "Configured Schedule Slots (${state.existingScheduleItems.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        state.existingScheduleItems.sortedBy { it.scheduleItem.dayOfWeek * 100 + it.scheduleItem.periodIndex }.forEach { itemWithSub ->
                            val item = itemWithSub.scheduleItem
                            val dayLabel = daysOfWeek.getOrElse(item.dayOfWeek - 1) { "Day ${item.dayOfWeek}" }
                            val subName = itemWithSub.subject?.name ?: "Subject #${item.subjectId}"
                            val subColor = parseHexColor(itemWithSub.subject?.colorHex ?: "#3F51B5")

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()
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
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(subColor)
                                        )
                                        Column {
                                            Text(
                                                text = "$dayLabel • Period ${item.periodIndex}: $subName",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${TimeUtils.formatMinutesToTime(itemWithSub.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(itemWithSub.endTimeMinutes)}" +
                                                        if (item.shiftType > 0) " (Shift ${item.shiftType})" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    IconButton(onClick = { onDeleteSlot(item.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete period",
                                            tint = MaterialTheme.colorScheme.error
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

    state.importDialogState?.let { dialogState ->
        AlertDialog(
            onDismissRequest = onDismissImportDialog,
            title = {
                Text(
                    text = when (dialogState) {
                        is ImportDialogState.Success -> "Timetable Imported Successfully!"
                        is ImportDialogState.Error -> "Timetable Parsing Error"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = when (dialogState) {
                        is ImportDialogState.Success -> "Successfully auto-imported ${dialogState.subjectsCount} subjects and ${dialogState.itemsCount} class periods!"
                        is ImportDialogState.Error -> dialogState.message
                    }
                )
            },
            confirmButton = {
                Button(onClick = onDismissImportDialog) {
                    Text("OK")
                }
            },
            shape = RoundedCornerShape(20.dp)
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
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.trim().replace("#", "")
        val full = if (clean.length == 6) "FF$clean" else clean
        Color(full.toLong(16))
    } catch (e: Exception) {
        Color(0xFF3F51B5)
    }
}

@Preview(showBackground = true)
@Composable
fun OnboardingScreenAiTabPreview() {
    BellTimeTheme {
        OnboardingScreen(
            state = OnboardingUiState(selectedTab = 0)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun OnboardingScreenManualTabPreview() {
    BellTimeTheme {
        OnboardingScreen(
            state = OnboardingUiState(
                selectedTab = 1,
                existingSubjects = listOf(
                    Subject(id = 1, name = "Mathematics", colorHex = "#4CAF50", classroom = "Room 101", teacher = "Mr. Smith"),
                    Subject(id = 2, name = "Physics", colorHex = "#2196F3", classroom = "Lab 2", teacher = "Dr. Johnson")
                )
            )
        )
    }
}
