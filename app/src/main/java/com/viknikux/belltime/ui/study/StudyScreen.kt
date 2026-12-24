package com.viknikux.belltime.ui.study

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.ui.focus.FocusTimerScreen
import com.viknikux.belltime.ui.settings.PermanentHolidayItem
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.ReminderScheduleResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val StudyDayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@Composable
fun StudyScreen(
    initialReminderId: Long? = null,
    onStartReminderFocus: (Long?) -> Unit,
    onSectionChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: StudyViewModel = viewModel(factory = StudyViewModel.factory())
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf(if (initialReminderId != null) "FOCUS" else "REMINDERS") }
    var showReminderEditor by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<Reminder?>(null) }
    var completedVisible by remember { mutableStateOf(false) }
    val simulatedToday = remember { InstantDate(DeveloperClock.nowMillis()) }
    var month by remember { mutableStateOf(YearMonth.from(simulatedToday)) }
    var selectedDate by remember { mutableStateOf(simulatedToday) }
    var overrideDialog by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(section) {
        onSectionChanged()
    }

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Study", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

            // Segmented pill top tab selector
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf("REMINDERS" to "Reminders", "CALENDAR" to "Calendar", "FOCUS" to "Focus")
                    tabs.forEach { (key, label) ->
                        val selected = section == key
                        val backgroundColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            label = "tabBg_$key"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "tabFg_$key"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(backgroundColor)
                                .clickable { section = key }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor
                            )
                        }
                    }
                }
            }

            when (section) {
                "FOCUS" -> {
                    FocusTimerScreen(
                        initialReminderId = initialReminderId,
                        onBack = { section = "REMINDERS" },
                        showHeader = false,
                        modifier = Modifier.weight(1f)
                    )
                }
                "CALENDAR" -> StudyCalendarPage(
                    reminders = state.reminders,
                    overrides = state.dateOverrides,
                    settings = state.settings,
                    month = month,
                    selectedDate = selectedDate,
                    activeSchoolDays = state.settings.activeSchoolDays.split(',').mapNotNull(String::toIntOrNull).toSet(),
                    onMonthChange = { delta -> month = month.plusMonths(delta.toLong()) },
                    onDateSelected = { selectedDate = it },
                    onAddReminder = { showReminderEditor = true; editingReminder = null },
                    onEditReminder = { editingReminder = it; showReminderEditor = true },
                    onCompleteReminder = viewModel::toggleComplete,
                    onDeleteReminder = viewModel::deleteReminder,
                    onFocusReminder = onStartReminderFocus,
                    onEditOverride = { overrideDialog = true },
                    onMarkDays = { dates, kind ->
                        viewModel.saveDateOverrides(dates.map { it.toString() }.toSet(), kind)
                    },
                    modifier = Modifier.weight(1f)
                )
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { editingReminder = null; showReminderEditor = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text("New reminder")
                        }
                        FilterChip(
                            selected = completedVisible,
                            onClick = { completedVisible = !completedVisible },
                            label = { Text(if (completedVisible) "Showing all" else "Completed") },
                            shape = CircleShape
                        )
                    }
                    val visible = state.reminders.filter { completedVisible || !it.isCompleted }.sortedBy { it.dueDateMillis }
                    if (visible.isEmpty()) {
                        Card(Modifier.fillMaxWidth()) { Text(if (completedVisible) "No reminders yet." else "You’re all caught up.", Modifier.padding(16.dp)) }
                    } else {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            visible.forEach { reminder ->
                                StudyReminderCard(
                                    reminder = reminder,
                                    subjectName = state.subjects.firstOrNull { it.id == reminder.subjectId }?.name,
                                    onComplete = { viewModel.toggleComplete(reminder) },
                                    onEdit = { editingReminder = reminder; showReminderEditor = true },
                                    onDelete = { viewModel.deleteReminder(reminder) },
                                    onFocus = { onStartReminderFocus(reminder.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReminderEditor) {
        ReminderEditorDialog(
            reminder = editingReminder,
            subjects = state.subjects,
            defaultLeadMinutes = state.settings.defaultReminderLeadMinutes,
            initialDate = if (section == "CALENDAR" && editingReminder == null) selectedDate else null,
            onDismiss = { showReminderEditor = false },
            onSave = { viewModel.saveReminder(it); showReminderEditor = false }
        )
    }

    if (overrideDialog) {
        val existing = state.dateOverrides.firstOrNull { it.dateIso == selectedDate.toString() }
        DateOverrideDialog(
            date = selectedDate,
            existing = existing,
            onDismiss = { overrideDialog = false },
            onSave = { kind, note -> viewModel.saveDateOverride(selectedDate.toString(), kind, note); overrideDialog = false }
        )
    }
}

@Composable
private fun StudyReminderCard(
    reminder: Reminder,
    subjectName: String?,
    onComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onFocus: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (reminder.isCompleted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(reminder.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val typeLabel = when (reminder.type) {
                        ReminderType.TEST, ReminderType.EXAM -> "Test"
                        ReminderType.HOMEWORK -> "Homework"
                        ReminderType.CUSTOM -> reminder.customTypeLabel?.ifBlank { "Custom" } ?: "Custom"
                        else -> "Uncategorized"
                    }
                    Text(typeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onComplete) { Icon(Icons.Rounded.CheckCircle, contentDescription = if (reminder.isCompleted) "Reopen reminder" else "Complete reminder", tint = if (reminder.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit reminder") }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete reminder") }
            }
            val dateText = remember(reminder.dueDateMillis) { SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(reminder.dueDateMillis)) }
            Text(dateText, style = MaterialTheme.typography.bodyMedium)
            val classText = if (reminder.linkedDayOfWeek != null && reminder.linkedPeriodIndex != null) {
                "${StudyDayNames[reminder.linkedDayOfWeek - 1]} · Period ${reminder.linkedPeriodIndex}"
            } else null
            listOfNotNull(subjectName, classText).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val alertOffsets = reminder.getAlertOffsetsMinutes()
            if (alertOffsets.isNotEmpty()) {
                val labels = alertOffsets.joinToString(", ") { offset ->
                    if (offset == 0) "At due time" else "${formatLead(offset)} before"
                }
                Text(
                    text = if (alertOffsets.size == 1) "Alert: $labels" else "Alerts: $labels",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFocus) {
                    Icon(Icons.Rounded.Timer, contentDescription = null)
                    Text("Focus")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudyCalendarPage(
    reminders: List<Reminder>,
    overrides: List<CalendarDateOverride>,
    settings: AppSettings,
    month: YearMonth,
    selectedDate: LocalDate,
    activeSchoolDays: Set<Int>,
    onMonthChange: (Int) -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onAddReminder: () -> Unit,
    onEditReminder: (Reminder) -> Unit,
    onCompleteReminder: (Reminder) -> Unit,
    onDeleteReminder: (Reminder) -> Unit,
    onFocusReminder: (Long?) -> Unit,
    onEditOverride: () -> Unit,
    onMarkDays: (Set<LocalDate>, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeReminders = remember(reminders) { reminders.filter { !it.isCompleted } }
    val overrideMap = overrides.associateBy { it.dateIso }
    val today = remember { InstantDate(DeveloperClock.nowMillis()) }

    var isMultiSelectMode by remember { mutableStateOf(false) }
    var selectedDates by remember { mutableStateOf(setOf<LocalDate>()) }

    val permanentHolidays = remember(settings.permanentHolidays) {
        PermanentHolidayItem.parseList(settings.permanentHolidays)
    }

    val selectedReminders = activeReminders.filter { millis ->
        InstantDate(millis.dueDateMillis) == selectedDate
    }.sortedBy { it.dueDateMillis }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val monthText = remember(month) { month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())) }

        // Contextual Multi-Select Bar
        if (isMultiSelectMode) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedDates.size} day(s) selected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        IconButton(onClick = {
                            isMultiSelectMode = false
                            selectedDates = emptySet()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onMarkDays(selectedDates, "HOLIDAY")
                                isMultiSelectMode = false
                                selectedDates = emptySet()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Holiday")
                        }
                        Button(
                            onClick = {
                                onMarkDays(selectedDates, "ABSENT")
                                isMultiSelectMode = false
                                selectedDates = emptySet()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Absent")
                        }
                        OutlinedButton(
                            onClick = {
                                onMarkDays(selectedDates, null)
                                isMultiSelectMode = false
                                selectedDates = emptySet()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { onMonthChange(-1) }) { Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Previous month") }
            Text(monthText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconButton(onClick = { onMonthChange(1) }) { Icon(Icons.Rounded.ArrowForwardIos, contentDescription = "Next month") }
        }

        Row(Modifier.fillMaxWidth()) {
            StudyDayNames.map { it.take(1) }.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        // Directional Month Transition Animation
        AnimatedContent(
            targetState = month,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally { width -> width } + fadeIn()).togetherWith(
                        slideOutHorizontally { width -> -width } + fadeOut()
                    )
                } else {
                    (slideInHorizontally { width -> -width } + fadeIn()).togetherWith(
                        slideOutHorizontally { width -> width } + fadeOut()
                    )
                }
            },
            label = "CalendarMonthTransition"
        ) { currentMonth ->
            val monthFirstOffset = currentMonth.atDay(1).dayOfWeek.value - 1
            val monthCells = (0 until 42).map { index -> currentMonth.atDay(1).minusDays(monthFirstOffset.toLong()).plusDays(index.toLong()) }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                monthCells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            val dayReminders = activeReminders.count { InstantDate(it.dueDateMillis) == date }
                            val exception = overrideMap[date.toString()]
                            val isOff = date.dayOfWeek.value !in activeSchoolDays
                            val dateIsoStr = date.toString()
                            val mmDd = String.format(Locale.US, "%02d-%02d", date.monthValue, date.dayOfMonth)

                            val isPermanentHoliday = permanentHolidays.any { it.monthDay == mmDd }
                            val isWinterBreak = settings.winterBreakStartIso.isNotBlank() && settings.winterBreakEndIso.isNotBlank() && dateIsoStr in settings.winterBreakStartIso..settings.winterBreakEndIso
                            val isSummerBreak = settings.summerBreakStartIso.isNotBlank() && settings.summerBreakEndIso.isNotBlank() && dateIsoStr in settings.summerBreakStartIso..settings.summerBreakEndIso

                            val isHoliday = exception?.kind == "HOLIDAY" || isPermanentHoliday || isWinterBreak || isSummerBreak
                            val isAbsent = exception?.kind == "ABSENT"
                            val isToday = date == today
                            val isSelectedInSingle = !isMultiSelectMode && date == selectedDate
                            val isSelectedInMulti = isMultiSelectMode && date in selectedDates

                            val background = when {
                                isSelectedInMulti -> MaterialTheme.colorScheme.primaryContainer
                                isHoliday -> MaterialTheme.colorScheme.errorContainer
                                isAbsent -> MaterialTheme.colorScheme.tertiaryContainer
                                dayReminders > 0 -> MaterialTheme.colorScheme.secondaryContainer
                                else -> Color.Transparent
                            }

                            val borderModifier = when {
                                isSelectedInMulti -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                isSelectedInSingle -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                else -> Modifier
                            }

                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(2.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(borderModifier)
                                    .background(background)
                                    .combinedClickable(
                                        onClick = {
                                            if (isMultiSelectMode) {
                                                selectedDates = if (date in selectedDates) selectedDates - date else selectedDates + date
                                                if (selectedDates.isEmpty()) isMultiSelectMode = false
                                            } else {
                                                onDateSelected(date)
                                            }
                                        },
                                        onLongClick = {
                                            isMultiSelectMode = true
                                            selectedDates = selectedDates + date
                                        }
                                    )
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isToday || isSelectedInSingle || isSelectedInMulti) FontWeight.Black else FontWeight.Normal,
                                    color = if (date.month == currentMonth.month) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                )
                                val marker = when {
                                    isHoliday -> "H"
                                    isAbsent -> "A"
                                    dayReminders > 0 -> dayReminders.toString()
                                    isOff && date.month == currentMonth.month -> "·"
                                    else -> ""
                                }
                                if (marker.isNotEmpty()) {
                                    Text(
                                        marker,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isHoliday || isAbsent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val selectedOverride = overrideMap[selectedDate.toString()]
        val formattedSelectedDate = remember(selectedDate) { selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())) }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formattedSelectedDate, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (selectedOverride != null) Text("${selectedOverride.kind.lowercase().replaceFirstChar(Char::uppercase)}${selectedOverride.note.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEditOverride, modifier = Modifier.weight(1f)) { Text(if (selectedOverride == null) "Mark off day" else "Edit off day") }
                    Button(onClick = onAddReminder, modifier = Modifier.weight(1f)) { Text("Add reminder") }
                }
            }
        }
        if (selectedReminders.isEmpty()) Text("No reminders on this date.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        selectedReminders.forEach { reminder ->
            StudyReminderCard(
                reminder = reminder,
                subjectName = null,
                onComplete = { onCompleteReminder(reminder) },
                onEdit = { onEditReminder(reminder) },
                onDelete = { onDeleteReminder(reminder) },
                onFocus = { onFocusReminder(reminder.id) }
            )
        }
    }
}

@Composable
private fun DateOverrideDialog(
    date: LocalDate,
    existing: CalendarDateOverride?,
    onDismiss: () -> Unit,
    onSave: (String?, String) -> Unit
) {
    var kind by remember(date, existing) { mutableStateOf(existing?.kind) }
    var note by remember(date, existing) { mutableStateOf(existing?.note.orEmpty()) }
    val formattedDate = remember(date) { date.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("School day · $formattedDate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a date-specific override.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == "HOLIDAY", onClick = { kind = if (kind == "HOLIDAY") null else "HOLIDAY" }, label = { Text("Holiday") })
                    FilterChip(selected = kind == "ABSENT", onClick = { kind = if (kind == "ABSENT") null else "ABSENT" }, label = { Text("Absent") })
                }
                OutlinedTextField(note, { note = it }, label = { Text("Optional note") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(kind, note) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (existing != null) TextButton(onClick = { onSave(null, "") }) { Text("Clear") }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorDialog(
    reminder: Reminder?,
    subjects: List<Subject>,
    defaultLeadMinutes: Int,
    initialDate: LocalDate?,
    onDismiss: () -> Unit,
    onSave: (Reminder) -> Unit
) {
    val context = LocalContext.current
    var title by remember(reminder?.id) { mutableStateOf(reminder?.title.orEmpty()) }
    var type by remember(reminder?.id) {
        mutableStateOf(
            when (reminder?.type) {
                ReminderType.EXAM, ReminderType.TEST -> ReminderType.EXAM
                ReminderType.HOMEWORK -> ReminderType.HOMEWORK
                else -> ReminderType.OTHER
            }
        )
    }
    var subjectId by remember(reminder?.id) { mutableStateOf(reminder?.subjectId) }
    var dueMillis by remember(reminder?.id, initialDate) {
        mutableStateOf(reminder?.dueDateMillis ?: Calendar.getInstance().apply {
            if (initialDate != null) {
                set(Calendar.YEAR, initialDate.year)
                set(Calendar.MONTH, initialDate.monthValue - 1)
                set(Calendar.DAY_OF_MONTH, initialDate.dayOfMonth)
            }
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis)
    }

    // Auto-link state
    var autoLinkedInfo by remember { mutableStateOf<String?>(null) }
    var autoLinkedDayOfWeek by remember { mutableStateOf<Int?>(reminder?.linkedDayOfWeek) }
    var autoLinkedPeriodIndex by remember { mutableStateOf<Int?>(reminder?.linkedPeriodIndex) }
    var autoLinkedShiftType by remember { mutableStateOf<Int?>(reminder?.linkedShiftType) }

    // Alert Lead times state
    val initialAlerts = remember(reminder?.id, reminder?.remindBeforeMinutesListJson, reminder?.remindBeforeMinutes, defaultLeadMinutes) {
        val existing = reminder?.getAlertOffsetsMinutes().orEmpty()
        when {
            existing.isNotEmpty() -> existing
            reminder == null && defaultLeadMinutes > 0 -> listOf(defaultLeadMinutes)
            else -> emptyList()
        }
    }
    var alertTimesList by remember(reminder?.id) {
        mutableStateOf(initialAlerts)
    }
    var newLeadAmount by remember { mutableStateOf("15") }
    var newLeadUnit by remember { mutableStateOf("Minutes") }

    // Dropdown expanded states
    var typeDropdownExpanded by remember { mutableStateOf(false) }
    var subjectDropdownExpanded by remember { mutableStateOf(false) }
    var unitDropdownExpanded by remember { mutableStateOf(false) }

    // Automatic Class Link Effect
    LaunchedEffect(subjectId, dueMillis, subjects) {
        val selectedSubId = subjectId
        if (selectedSubId == null) {
            autoLinkedInfo = null
            autoLinkedDayOfWeek = null
            autoLinkedPeriodIndex = null
            autoLinkedShiftType = null
        } else {
            val targetCalendar = Calendar.getInstance().apply { timeInMillis = dueMillis }
            var dow = targetCalendar.get(Calendar.DAY_OF_WEEK) - 1
            if (dow == 0) dow = 7 // Map Sunday = 7
            val link = withContext(Dispatchers.IO) {
                runCatching {
                    val db = BellTimeApplication.instance.database
                    val activeShift = ShiftRotationEngine.calculateActiveShift(
                        targetDateMillis = dueMillis,
                        shiftRotation = db.shiftRotationDao().getShiftRotationSync()
                    )
                    val schedule = db.scheduleDao().getScheduleForDayAndShiftWithSubjectSync(dow, activeShift)
                    val periodConfigs = db.periodConfigDao().getAllPeriodConfigsSync()
                    val quickShift = db.quickShiftDao().getQuickShiftForDateSync(TimeUtils.getTodayIsoDate(dueMillis))
                    val subjectName = subjects.firstOrNull { it.id == selectedSubId }?.name
                    val item = ReminderScheduleResolver.findClassForSubject(
                        subjectId = selectedSubId,
                        subjectName = subjectName,
                        dayOfWeek = dow,
                        activeShift = activeShift,
                        schedule = schedule,
                        periodConfigs = periodConfigs,
                        quickShift = quickShift
                    )
                    item?.let { Triple(activeShift, it, subjectName) }
                }.getOrNull()
            }

            if (link != null) {
                val (activeShift, matchingSlot, _) = link
                val startTimeMinutes = matchingSlot.startTimeMinutes
                dueMillis = Calendar.getInstance().apply {
                    timeInMillis = dueMillis
                    set(Calendar.HOUR_OF_DAY, startTimeMinutes / 60)
                    set(Calendar.MINUTE, startTimeMinutes % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                autoLinkedDayOfWeek = dow
                autoLinkedPeriodIndex = matchingSlot.periodIndex
                autoLinkedShiftType = activeShift
                val dayName = StudyDayNames.getOrElse(dow - 1) { "Day $dow" }
                val timeStr = TimeUtils.formatMinutesToTime(startTimeMinutes)
                autoLinkedInfo = "⚡ Auto-linked to Shift $activeShift · $dayName Period ${matchingSlot.periodIndex} ($timeStr)"
            } else {
                autoLinkedInfo = null
                autoLinkedDayOfWeek = null
                autoLinkedPeriodIndex = null
                autoLinkedShiftType = null
            }
        }
    }

    fun adjustDate(delta: (Calendar) -> Unit) {
        val calendar = Calendar.getInstance().apply { timeInMillis = dueMillis }
        delta(calendar)
        dueMillis = calendar.timeInMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reminder == null) "New Reminder" else "Edit Reminder", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .height(500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Type Dropdown Menu
                ExposedDropdownMenuBox(
                    expanded = typeDropdownExpanded,
                    onExpandedChange = { typeDropdownExpanded = !typeDropdownExpanded }
                ) {
                    val typeLabel = when (type) {
                        ReminderType.HOMEWORK -> "Homework"
                        ReminderType.EXAM, ReminderType.TEST -> "Exam / Test"
                        else -> "Other / General"
                    }
                    OutlinedTextField(
                        value = typeLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeDropdownExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = typeDropdownExpanded,
                        onDismissRequest = { typeDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Homework") },
                            onClick = { type = ReminderType.HOMEWORK; typeDropdownExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Exam / Test") },
                            onClick = { type = ReminderType.EXAM; typeDropdownExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Other / General") },
                            onClick = { type = ReminderType.OTHER; typeDropdownExpanded = false }
                        )
                    }
                }

                // Subject Dropdown Menu
                ExposedDropdownMenuBox(
                    expanded = subjectDropdownExpanded,
                    onExpandedChange = { subjectDropdownExpanded = !subjectDropdownExpanded }
                ) {
                    val selectedSubName = subjects.firstOrNull { it.id == subjectId }?.name ?: "None / Unlinked"
                    OutlinedTextField(
                        value = selectedSubName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Subject") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectDropdownExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = subjectDropdownExpanded,
                        onDismissRequest = { subjectDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None / Unlinked") },
                            onClick = { subjectId = null; subjectDropdownExpanded = false }
                        )
                        subjects.forEach { subject ->
                            DropdownMenuItem(
                                text = { Text(subject.name) },
                                onClick = { subjectId = subject.id; subjectDropdownExpanded = false }
                            )
                        }
                    }
                }

                // Auto-link Notification Banner
                autoLinkedInfo?.let { banner ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(banner, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }

                // Reminder Date & Time Pickers
                Text("Due Date & Time", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                val formattedDueDate = remember(dueMillis) { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(dueMillis)) }
                val formattedDueTime = remember(dueMillis) { SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(dueMillis)) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val c = Calendar.getInstance().apply { timeInMillis = dueMillis }
                            DatePickerDialog(context, { _, year, month, day ->
                                adjustDate {
                                    it.set(Calendar.YEAR, year)
                                    it.set(Calendar.MONTH, month)
                                    it.set(Calendar.DAY_OF_MONTH, day)
                                }
                            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(formattedDueDate)
                    }
                    OutlinedButton(
                        onClick = {
                            val c = Calendar.getInstance().apply { timeInMillis = dueMillis }
                            TimePickerDialog(context, { _, hour, minute ->
                                adjustDate {
                                    it.set(Calendar.HOUR_OF_DAY, hour)
                                    it.set(Calendar.MINUTE, minute)
                                }
                            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(formattedDueTime)
                    }
                }

                // Remind Me Before Section (Multiple Alert Times Support)
                Text("Remind Me Before", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newLeadAmount,
                        onValueChange = { newLeadAmount = it.filter(Char::isDigit).take(4) },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )

                    ExposedDropdownMenuBox(
                        expanded = unitDropdownExpanded,
                        onExpandedChange = { unitDropdownExpanded = !unitDropdownExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = newLeadUnit,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Unit") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = unitDropdownExpanded,
                            onDismissRequest = { unitDropdownExpanded = false }
                        ) {
                            listOf("Minutes", "Hours", "Days").forEach { unit ->
                                DropdownMenuItem(
                                    text = { Text(unit) },
                                    onClick = { newLeadUnit = unit; unitDropdownExpanded = false }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val amount = newLeadAmount.toIntOrNull() ?: 0
                        if (amount > 0) {
                            val multiplier = when (newLeadUnit.lowercase()) {
                                "hours" -> 60
                                "days" -> 1440
                                else -> 1
                            }
                            val totalMins = amount * multiplier
                            if (totalMins !in alertTimesList) {
                                alertTimesList = (alertTimesList + totalMins).sorted()
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Reminder Time")
                }

                if (alertTimesList.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        alertTimesList.forEach { mins ->
                            FilterChip(
                                selected = true,
                                onClick = { alertTimesList = alertTimesList - mins },
                                label = { Text(formatLead(mins)) },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove alert", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val primaryLead = alertTimesList.firstOrNull() ?: 0
                    val encodedAlerts = Reminder.encodeAlertOffsetsMinutes(alertTimesList)
                    onSave(
                        Reminder(
                            id = reminder?.id ?: 0,
                            subjectId = subjectId,
                            title = title.trim(),
                            type = type,
                            dueDateMillis = dueMillis,
                            isCompleted = reminder?.isCompleted ?: false,
                            focusMinutesLogged = reminder?.focusMinutesLogged ?: 0,
                            remindBeforeMinutes = primaryLead,
                            remindBeforeMinutesListJson = encodedAlerts,
                            customTypeLabel = reminder?.customTypeLabel,
                            linkedDayOfWeek = autoLinkedDayOfWeek,
                            linkedPeriodIndex = autoLinkedPeriodIndex,
                            linkedShiftType = autoLinkedShiftType,
                            note = reminder?.note.orEmpty()
                        )
                    )
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save Reminder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatLead(minutes: Int): String = when {
    minutes >= 10_080 && minutes % 10_080 == 0 -> "${minutes / 10_080} week(s)"
    minutes >= 1_440 && minutes % 1_440 == 0 -> "${minutes / 1_440} day(s)"
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60} hour(s)"
    else -> "$minutes minute(s)"
}

private fun InstantDate(millis: Long): LocalDate = java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
