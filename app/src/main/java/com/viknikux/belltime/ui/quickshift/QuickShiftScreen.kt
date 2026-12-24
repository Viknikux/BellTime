package com.viknikux.belltime.ui.quickshift

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickShiftScreen(
    state: QuickShiftUiState = QuickShiftUiState(),
    onQuickShiftMinutesChanged: (Int) -> Unit = {},
    onQuickShiftMinutesPreview: (Int) -> Unit = {},
    onMovePeriodUp: (Int) -> Unit = {},
    onMovePeriodDown: (Int) -> Unit = {},
    onRemovePeriod: (Int) -> Unit = {},
    onAddTempPeriod: (Subject) -> Unit = {},
    onUpdatePeriodClassroom: (Int, String) -> Unit = { _, _ -> },
    onResetQuickShift: (() -> Unit) -> Unit = {},
    onSelectDate: (String) -> Unit = {},
    onResetToToday: () -> Unit = {},
    onDeleteScheduled: (String) -> Unit = {},
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddTempSubjectDialog by remember { mutableStateOf(false) }
    var editingClassroomIndex by remember { mutableStateOf<Int?>(null) }

    fun openScheduleDatePicker() {
        val cal = java.util.Calendar.getInstance()
        val parts = state.selectedDateIso.split("-").mapNotNull(String::toIntOrNull)
        if (parts.size == 3) {
            cal.set(parts[0], parts[1] - 1, parts[2])
        } else {
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        android.app.DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val iso = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                onSelectDate(iso)
            },
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH),
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000L
        }.show()
    }

    Scaffold(
                modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Frameless header matching Timetable's dark, open typography hierarchy.
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (state.isScheduledFutureDate) "Scheduled Quick Shift" else "Quick Shift",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (state.isScheduledFutureDate) {
                            "Editing ${state.selectedDateIso}. No effect now — applies automatically on that date."
                        } else {
                            "Adjust class lengths, reorder today's schedule, or schedule a future date."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Compact action row to schedule a future QuickShift + upcoming scheduled list
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = ::openScheduleDatePicker,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isScheduledFutureDate) {
                                    state.selectedDateIso
                                } else {
                                    "Schedule QuickShift"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (state.isScheduledFutureDate) {
                            OutlinedButton(
                                onClick = onResetToToday,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Back to today",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (state.scheduledQuickShifts.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Upcoming Scheduled QuickShifts",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                state.scheduledQuickShifts.forEach { scheduled ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (scheduled.dateIso == state.selectedDateIso) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = scheduled.dateIso,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val summary = buildList {
                                                if (scheduled.quickShiftMinutes != 0) {
                                                    add(
                                                        if (scheduled.quickShiftMinutes > 0) "+${scheduled.quickShiftMinutes} min/class"
                                                        else "${scheduled.quickShiftMinutes} min/class"
                                                    )
                                                }
                                                if (!scheduled.overrideScheduleJson.isNullOrBlank()) {
                                                    add("Custom order")
                                                }
                                            }.joinToString(" · ").ifBlank { "Saved override" }
                                            Text(
                                                text = summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { onSelectDate(scheduled.dateIso) }) {
                                            Text("Edit")
                                        }
                                        IconButton(
                                            onClick = { onDeleteScheduled(scheduled.dateIso) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete scheduled QuickShift",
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

            // Section 1: The exact signed adjustment is applied to each class duration.
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Adjust Class Lengths",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.quickShiftMinutes > 0) "+${state.quickShiftMinutes} min/class" else "${state.quickShiftMinutes} min/class",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        var localSliderVal by remember(state.quickShiftMinutes) {
                            mutableStateOf(state.quickShiftMinutes.toFloat())
                        }
                        var lastHapticValue by remember(state.quickShiftMinutes) {
                            mutableIntStateOf(state.quickShiftMinutes)
                        }
                        val haptic = LocalHapticFeedback.current

                        Slider(
                            value = localSliderVal,
                            onValueChange = { floatVal ->
                                localSliderVal = floatVal
                                val snappedValue = snapQuickShiftMinutes(floatVal)
                                if (snappedValue != lastHapticValue) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticValue = snappedValue
                                }
                                onQuickShiftMinutesPreview(snappedValue)
                            },
                            valueRange = -30f..30f,
                            steps = 11,
                            onValueChangeFinished = {
                                onQuickShiftMinutesChanged(snapQuickShiftMinutes(localSliderVal))
                            }
                        )

                    }
                }
            }

            // Section 2: Today's ordered class list
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Today's Period Sequence (${state.periodItems.size} Classes)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { showAddTempSubjectDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add Class",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (state.periodItems.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No periods scheduled for today. Tap 'Add Class' to insert temporary subjects.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(state.periodItems, key = { _, item -> item.classItem.tempId }) { index, previewItem ->
                    val item = previewItem.classItem
                    val subColor = parseHexColor(item.subjectColorHex)

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(subColor)
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { editingClassroomIndex = index }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${item.periodIndex}.",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = item.subjectName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${TimeUtils.formatMinutesToTime(previewItem.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(previewItem.endTimeMinutes)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { editingClassroomIndex = index }
                                        ) {
                                            Text(
                                                text = item.classroom.ifBlank { "Add room" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.classroom.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                                                },
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Re-order arrows & remove button
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onMovePeriodUp(index) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onMovePeriodDown(index) },
                                        enabled = index < state.periodItems.size - 1,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onRemovePeriod(index) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Rounded.Delete, contentDescription = "Remove today", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                        }
                    }
                }
            }

            // Section 3: Action Buttons (Auto-saved; Reset option available)
            item {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onResetQuickShift {
                            Toast.makeText(context, "Quick Shift reset for today!", Toast.LENGTH_SHORT).show()
                            onNavigateBack()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Reset Today's Schedule to Default",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Add Temp Subject Dialog
    if (showAddTempSubjectDialog) {
        AddTempSubjectDialog(
            subjects = state.availableSubjects,
            onDismiss = { showAddTempSubjectDialog = false },
            onConfirm = { sub ->
                onAddTempPeriod(sub)
                showAddTempSubjectDialog = false
            }
        )
    }

    // Edit Classroom Tag Dialog (works for both standard and scheduled QuickShift)
    val editIndex = editingClassroomIndex
    if (editIndex != null && editIndex in state.periodItems.indices) {
        val targetItem = state.periodItems[editIndex].classItem
        EditClassroomDialog(
            subjectName = targetItem.subjectName,
            currentClassroom = targetItem.classroom,
            presetClassrooms = state.availableClassrooms,
            onDismiss = { editingClassroomIndex = null },
            onConfirm = { newRoom ->
                onUpdatePeriodClassroom(editIndex, newRoom)
                editingClassroomIndex = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditClassroomDialog(
    subjectName: String,
    currentClassroom: String,
    presetClassrooms: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var roomText by remember(currentClassroom) { mutableStateOf(currentClassroom) }
    var presetMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Classroom · $subjectName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (presetClassrooms.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = presetMenuExpanded,
                        onExpandedChange = { presetMenuExpanded = !presetMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = roomText.takeIf { it in presetClassrooms } ?: "Choose saved room",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Preset classroom") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = presetMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(
                            expanded = presetMenuExpanded,
                            onDismissRequest = { presetMenuExpanded = false }
                        ) {
                            presetClassrooms.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset) },
                                    onClick = {
                                        roomText = preset
                                        presetMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = roomText,
                    onValueChange = { roomText = it },
                    label = { Text("Classroom tag") },
                    placeholder = { Text("e.g. Room 101 or Lab 3") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(roomText.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun snapQuickShiftMinutes(value: Float): Int =
    QuickShift.normalizeOffsetMinutes(kotlin.math.round(value / 5f).toInt() * 5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTempSubjectDialog(
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onConfirm: (Subject) -> Unit
) {
    var selectedSubjectId by remember { mutableStateOf(subjects.firstOrNull()?.id ?: 1L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Class for Today") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subjects.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedSub = subjects.firstOrNull { it.id == selectedSubjectId } ?: subjects.first()

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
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
                            onDismissRequest = { expanded = false }
                        ) {
                            subjects.forEach { sub ->
                                DropdownMenuItem(
                                    text = { Text(sub.name) },
                                    onClick = {
                                        selectedSubjectId = sub.id
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sub = subjects.firstOrNull { it.id == selectedSubjectId }
                        ?: Subject(name = "Temp Class", colorHex = "#3F51B5")
                    onConfirm(sub)
                }
            ) {
                Text("Add Class")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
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
fun QuickShiftScreenPreview() {
    BellTimeTheme {
        QuickShiftScreen(
            state = QuickShiftUiState(
                todayIsoDate = "2025-05-18",
                periodItems = listOf(
                    QuickShiftPreviewItem(AdjustablePeriodItem(1, 1, "Mathematics", "#4CAF50", "Room 101", "Mr. Smith", 1), 480, 525),
                    QuickShiftPreviewItem(AdjustablePeriodItem(2, 2, "Physics", "#2196F3", "Lab 2", "Dr. Johnson", 2), 535, 580)
                )
            )
        )
    }
}
