package com.viknikux.belltime.ui.timetable

import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.util.SubjectTrashEntry
import com.viknikux.belltime.util.SubjectTrashManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val WeekdayLabels = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@Composable
fun TimetableEditorScreen(
    viewModel: TimetableViewModel = viewModel(factory = TimetableViewModel.factory()),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var addExisting by remember { mutableStateOf(false) }
    var addNew by remember { mutableStateOf(false) }
    var editSubject by remember { mutableStateOf<Subject?>(null) }
    var subjectPendingDeletion by remember { mutableStateOf<Subject?>(null) }
    var dontAskAgain by remember { mutableStateOf(false) }
    var trash by remember { mutableStateOf(emptyList<SubjectTrashEntry>()) }

    LaunchedEffect(state.activeSchoolDays) {
        if (state.activeSchoolDays.isNotEmpty() && state.selectedDayOfWeek !in state.activeSchoolDays) {
            viewModel.setSelectedDayOfWeek(state.activeSchoolDays.minOrNull() ?: 1)
        }
    }
    LaunchedEffect(Unit) {
        trash = withContext(Dispatchers.IO) { SubjectTrashManager.getEntries(context) }
    }

    fun requestSubjectDeletion(subject: Subject) {
        if (SubjectTrashManager.askBeforeDelete(context)) {
            subjectPendingDeletion = subject
            dontAskAgain = false
        } else {
            scope.launch {
                val result = withContext(Dispatchers.IO) { SubjectTrashManager.deleteSubject(context, subject.id) }
                result.onSuccess {
                    Toast.makeText(context, "${subject.name} moved to Recently deleted for 7 days.", Toast.LENGTH_LONG).show()
                    trash = withContext(Dispatchers.IO) { SubjectTrashManager.getEntries(context) }
                }.onFailure { Toast.makeText(context, it.message ?: "Could not delete subject.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    val activeDays = state.activeSchoolDays.sorted()
    val visibleItems = state.filteredDayScheduleItems.sortedBy { it.periodIndex }
    val targetShift = when (state.selectedShiftFilter) {
        1 -> 1
        2 -> 2
        else -> state.activeShift
    }
    val nextPeriod = (visibleItems.filter { it.shiftType == targetShift || it.shiftType == 0 }
        .maxOfOrNull { it.periodIndex } ?: 0) + 1

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Timetable", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Edit the classes assigned to each active school day.", color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (activeDays.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Text("No school days are enabled. Turn on a day in Settings → Bell Schedule and days.", Modifier.padding(16.dp))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeDays.forEach { day ->
                        FilterChip(
                            selected = state.selectedDayOfWeek == day,
                            onClick = { viewModel.setSelectedDayOfWeek(day) },
                            label = { Text(WeekdayLabels[day - 1]) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.selectedShiftFilter == 0,
                        onClick = { viewModel.setSelectedShiftFilter(0) },
                        label = { Text("Active · Shift ${state.activeShift}") }
                    )
                    FilterChip(selected = state.selectedShiftFilter == 1, onClick = { viewModel.setSelectedShiftFilter(1) }, label = { Text("Shift 1") })
                    FilterChip(selected = state.selectedShiftFilter == 2, onClick = { viewModel.setSelectedShiftFilter(2) }, label = { Text("Shift 2") })
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { addExisting = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("Add existing")
                    }
                    Button(onClick = { addNew = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("New subject")
                    }
                }

                if (visibleItems.isEmpty()) {
                    Card(Modifier.fillMaxWidth()) {
                        Text("No classes on ${WeekdayLabels[state.selectedDayOfWeek - 1]} yet.", Modifier.padding(16.dp))
                    }
                } else {
                    visibleItems.forEachIndexed { index, item ->
                        TimetableClassCard(
                            item = item,
                            canMoveUp = index > 0,
                            canMoveDown = index < visibleItems.lastIndex,
                            onMoveUp = { viewModel.swapClassContent(item.scheduleItem, visibleItems[index - 1].scheduleItem) },
                            onMoveDown = { viewModel.swapClassContent(item.scheduleItem, visibleItems[index + 1].scheduleItem) },
                            onEdit = {
                                val resolvedSubject = state.allSubjects.firstOrNull { it.id == item.subjectId }
                                    ?: item.subject
                                if (resolvedSubject != null) editSubject = resolvedSubject
                            },
                            onDeleteFromDay = { viewModel.deleteScheduleItem(item.id) },
                        )
                    }
                }
            }

            if (trash.isNotEmpty()) {
                Text("Recently deleted · 7-day undo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                trash.forEach { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.subject.name, fontWeight = FontWeight.SemiBold)
                                Text("Expires in ${entry.daysUntilExpiry} day(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { SubjectTrashManager.restoreSubject(context, entry.subject.id) }
                                    result.onSuccess {
                                        trash = withContext(Dispatchers.IO) { SubjectTrashManager.getEntries(context) }
                                        Toast.makeText(context, "${entry.subject.name} restored.", Toast.LENGTH_SHORT).show()
                                    }.onFailure { Toast.makeText(context, it.message ?: "Could not restore subject.", Toast.LENGTH_LONG).show() }
                                }
                            }) {
                                Icon(Icons.Rounded.Restore, contentDescription = "Restore ${entry.subject.name}")
                                Text("Undo")
                            }
                        }
                    }
                }
            }
        }
    }

    if (addExisting) {
        AddExistingSubjectDialog(
            subjects = state.allSubjects,
            nextPeriod = nextPeriod,
            onDismiss = { addExisting = false },
            onAdd = { subjectId, period ->
                viewModel.addScheduleSlot(subjectId, state.selectedDayOfWeek, period, targetShift)
                addExisting = false
            }
        )
    }
    if (addNew) {
        NewSubjectDialog(
            nextPeriod = nextPeriod,
            onDismiss = { addNew = false },
            onSave = { subject, period ->
                viewModel.addSubjectAndSchedule(subject, state.selectedDayOfWeek, period, targetShift)
                addNew = false
            }
        )
    }
    editSubject?.let { subject ->
        EditSubjectDialog(
            subject = subject,
            initialRoom = visibleItems.firstOrNull { it.subjectId == subject.id }?.let {
                it.scheduleItem.classroom.ifBlank { subject.classroom }
            } ?: subject.classroom,
            onDismiss = { editSubject = null },
            onSave = { viewModel.saveSubject(it); editSubject = null },
            onDelete = { editSubject = null; requestSubjectDeletion(subject) }
        )
    }
    subjectPendingDeletion?.let { subject ->
        AlertDialog(
            onDismissRequest = { subjectPendingDeletion = null },
            title = { Text("Delete ${subject.name} completely?") },
            text = {
                Column {
                    Text("This removes the subject from every day and shift. Its timetable entries can be restored for 7 days.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = dontAskAgain, onCheckedChange = { dontAskAgain = it })
                        Text("Don't ask me again")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (dontAskAgain) SubjectTrashManager.setAskBeforeDelete(context, false)
                    val deleting = subject
                    subjectPendingDeletion = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { SubjectTrashManager.deleteSubject(context, deleting.id) }
                        result.onSuccess {
                            trash = withContext(Dispatchers.IO) { SubjectTrashManager.getEntries(context) }
                            Toast.makeText(context, "${deleting.name} moved to Recently deleted for 7 days.", Toast.LENGTH_LONG).show()
                        }.onFailure { Toast.makeText(context, it.message ?: "Could not delete subject.", Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { subjectPendingDeletion = null }) { Text("Back") } }
        )
    }
}

@Composable
private fun TimetableClassCard(
    item: ResolvedScheduleItemWithSubject,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDeleteFromDay: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.size(5.dp).clip(CircleShape).background(subjectColor(item.subject?.colorHex)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${item.periodIndex}. ${item.subject?.name ?: "Missing subject"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${com.viknikux.belltime.util.TimeUtils.formatMinutesToTime(item.startTimeMinutes)} – ${com.viknikux.belltime.util.TimeUtils.formatMinutesToTime(item.endTimeMinutes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val tags = listOfNotNull(item.scheduleItem.classroom.ifBlank { item.subject?.classroom.orEmpty() }.takeIf(String::isNotBlank), item.subject?.teacher?.takeIf(String::isNotBlank))
                if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up") }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down") }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Edit, contentDescription = "Edit subject") }
                IconButton(onClick = onDeleteFromDay, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Delete, contentDescription = "Delete from this day") }
            }
        }
    }
}

