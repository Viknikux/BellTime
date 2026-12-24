package com.viknikux.belltime.ui.focus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.service.FocusTimerService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusTimerScreen(
    initialReminderId: Long? = null,
    onBack: () -> Unit = {},
    showHeader: Boolean = true,
    viewModel: FocusTimerViewModel = viewModel(factory = FocusTimerViewModel.factory()),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val settings = state.settings
    var selectedReminderId by remember { mutableStateOf<Long?>(initialReminderId) }
    var showReminderPicker by remember { mutableStateOf(false) }

    var workText by remember(settings.focusMinutes) { mutableStateOf(settings.focusMinutes.toString()) }
    var shortText by remember(settings.shortBreakMinutes) { mutableStateOf(settings.shortBreakMinutes.toString()) }
    var longText by remember(settings.longBreakMinutes) { mutableStateOf(settings.longBreakMinutes.toString()) }
    var intervalsText by remember(settings.focusIntervalsBeforeLongBreak) { mutableStateOf(settings.focusIntervalsBeforeLongBreak.toString()) }
    var roundsText by remember(settings.focusTargetRounds) { mutableStateOf(settings.focusTargetRounds.toString()) }
    var autoBreaks by remember(settings.focusAutoStartBreaks) { mutableStateOf(settings.focusAutoStartBreaks) }
    var autoWork by remember(settings.focusAutoStartWork) { mutableStateOf(settings.focusAutoStartWork) }
    var alertMethod by remember(settings.focusAlertMethod) { mutableStateOf(settings.focusAlertMethod) }
    var alertTone by remember(settings.focusAlertTone) { mutableStateOf(settings.focusAlertTone) }
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingStart?.invoke()
        pendingStart = null
    }

    LaunchedEffect(state.reminders, initialReminderId, state.session?.reminderId) {
        val sessionReminderId = state.session
            ?.takeIf { it.status == "RUNNING" || it.status == "PAUSED" }
            ?.reminderId
        val linkedReminderId = initialReminderId ?: sessionReminderId
        if (linkedReminderId != null && state.reminders.any { it.id == linkedReminderId }) {
            selectedReminderId = linkedReminderId
        } else if (selectedReminderId != null && state.reminders.none { it.id == selectedReminderId }) {
            selectedReminderId = null
        }
    }

    val activeSession = state.session?.takeIf { it.status == "RUNNING" || it.status == "PAUSED" }
    val selectedReminder = state.reminders.firstOrNull { it.id == selectedReminderId }

    Scaffold(
        topBar = {
            if (showHeader) {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Focus Mode",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showReminderPicker = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Link Reminder",
                            tint = if (selectedReminder != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
            }
        },
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = if (showHeader) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (activeSession != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (showHeader) 20.dp else 0.dp, vertical = if (showHeader) 12.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                        if (!showHeader && selectedReminder == null) {
                            OutlinedButton(
                                onClick = { showReminderPicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Link a reminder")
                            }
                        }

                        selectedReminder?.let { reminder ->
                            OutlinedCard(
                                onClick = { showReminderPicker = true },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Linked Task",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = reminder.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    TextButton(onClick = { selectedReminderId = null }) {
                                        Text("Unlink")
                                    }
                                }
                            }
                        }
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val viewportHeight = maxHeight
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                .heightIn(min = viewportHeight),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ExpressiveActiveFocusSection(
                                session = activeSession,
                                remainingMillis = state.remainingMillis,
                                onAction = viewModel::dispatchAction
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (showHeader) 20.dp else 0.dp, vertical = if (showHeader) 12.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!showHeader && selectedReminder == null) {
                        OutlinedButton(
                            onClick = { showReminderPicker = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Link a reminder")
                        }
                    }

                    selectedReminder?.let { reminder ->
                        OutlinedCard(
                            onClick = { showReminderPicker = true },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Linked Task",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = reminder.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                TextButton(onClick = { selectedReminderId = null }) {
                                    Text("Unlink")
                                }
                            }
                        }
                    }

                    // IDLE TIMER CONFIGURATION VIEW
                    // Quick Presets
                    Text(
                        text = "Timer Presets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "25m Focus" to Pair(25, 5),
                            "50m Focus" to Pair(50, 10),
                            "15m Sprint" to Pair(15, 3)
                        ).forEach { (label, times) ->
                            FilterChip(
                                selected = workText == times.first.toString() && shortText == times.second.toString(),
                                onClick = {
                                    workText = times.first.toString()
                                    shortText = times.second.toString()
                                },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Custom Durations & Cycles",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MinuteField("Focus (min)", workText, { workText = it }, Modifier.weight(1f))
                            MinuteField("Short Break", shortText, { shortText = it }, Modifier.weight(1f))
                            MinuteField("Long Break", longText, { longText = it }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MinuteField("Intervals / Long", intervalsText, { intervalsText = it }, Modifier.weight(1f))
                            MinuteField("Target Rounds", roundsText, { roundsText = it }, Modifier.weight(1f))
                        }
                        ToggleRow("Auto-start breaks", autoBreaks) { autoBreaks = it }
                        ToggleRow("Auto-start next focus", autoWork) { autoWork = it }

                        Text("Alert method when interval ends", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("SOUND" to "Sound", "VIBRATION" to "Vibrate", "VISUAL" to "Visual", "NOTIFICATION" to "Alert").forEach { (method, label) ->
                                FilterChip(
                                    selected = alertMethod == method,
                                    onClick = { alertMethod = method },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                val beginSession: () -> Unit = {
                    viewModel.startSession(
                        subjectId = selectedReminder?.subjectId,
                        taskTitle = selectedReminder?.title ?: "Focus Session",
                        existingReminderId = selectedReminder?.id,
                        createReminder = false,
                        workMinutes = workText.toIntOrNull() ?: 25,
                        shortBreakMinutes = shortText.toIntOrNull() ?: 5,
                        longBreakMinutes = longText.toIntOrNull() ?: 15,
                        intervalsBeforeLongBreak = intervalsText.toIntOrNull() ?: 4,
                        targetRounds = roundsText.toIntOrNull() ?: 4,
                        autoStartBreaks = autoBreaks,
                        autoStartWork = autoWork,
                        alertMethod = alertMethod,
                        alertTone = alertTone
                    )
                }

                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            pendingStart = beginSession
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else beginSession()
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Focus Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            state.session?.takeIf { it.status == "COMPLETE" }?.let { completed ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Focus session completed!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${completed.focusRoundsCompleted} round(s) completed • ${completed.taskTitle}")
                    }
                }
            }
            }
        }
    }

    if (showReminderPicker) {
        AlertDialog(
            onDismissRequest = { showReminderPicker = false },
            title = { Text("Link a reminder to focus") },
            text = {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.reminders.isEmpty()) {
                        Text("No active reminders found. Create one in the Study tab.")
                    }
                    state.reminders.forEach { reminder ->
                        FilterChip(
                            selected = selectedReminderId == reminder.id,
                            onClick = {
                                selectedReminderId = reminder.id
                                showReminderPicker = false
                            },
                            label = { Text(reminder.title, maxLines = 1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedReminderId = null; showReminderPicker = false }) {
                    Text("Unlink / None")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val completedSession = state.session?.takeIf { it.status == "COMPLETE" && it.reminderId != null }
    if (completedSession != null) {
        AlertDialog(
            onDismissRequest = { viewModel.resolveReminderCompletion(markComplete = false, addProgress = false) },
            title = { Text("Session Complete!") },
            text = { Text("Update focus time for ${completedSession.taskTitle}?") },
            confirmButton = {
                Button(onClick = { viewModel.resolveReminderCompletion(markComplete = true) }) {
                    Text("Mark Completed")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.resolveReminderCompletion(markComplete = false) }) { Text("Add Focus Time") }
                    TextButton(onClick = { viewModel.resolveReminderCompletion(markComplete = false, addProgress = false) }) { Text("Later") }
                }
            }
        )
    }
}

@Composable
private fun ExpressiveActiveFocusSection(
    session: FocusSession,
    remainingMillis: Long,
    onAction: (String) -> Unit
) {
    val total = session.phaseDurationMillis.coerceAtLeast(1L)
    val remainingProgress = (remainingMillis.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val min = (remainingMillis / 60_000L).toInt()
    val sec = ((remainingMillis / 1_000L) % 60L).toInt()
    val isRunning = session.status == "RUNNING"

    val phaseLabel = when (session.phase) {
        "SHORT_BREAK" -> "Short Break"
        "LONG_BREAK" -> "Long Break"
        else -> "Focus"
    }

    val infiniteTransition = rememberInfiniteTransition(label = "timerPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // M3 Expressive Timer Ring Container
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(260.dp)
                .graphicsLayer {
                    if (isRunning) {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
                }
        ) {
            val accent = if (session.phase == "FOCUS") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            Canvas(Modifier.fillMaxSize()) {
                val strokeWidth = 14.dp.toPx()
                val inset = strokeWidth / 2f
                val arcTopLeft = Offset(inset, inset)
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val arcStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)

                val strokeWidthPx = strokeWidth
                val radiusPx = arcSize.width / 2f
                val capOffsetDegrees = Math.toDegrees((strokeWidthPx / 2.0) / radiusPx).toFloat()

                // 1. Background Track Ring: full 360-degree circular background track at 15% opacity
                drawArc(
                    color = accent.copy(alpha = 0.15f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = arcStyle
                )

                // 2. Directional Sweep Gradient on Active Arc from tail (~35% opacity) to leading tip (100% opacity)
                val sweepAngle = 360f * remainingProgress
                if (remainingProgress > 0f) {
                    val tailAlpha = 0.35f
                    val gradientOriginAngle = -90f - capOffsetDegrees
                    val totalGradientDegrees = sweepAngle + 2f * capOffsetDegrees
                    val endStop = (totalGradientDegrees / 360f).coerceAtMost(1f)

                    val sweepBrush = if (endStop < 1f) {
                        Brush.sweepGradient(
                            colorStops = arrayOf(
                                0f to accent.copy(alpha = tailAlpha),
                                endStop to accent.copy(alpha = 1f),
                                1f to accent.copy(alpha = 1f)
                            ),
                            center = center
                        )
                    } else {
                        Brush.sweepGradient(
                            colorStops = arrayOf(
                                0f to accent.copy(alpha = tailAlpha),
                                1f to accent.copy(alpha = 1f)
                            ),
                            center = center
                        )
                    }
                    rotate(degrees = gradientOriginAngle, pivot = center) {
                        drawArc(
                            brush = sweepBrush,
                            startAngle = capOffsetDegrees,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = arcStyle
                        )
                    }
                }
            }

            // Center Countdown Content
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (session.phase == "FOCUS") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (session.phase == "FOCUS") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "%02d:%02d".format(min, sec),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = "Round ${session.focusRoundsCompleted + if (session.phase == "FOCUS") 1 else 0}${if (session.targetRounds == 0) " • Continuous" else " of ${session.targetRounds}"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Full-bleed Control Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Skip Button
            OutlinedButton(
                onClick = { onAction(FocusTimerService.ACTION_SKIP) },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(imageVector = Icons.Rounded.SkipNext, contentDescription = "Skip", modifier = Modifier.size(26.dp))
            }

            // Primary Play/Pause Large Action Button
            Button(
                onClick = {
                    onAction(if (isRunning) FocusTimerService.ACTION_PAUSE else FocusTimerService.ACTION_RESUME)
                },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                    contentColor = if (isRunning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.size(72.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isRunning) "Pause" else "Play",
                    modifier = Modifier.size(36.dp)
                )
            }

            // Stop Button
            OutlinedButton(
                onClick = { onAction(FocusTimerService.ACTION_STOP) },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Stop, contentDescription = "Stop", modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun MinuteField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter(Char::isDigit).take(3)) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
