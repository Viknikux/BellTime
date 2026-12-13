package com.viknikux.belltime.ui.settings

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.BtbBackupManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

data class PermanentHolidayItem(
    val monthDay: String, // "MM-dd" e.g. "12-25"
    val name: String // e.g. "Christmas"
) {
    fun toSerialized(): String = if (name.isNotBlank()) "$monthDay:$name" else monthDay

    val formattedDisplay: String
        get() {
            return try {
                val date = LocalDate.parse("2024-$monthDay")
                val dateStr = date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
                if (name.isNotBlank()) "$dateStr · $name" else dateStr
            } catch (_: Exception) {
                if (name.isNotBlank()) "$monthDay · $name" else monthDay
            }
        }

    companion object {
        fun parse(raw: String): PermanentHolidayItem? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val parts = trimmed.split(":", limit = 2)
            val mmDd = parts[0].trim()
            if (!mmDd.matches(Regex("\\d{2}-\\d{2}"))) return null
            val label = if (parts.size > 1) parts[1].trim() else ""
            return PermanentHolidayItem(mmDd, label)
        }

        fun parseList(serialized: String): List<PermanentHolidayItem> {
            if (serialized.isBlank()) return emptyList()
            return serialized.split(",").mapNotNull { parse(it) }
        }

        fun serializeList(items: List<PermanentHolidayItem>): String {
            return items.joinToString(",") { it.toSerialized() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcademicSettingsScreen(
    onNavigateBack: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory()),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showAddHolidayDialog by remember { mutableStateOf(false) }
    var isImportingSchedule by remember { mutableStateOf(false) }

    val scheduleImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isImportingSchedule = true
            scope.launch {
                val result = BtbBackupManager.importScheduleOnly(context, uri)
                isImportingSchedule = false
                result.fold(
                    onSuccess = {
                        Toast.makeText(context, "New schedule imported! User settings & focus stats preserved.", Toast.LENGTH_LONG).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }

    fun showDatePicker(initialIso: String, onDateSet: (String) -> Unit) {
        val calendar = Calendar.getInstance()
        if (initialIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            try {
                val parts = initialIso.split("-").map { it.toInt() }
                calendar.set(parts[0], parts[1] - 1, parts[2])
            } catch (_: Exception) {}
        }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val selectedIso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                onDateSet(selectedIso)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun formatDateDisplay(isoDate: String): String {
        if (isoDate.isBlank()) return "Not set"
        return try {
            val date = LocalDate.parse(isoDate)
            date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
        } catch (_: Exception) {
            isoDate
        }
    }

    val permanentHolidayList = remember(state.permanentHolidays) {
        PermanentHolidayItem.parseList(state.permanentHolidays)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Academic & Schedule", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Break Date Boundaries Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                            imageVector = Icons.Rounded.BeachAccess,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Break Date Boundaries",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Set date ranges for Winter Break and Summer Break to visually highlight holidays and manage schedule boundaries.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Winter Break Section
                    Text("Winter Break", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                showDatePicker(state.winterBreakStartIso) { selected ->
                                    viewModel.setWinterBreak(selected, state.winterBreakEndIso)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("From: ${formatDateDisplay(state.winterBreakStartIso)}")
                        }
                        OutlinedButton(
                            onClick = {
                                showDatePicker(state.winterBreakEndIso) { selected ->
                                    viewModel.setWinterBreak(state.winterBreakStartIso, selected)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("To: ${formatDateDisplay(state.winterBreakEndIso)}")
                        }
                    }
                    if (state.winterBreakStartIso.isNotBlank() || state.winterBreakEndIso.isNotBlank()) {
                        TextButton(
                            onClick = { viewModel.setWinterBreak("", "") },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Clear Winter Break")
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Summer Break Section
                    Text("Summer Break", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                showDatePicker(state.summerBreakStartIso) { selected ->
                                    viewModel.setSummerBreak(selected, state.summerBreakEndIso)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("From: ${formatDateDisplay(state.summerBreakStartIso)}")
                        }
                        OutlinedButton(
                            onClick = {
                                showDatePicker(state.summerBreakEndIso) { selected ->
                                    viewModel.setSummerBreak(state.summerBreakStartIso, selected)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("To: ${formatDateDisplay(state.summerBreakEndIso)}")
                        }
                    }
                    if (state.summerBreakStartIso.isNotBlank() || state.summerBreakEndIso.isNotBlank()) {
                        TextButton(
                            onClick = { viewModel.setSummerBreak("", "") },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Clear Summer Break")
                        }
                    }
                }
            }

            // Permanent Holiday Dates Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                                imageVector = Icons.Rounded.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Permanent Holiday Dates",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { showAddHolidayDialog = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    Text(
                        text = "Annual recurring holidays that repeat every year on the same date (e.g., New Year's Day, Independence Day, Christmas).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (permanentHolidayList.isEmpty()) {
                        Text(
                            text = "No permanent holidays added yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            permanentHolidayList.forEach { holiday ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = holiday.formattedDisplay,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            val updated = permanentHolidayList - holiday
                                            viewModel.setPermanentHolidays(PermanentHolidayItem.serializeList(updated))
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete holiday",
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

            // Import New Schedule (Year Rollover) Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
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
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Import New Schedule (Year Rollover)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Text(
                        text = "Import a new schedule file (.btb backup or schedule .json) for a new academic year. This replaces subjects, class timeframes, and shifts while strictly preserving your user settings, themes, reminders, and focus session stats.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )

                    Button(
                        onClick = { scheduleImportLauncher.launch("*/*") },
                        enabled = !isImportingSchedule,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isImportingSchedule) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Importing Schedule...")
                        } else {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Select Schedule File to Import", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showAddHolidayDialog) {
        AddPermanentHolidayDialog(
            onDismiss = { showAddHolidayDialog = false },
            onSave = { monthDay, name ->
                val newItem = PermanentHolidayItem(monthDay, name.trim())
                val current = PermanentHolidayItem.parseList(state.permanentHolidays)
                val updated = (current.filterNot { it.monthDay == monthDay } + newItem).sortedBy { it.monthDay }
                viewModel.setPermanentHolidays(PermanentHolidayItem.serializeList(updated))
                showAddHolidayDialog = false
            }
        )
    }
}

@Composable
private fun AddPermanentHolidayDialog(
    onDismiss: () -> Unit,
    onSave: (monthDay: String, name: String) -> Unit
) {
    val context = LocalContext.current
    var selectedMonthDay by remember { mutableStateOf("01-01") }
    var holidayName by remember { mutableStateOf("") }

    val formattedDateText = remember(selectedMonthDay) {
        try {
            val date = LocalDate.parse("2024-$selectedMonthDay")
            date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault()))
        } catch (_: Exception) {
            selectedMonthDay
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Permanent Holiday", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pick the date for this annual recurring holiday:")
                OutlinedButton(
                    onClick = {
                        val parts = selectedMonthDay.split("-").mapNotNull { it.toIntOrNull() }
                        val month = if (parts.size > 0) parts[0] - 1 else 0
                        val day = if (parts.size > 1) parts[1] else 1
                        DatePickerDialog(
                            context,
                            { _, _, m, d ->
                                selectedMonthDay = String.format(Locale.US, "%02d-%02d", m + 1, d)
                            },
                            2024,
                            month,
                            day
                        ).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(formattedDateText)
                }

                OutlinedTextField(
                    value = holidayName,
                    onValueChange = { holidayName = it },
                    label = { Text("Holiday Name (e.g., Christmas)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedMonthDay, holidayName) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save Holiday")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Preview
@Composable
private fun AcademicSettingsScreenPreview() {
    BellTimeTheme {
        AcademicSettingsScreen()
    }
}
