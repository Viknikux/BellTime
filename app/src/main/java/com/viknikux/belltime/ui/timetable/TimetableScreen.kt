package com.viknikux.belltime.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimetableScreen(
    state: TimetableUiState = TimetableUiState(),
    onViewModeChanged: (Int) -> Unit = {},
    onDayOfWeekSelected: (Int) -> Unit = {},
    onShiftFilterSelected: (Int) -> Unit = {},
    onCalendarDateSelected: (String) -> Unit = {},
    onMonthChanged: (Int) -> Unit = {},
    onDeleteSlot: (Long) -> Unit = {},
    onDeleteSubject: (Long) -> Unit = {},
    onSaveSubject: (Subject) -> Unit = {},
    onSaveScheduleSlot: (ScheduleItem) -> Unit = {},
    onSaveCalendarOverride: (String, String?, String) -> Unit = { _, _, _ -> },
    onNavigateToOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri")
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var overrideNote by remember(state.selectedCalendarDateIso, state.selectedDateOverride?.note) {
        mutableStateOf(state.selectedDateOverride?.note.orEmpty())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Timetable & Calendar",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAddSubjectDialog = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = "Add Subject",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSlotDialog = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Period Slot"
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // View Mode Segmented Control
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = state.viewMode == 0,
                    onClick = { onViewModeChanged(0) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(imageVector = Icons.Rounded.ViewWeek, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Weekly View", fontWeight = FontWeight.Bold)
                }

                SegmentedButton(
                    selected = state.viewMode == 1,
                    onClick = { onViewModeChanged(1) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(imageVector = Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Interactive Calendar", fontWeight = FontWeight.Bold)
                }
            }

            if (state.viewMode == 0) {
                // --- WEEKLY VIEW ---
                ScrollableTabRow(
                    selectedTabIndex = (state.selectedDayOfWeek - 1).coerceIn(0, 4),
                    edgePadding = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    days.forEachIndexed { index, day ->
                        val dayNum = index + 1
                        val isSelected = state.selectedDayOfWeek == dayNum
                        Tab(
                            selected = isSelected,
                            onClick = { onDayOfWeekSelected(dayNum) },
                            text = {
                                Text(
                                    text = day,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Shift Filter Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "Active (Shift ${state.activeShift})",
                        1 to "Shift 1",
                        2 to "Shift 2",
                        3 to "All Shifts"
                    ).forEach { (filterVal, label) ->
                        val isSelected = state.selectedShiftFilter == filterVal
                        FilterChip(
                            selected = isSelected,
                            onClick = { onShiftFilterSelected(filterVal) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${days.getOrElse(state.selectedDayOfWeek - 1) { "" }} Schedule",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${state.filteredDayScheduleItems.size} Periods",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (state.filteredDayScheduleItems.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "No Classes Scheduled for ${days.getOrElse(state.selectedDayOfWeek - 1) { "" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Tap '+' to add class slots or use AI Schedule Import to build your full timetable.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = onNavigateToOnboarding,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Open AI Schedule Builder")
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.filteredDayScheduleItems, key = { it.scheduleItem.id }) { itemWithSub ->
                            val item = itemWithSub.scheduleItem
                            val subName = itemWithSub.subject?.name ?: "Subject #${item.subjectId}"
                            val subColor = parseHexColor(itemWithSub.subject?.colorHex ?: "#3F51B5")

                            val hasReminder = itemWithSub.hasReminderDueToday
                            val isToday = state.selectedDayOfWeek == TimeUtils.getBellTimeDayOfWeek()
                            val currentSeconds = TimeUtils.getCurrentSecondsFromMidnight()
                            val isCurrentClass = isToday && (currentSeconds in (itemWithSub.startTimeMinutes * 60)..(itemWithSub.endTimeMinutes * 60))

                            val orangeGlowColor = Color(0xFFFF9800)

                            val containerColor = when {
                                isCurrentClass -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                hasReminder -> orangeGlowColor.copy(alpha = 0.12f)
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }

                            val borderModifier = when {
                                hasReminder -> Modifier.border(
                                    width = 2.dp,
                                    color = orangeGlowColor,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                isCurrentClass -> Modifier.border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                else -> Modifier
                            }

                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = containerColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(borderModifier)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .height(52.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(subColor)
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${item.periodIndex}.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = subName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Text(
                                            text = "${TimeUtils.formatMinutesToTime(itemWithSub.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(itemWithSub.endTimeMinutes)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )

                                        val room = item.classroom.ifBlank { itemWithSub.subject?.classroom ?: "" }
                                        val locationText = listOfNotNull(
                                            room.takeIf { it.isNotBlank() },
                                            itemWithSub.subject?.teacher?.takeIf { it.isNotBlank() }?.let { "Teacher: $it" }
                                        ).joinToString(" • ")

                                        if (locationText.isNotEmpty()) {
                                            Text(
                                                text = locationText,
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
            } else {
                // --- INTERACTIVE CALENDAR GRID VIEW ---
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Month Navigation Header
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { onMonthChanged(-1) }) {
                                    Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous Month")
                                }

                                Text(
                                    text = state.calendarMonthName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                IconButton(onClick = { onMonthChanged(1) }) {
                                    Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next Month")
                                }
                            }
                        }
                    }

                    // 7-Column Calendar Grid Header & Days
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayHeader ->
                                    Text(
                                        text = dayHeader,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(36.dp)
                                    )
                                }
                            }

                            // Calendar Grid Days
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(7),
                                userScrollEnabled = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(state.calendarDays) { dayState ->
                                    val isSelected = dayState.dateIso == state.selectedCalendarDateIso
                                    val isToday = dayState.isToday

                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable { onCalendarDateSelected(dayState.dateIso) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = dayState.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    !dayState.isCurrentMonth -> MaterialTheme.colorScheme.outline
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )

                                            // Indicator dots for saved reminders / homework / exams
                                            if (dayState.hasReminders) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(top = 2.dp)
                                                ) {
                                                    if (dayState.examCount > 0) {
                                                        Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFFE91E63)))
                                                    }
                                                    if (dayState.homeworkCount > 0) {
                                                        Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF4CAF50)))
                                                    }
                                                    if (dayState.otherReminderCount > 0) {
                                                        Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF2196F3)))
                                                    }
                                                }
                                            }
                                            if (dayState.overrideKind != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 2.dp)
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (dayState.overrideKind == "HOLIDAY") Color(0xFFFF9800) else Color(0xFF8E24AA))
                                                )
                                            } else if (dayState.isRecurringOffDay) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 2.dp)
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Selected Date Detail Section
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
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
                                        imageVector = Icons.Rounded.Event,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Schedule & Tasks for ${state.selectedCalendarDateIso}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text("School Day Override", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = state.selectedDateOverride?.kind == "HOLIDAY",
                                        onClick = { onSaveCalendarOverride(state.selectedCalendarDateIso, if (state.selectedDateOverride?.kind == "HOLIDAY") null else "HOLIDAY", overrideNote) },
                                        label = { Text("Holiday") }
                                    )
                                    FilterChip(
                                        selected = state.selectedDateOverride?.kind == "ABSENT",
                                        onClick = { onSaveCalendarOverride(state.selectedCalendarDateIso, if (state.selectedDateOverride?.kind == "ABSENT") null else "ABSENT", overrideNote) },
                                        label = { Text("Absent") }
                                    )
                                }
                                OutlinedTextField(
                                    value = overrideNote,
                                    onValueChange = { overrideNote = it },
                                    label = { Text("Optional note") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (state.selectedDateOverride != null) {
                                    Button(onClick = { onSaveCalendarOverride(state.selectedCalendarDateIso, state.selectedDateOverride.kind, overrideNote) }) {
                                        Text("Save note")
                                    }
                                }

                                // Classes on selected date
                                Text(
                                    text = "Classes (${state.filteredDayScheduleItems.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (state.filteredDayScheduleItems.isEmpty()) {
                                    Text(
                                        text = "No classes scheduled for this day of week.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    state.filteredDayScheduleItems.forEach { itemWithSub ->
                                        val item = itemWithSub.scheduleItem
                                        val subName = itemWithSub.subject?.name ?: "Subject #${item.subjectId}"
                                        val subColor = parseHexColor(itemWithSub.subject?.colorHex ?: "#3F51B5")
                                        val hasReminder = itemWithSub.hasReminderDueToday

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (hasReminder) Color(0xFFFF9800) else subColor))
                                            Text(
                                                text = "P${item.periodIndex}: $subName",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "(${TimeUtils.formatMinutesToTime(itemWithSub.startTimeMinutes)} - ${TimeUtils.formatMinutesToTime(itemWithSub.endTimeMinutes)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Tasks/Reminders on selected date
                                Text(
                                    text = "Reminders & Exams (${state.selectedDateReminders.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (state.selectedDateReminders.isEmpty()) {
                                    Text(
                                        text = "No reminders or exams recorded for this date.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    state.selectedDateReminders.forEach { reminder ->
                                        val icon = when (reminder.type) {
                                            ReminderType.EXAM -> Icons.Rounded.Event
                                            ReminderType.HOMEWORK -> Icons.AutoMirrored.Rounded.Assignment
                                            else -> Icons.Rounded.Schedule
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                            Text(
                                                text = reminder.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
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
    }

    // Add Period Slot Dialog
    if (showAddSlotDialog) {
        AddSlotDialog(
            subjects = state.allSubjects,
            onDismiss = { showAddSlotDialog = false },
            onConfirm = { slot ->
                onSaveScheduleSlot(slot)
                showAddSlotDialog = false
            }
        )
    }

    // Add Subject Dialog
    if (showAddSubjectDialog) {
        AddSubjectDialog(
            onDismiss = { showAddSubjectDialog = false },
            onConfirm = { subject ->
                onSaveSubject(subject)
                showAddSubjectDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSlotDialog(
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onConfirm: (ScheduleItem) -> Unit
) {
    val daysOfWeek = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var selectedSubjectId by remember { mutableStateOf(subjects.firstOrNull()?.id ?: 1L) }
    var dayOfWeek by remember { mutableIntStateOf(1) }
    var periodIndex by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Schedule Period") },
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    daysOfWeek.forEachIndexed { idx, day ->
                        val dNum = idx + 1
                        FilterChip(
                            selected = dayOfWeek == dNum,
                            onClick = { dayOfWeek = dNum },
                            label = {
                                Text(
                                    text = day,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        ScheduleItem(
                            dayOfWeek = dayOfWeek,
                            subjectId = selectedSubjectId,
                            periodIndex = periodIndex
                        )
                    )
                }
            ) {
                Text("Add Period")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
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
                val parsedColor = parseHexColor(hex)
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
                val previewColor = parseHexColor(selectedHex)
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
private fun AddSubjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (Subject) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var classroom by remember { mutableStateOf("") }
    var teacher by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#3F51B5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Subject") },
        text = {
            Column(Modifier.height(380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Subject Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = classroom,
                    onValueChange = { classroom = it },
                    label = { Text("Classroom / Location Tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Teacher Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ColorPickerSection(selectedHex = color, onColorSelected = { color = it })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(
                            Subject(
                                name = name.trim(),
                                colorHex = color.trim().ifBlank { "#3F51B5" },
                                classroom = classroom.trim(),
                                teacher = teacher.trim()
                            )
                        )
                    }
                }
            ) {
                Text("Save Subject")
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
fun TimetableScreenWeeklyPreview() {
    BellTimeTheme {
        val item1 = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1)
        val item2 = ScheduleItem(id = 2, dayOfWeek = 1, subjectId = 2, periodIndex = 2)
        val sub1 = Subject(id = 1, name = "Mathematics", colorHex = "#4CAF50", classroom = "Room 101", teacher = "Mr. Smith")
        val sub2 = Subject(id = 2, name = "Physics", colorHex = "#2196F3", classroom = "Lab 3", teacher = "Dr. Johnson")
        TimetableScreen(
            state = TimetableUiState(
                viewMode = 0,
                filteredDayScheduleItems = listOf(
                    PeriodResolver.resolveItem(ScheduleItemWithSubject(item1, sub1)),
                    PeriodResolver.resolveItem(ScheduleItemWithSubject(item2, sub2))
                )
            )
        )
    }
}

@Preview(showBackground = true)
@Composable
fun TimetableScreenCalendarPreview() {
    BellTimeTheme {
        TimetableScreen(
            state = TimetableUiState(
                viewMode = 1,
                calendarMonthName = "May 2025"
            )
        )
    }
}