@Composable
private fun AddExistingSubjectDialog(
    subjects: List<Subject>,
    nextPeriod: Int,
    onDismiss: () -> Unit,
    onAdd: (Long, Int) -> Unit
) {
    var selectedId by remember { mutableStateOf(subjects.firstOrNull()?.id) }
    var period by remember { mutableStateOf(nextPeriod.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add existing subject") },
        text = {
            Column(Modifier.height(360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (subjects.isEmpty()) Text("Create a subject first.")
                subjects.forEach { subject ->
                    FilterChip(selected = selectedId == subject.id, onClick = { selectedId = subject.id }, label = { Text(subject.name) })
                }
                OutlinedTextField(period, { period = it.filter(Char::isDigit).take(2) }, label = { Text("Period slot") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { selectedId?.let { onAdd(it, period.toIntOrNull()?.coerceAtLeast(1) ?: nextPeriod) } }, enabled = selectedId != null) { Text("Add class") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private val SubjectColorPalette = listOf(
    "#3F51B5", // Indigo
    "#2196F3", // Blue
    "#00BCD4", // Cyan
    "#009688", // Teal
    "#4CAF50", // Green
    "#8BC34A", // Light Green
    "#FFC107", // Amber
    "#FF9800", // Orange
    "#FF5722", // Deep Orange
    "#F44336", // Red
    "#E91E63", // Pink
    "#9C27B0", // Purple
    "#673AB7", // Deep Purple
    "#607D8B"  // Blue Grey
)

@Composable
private fun ColorPickerSection(
    selectedHex: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Subject Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SubjectColorPalette.forEach { hex ->
                val parsedColor = try { Color(AndroidColor.parseColor(hex)) } catch (_: Exception) { Color.Gray }
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(parsedColor)
                        .clickable { onColorSelected(hex) }
                        .then(
                            if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected color",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = selectedHex,
            onValueChange = { onColorSelected(it) },
            label = { Text("Hex code (e.g. #3F51B5)") },
            singleLine = true,
            leadingIcon = {
                val previewColor = try { Color(AndroidColor.parseColor(selectedHex)) } catch (_: Exception) { Color.Gray }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(previewColor)
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun NewSubjectDialog(nextPeriod: Int, onDismiss: () -> Unit, onSave: (Subject, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#3F51B5") }
    var room by remember { mutableStateOf("") }
    var teacher by remember { mutableStateOf("") }
    var period by remember { mutableStateOf(nextPeriod.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New subject") },
        text = {
            Column(Modifier.height(420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(room, { room = it }, label = { Text("Classroom / Location tag") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(teacher, { teacher = it }, label = { Text("Teacher Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(period, { period = it.filter(Char::isDigit).take(2) }, label = { Text("Period slot") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorPickerSection(selectedHex = color, onColorSelected = { color = it })
            }
        },
        confirmButton = { Button(onClick = { onSave(Subject(name = name.trim(), colorHex = color.trim().ifBlank { "#3F51B5" }, classroom = room.trim(), teacher = teacher.trim()), period.toIntOrNull()?.coerceAtLeast(1) ?: nextPeriod) }, enabled = name.isNotBlank()) { Text("Save and add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditSubjectDialog(subject: Subject, initialRoom: String, onDismiss: () -> Unit, onSave: (Subject) -> Unit, onDelete: () -> Unit) {
    var name by remember(subject.id, subject.name) { mutableStateOf(subject.name) }
    var color by remember(subject.id, subject.colorHex) { mutableStateOf(subject.colorHex) }
    var room by remember(subject.id, initialRoom) { mutableStateOf(initialRoom) }
    var teacher by remember(subject.id, subject.teacher) { mutableStateOf(subject.teacher) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${subject.name}") },
        text = {
            Column(Modifier.height(380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(room, { room = it }, label = { Text("Classroom / Location tag") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(teacher, { teacher = it }, label = { Text("Teacher Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorPickerSection(selectedHex = color, onColorSelected = { color = it })
            }
        },
        confirmButton = { Button(onClick = { onSave(subject.copy(name = name.trim(), colorHex = color.trim().ifBlank { subject.colorHex }, classroom = room.trim(), teacher = teacher.trim())) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete completely", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

private fun subjectColor(hex: String?): Color = try { Color(AndroidColor.parseColor(hex ?: "#3F51B5")) } catch (_: Exception) { Color(0xFF3F51B5) }
