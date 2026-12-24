package com.viknikux.belltime.ui.settings

import android.app.DatePickerDialog
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.viknikux.belltime.util.AcademicCalendarJsonParser
import org.json.JSONArray
import org.json.JSONObject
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
            if (serialized.trimStart().startsWith("[")) {
                return runCatching {
                    val array = JSONArray(serialized)
                    buildList {
                        for (index in 0 until array.length()) {
                            val item = array.optJSONObject(index) ?: continue
                            val date = item.optString("monthDay", item.optString("date")).trim()
                            val name = item.optString("name").trim()
                            if (parse("$date:$name") != null) add(PermanentHolidayItem(date, name))
                        }
                    }
                }.getOrDefault(emptyList())
            }
            return serialized.split(",").mapNotNull { parse(it) }
        }

        fun serializeList(items: List<PermanentHolidayItem>): String {
            return JSONArray().apply {
                items.forEach { item ->
                    put(JSONObject().put("monthDay", item.monthDay).put("name", item.name))
                }
            }.toString()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcademicSettingsScreen(
    onNavigateBack: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory()),
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showAddHolidayDialog by remember { mutableStateOf(false) }
    var holidayJsonDraft by remember { mutableStateOf("") }
    var holidayImportMessage by remember { mutableStateOf<String?>(null) }
    var holidayImportSucceeded by remember { mutableStateOf(false) }

    val holidayAiPrompt = """Prepare school calendar dates for BellTime. First ask the user exactly: "Which country do you live in?" Wait for the answer before searching. Then deeply research every official holiday date in that country and the school summer and winter break boundaries for the current/upcoming academic year, preferring official government or school sources. Return only one compact JSON object, with no Markdown fences, using exactly this schema: {"winterBreak":{"startDate":"YYYY-MM-DD","endDate":"YYYY-MM-DD"},"summerBreak":{"startDate":"YYYY-MM-DD","endDate":"YYYY-MM-DD"},"permanentHolidays":[{"date":"MM-DD","name":"Holiday name"}]}. Break boundaries are inclusive. Use an empty string for both dates in a break object only if its dates cannot be found. Include permanent/annual holiday dates as MM-DD values and preserve their official names. Ensure every date is valid JSON and valid calendar data."""

    fun importHolidayJson(raw: String) {
        try {
            val dates = AcademicCalendarJsonParser.parse(raw)
            val serializedHolidays = PermanentHolidayItem.serializeList(
                dates.permanentHolidays.map { PermanentHolidayItem(it.date, it.name) }
            )
            viewModel.setAcademicCalendarDates(
                winterStart = dates.winterStartDate,
                winterEnd = dates.winterEndDate,
                summerStart = dates.summerStartDate,
                summerEnd = dates.summerEndDate,
                permanentHolidays = serializedHolidays
            )
            holidayImportSucceeded = true
            holidayImportMessage = "Break dates and ${dates.permanentHolidays.size} permanent holiday date(s) were imported."
        } catch (error: Exception) {
            holidayImportSucceeded = false
            holidayImportMessage = error.message ?: "The calendar JSON could not be parsed."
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
            if (showHeader) TopAppBar(
                title = { Text("Holidays and Breaks", fontWeight = FontWeight.Bold) },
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
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Import Holidays & Breaks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Ask a third-party AI to research your country’s holidays and school breaks. Copy the prompt, then paste its JSON response below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = holidayJsonDraft,
                        onValueChange = { value ->
                            val previousLength = holidayJsonDraft.length
                            holidayJsonDraft = value
                            if (value.trimStart().startsWith("{") &&
                                (value.length > previousLength + 1 || value.endsWith("}"))
                            ) {
                                importHolidayJson(value)
                            }
                        },
                        singleLine = true,
                        label = { Text("Paste calendar JSON") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("BellTime calendar prompt", holidayAiPrompt))
                                Toast.makeText(context, "AI prompt copied.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Copy Prompt") }
                        Button(
                            onClick = { importHolidayJson(holidayJsonDraft) },
                            modifier = Modifier.weight(1f),
                            enabled = holidayJsonDraft.isNotBlank(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Parse JSON") }
                    }
                }
            }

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

    holidayImportMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { holidayImportMessage = null },
            title = { Text(if (holidayImportSucceeded) "Calendar dates imported" else "Could not parse calendar JSON") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { holidayImportMessage = null }) { Text("OK") }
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
