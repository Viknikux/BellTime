package com.viknikux.belltime.ui.settings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.viknikux.belltime.BellTimeApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val weekdayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val calendarWeekdays = listOf(
    Calendar.MONDAY,
    Calendar.TUESDAY,
    Calendar.WEDNESDAY,
    Calendar.THURSDAY,
    Calendar.FRIDAY,
    Calendar.SATURDAY,
    Calendar.SUNDAY
)

private data class DeveloperUsageStats(
    val coldOpens: Int = 0,
    val warmOpens: Int = 0,
    val activeDays: Int = 0,
    val remindersCompleted: Int = 0,
    val remindersTotal: Int = 0,
    val focusSessions: Int = 0,
    val focusMinutes: Int = 0,
    val absentDays: Int = 0
)

@Composable
fun DeveloperModeScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clockState by DeveloperClock.state.collectAsStateWithLifecycle()
    var selectedMillis by remember { mutableLongStateOf(DeveloperClock.nowMillis()) }
    var dayMenuExpanded by remember { mutableStateOf(false) }
    var usageStats by remember { mutableStateOf(DeveloperUsageStats()) }
    var statsLoadFailed by remember { mutableStateOf(false) }

    LaunchedEffect(clockState) {
        selectedMillis = DeveloperClock.nowMillis()
    }

    LaunchedEffect(clockState.developerModeEnabled) {
        if (clockState.developerModeEnabled) {
            try {
                usageStats = withContext(Dispatchers.IO) {
                    val db = BellTimeApplication.instance.database
                    val opens = db.dailyUsageStatDao().getAllSync()
                    val reminders = db.reminderDao().getAllRemindersSync()
                    val focus = db.focusSessionHistoryDao().getAllSync()
                    val absentDays = db.calendarDateOverrideDao().getAllSync().count { it.kind.equals("ABSENT", ignoreCase = true) }
                    DeveloperUsageStats(
                        coldOpens = opens.sumOf { it.openCount.coerceAtLeast(0) },
                        warmOpens = opens.sumOf { it.warmOpenCount.coerceAtLeast(0) },
                        activeDays = opens.count { it.openCount > 0 || it.warmOpenCount > 0 },
                        remindersCompleted = reminders.count { it.isCompleted },
                        remindersTotal = reminders.size,
                        focusSessions = focus.size,
                        focusMinutes = focus.sumOf { it.focusMinutes.coerceAtLeast(0) },
                        absentDays = absentDays
                    )
                }
                statsLoadFailed = false
            } catch (_: Exception) {
                statsLoadFailed = true
            }
        }
    }

    val selectedCalendar = Calendar.getInstance().apply { timeInMillis = selectedMillis }
    val dateLabel = remember(selectedMillis) {
        SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(selectedMillis))
    }
    val timeLabel = remember(selectedMillis) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(selectedMillis))
    }
    val selectedDay = TimeUtils.getBellTimeDayOfWeekAt(selectedMillis)

    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Developer Mode", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Developer mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Use a simulated date, time, and weekday to test the timetable, shift rotation, calendar, and live widget.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Developer mode", fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = clockState.developerModeEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) DeveloperClock.enableDeveloperMode()
                                else {
                                    DeveloperClock.disableDeveloperMode()
                                    onBack()
                                }
                                GlanceUpdateReceiver.enqueueUpdate(context)
                            }
                        )
                    }
                    if (clockState.developerModeEnabled) {
                        Text(
                            if (clockState.enabled) "Simulation active" else "Using device date and time",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (clockState.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (clockState.developerModeEnabled) Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Test date and time", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        selectedMillis = Calendar.getInstance().apply {
                                            timeInMillis = selectedMillis
                                            set(Calendar.YEAR, year)
                                            set(Calendar.MONTH, month)
                                            set(Calendar.DAY_OF_MONTH, day)
                                            set(Calendar.SECOND, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }.timeInMillis
                                    },
                                    selectedCalendar.get(Calendar.YEAR),
                                    selectedCalendar.get(Calendar.MONTH),
                                    selectedCalendar.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(dateLabel, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        selectedMillis = Calendar.getInstance().apply {
                                            timeInMillis = selectedMillis
                                            set(Calendar.HOUR_OF_DAY, hour)
                                            set(Calendar.MINUTE, minute)
                                            set(Calendar.SECOND, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }.timeInMillis
                                    },
                                    selectedCalendar.get(Calendar.HOUR_OF_DAY),
                                    selectedCalendar.get(Calendar.MINUTE),
                                    DateFormat.is24HourFormat(context)
                                ).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(timeLabel)
                        }
                    }

                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { dayMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Weekday: ${weekdayNames[selectedDay - 1]}")
                        }
                        DropdownMenu(expanded = dayMenuExpanded, onDismissRequest = { dayMenuExpanded = false }) {
                            weekdayNames.forEachIndexed { index, name ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        val calendar = Calendar.getInstance().apply { timeInMillis = selectedMillis }
                                        val target = calendarWeekdays[index]
                                        val delta = (target - calendar.get(Calendar.DAY_OF_WEEK) + 7) % 7
                                        calendar.add(Calendar.DAY_OF_YEAR, delta)
                                        selectedMillis = calendar.timeInMillis
                                        dayMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            DeveloperClock.setSimulation(selectedMillis)
                            GlanceUpdateReceiver.enqueueUpdate(context)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (clockState.enabled) "Update simulated time" else "Start simulation")
                    }
                    if (clockState.enabled) {
                        OutlinedButton(
                            onClick = {
                                DeveloperClock.useDeviceTime()
                                GlanceUpdateReceiver.enqueueUpdate(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Use device time")
                        }
                    }
                }
            }

            if (clockState.developerModeEnabled) Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Usage stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Saved on this device and included with personal data backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (statsLoadFailed) {
                        Text("Usage stats could not be loaded.", color = MaterialTheme.colorScheme.error)
                    } else {
                        DeveloperStatRow("Cold opens", usageStats.coldOpens.toString())
                        DeveloperStatRow("Warm opens", usageStats.warmOpens.toString())
                        DeveloperStatRow("Total opens", (usageStats.coldOpens + usageStats.warmOpens).toString())
                        DeveloperStatRow("Days used", usageStats.activeDays.toString())
                        DeveloperStatRow("Days marked absent", usageStats.absentDays.toString())
                        DeveloperStatRow("Reminders completed", "${usageStats.remindersCompleted} / ${usageStats.remindersTotal}")
                        DeveloperStatRow("Focus sessions", usageStats.focusSessions.toString())
                        DeveloperStatRow("Total focus time", "${usageStats.focusMinutes / 60}h ${usageStats.focusMinutes % 60}m")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
