package com.viknikux.belltime.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.viknikux.belltime.R

@Composable
fun OnboardingFlowScreen(
    activeSchoolDays: Set<Int>,
    onSchoolDayEnabled: (Int, Boolean) -> Unit,
    importScheduleContent: @Composable () -> Unit,
    shiftRotationContent: @Composable () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingExitAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingExitAction?.invoke()
        pendingExitAction = null
    }

    val requestNotificationPermissionThenExit: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingExitAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    var hasBegun by rememberSaveable { mutableStateOf(false) }
    var selectedStep by rememberSaveable { mutableIntStateOf(0) }

    if (!hasBegun) {
        WelcomeToBellTimeScreen(
            onSkip = { requestNotificationPermissionThenExit(onSkip) },
            onBegin = { hasBegun = true }
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(
                    "Set up BellTime",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "Step ${selectedStep + 1} of 3 · ${listOf("Import Schedule", "School days", "Shift rotation")[selectedStep]}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (selectedStep) {
                    0 -> Box(Modifier.fillMaxSize()) { importScheduleContent() }
                    1 -> SchoolDaysStep(activeSchoolDays, onSchoolDayEnabled)
                    else -> Box(Modifier.fillMaxSize()) { shiftRotationContent() }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedStep > 0) {
                    OutlinedButton(
                        onClick = { selectedStep-- },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) { Text("Previous") }
                }
                FilledTonalButton(
                    onClick = { requestNotificationPermissionThenExit(onSkip) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Skip") }
                Button(
                    onClick = { if (selectedStep < 2) selectedStep++ else requestNotificationPermissionThenExit(onFinish) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1.2f).height(52.dp)
                ) {
                    Text(if (selectedStep < 2) "Next" else "Finish Setup", fontWeight = FontWeight.SemiBold)
                }
            }
        }

    }
}

@Composable
private fun WelcomeToBellTimeScreen(onSkip: () -> Unit, onBegin: () -> Unit) {
    val typography = MaterialTheme.typography
    val accent = Color(0xFF9CCBFF)
    val darkScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF003258),
        primaryContainer = Color(0xFF164A70),
        onPrimaryContainer = Color(0xFFD1E4FF),
        background = Color(0xFF0B1016),
        surface = Color(0xFF111820),
        surfaceVariant = Color(0xFF29333D),
        onSurface = Color(0xFFE2E8EF),
        onSurfaceVariant = Color(0xFFBAC8D5)
    )
    MaterialTheme(colorScheme = darkScheme, typography = typography) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.weight(1f))
                Surface(
                    modifier = Modifier.size(176.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.belltime_logo),
                            contentDescription = "BellTime bell and clock",
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
                            modifier = Modifier.size(112.dp)
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    "Welcome to BellTime!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Set up your school schedule and make BellTime yours.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = onSkip,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) { Text("Skip") }
                    Button(
                        onClick = onBegin,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1.5f).height(56.dp)
                    ) { Text("Begin Setup", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun SchoolDaysStep(activeSchoolDays: Set<Int>, onSchoolDayEnabled: (Int, Boolean) -> Unit) {
    val days = listOf(
        1 to "Monday", 2 to "Tuesday", 3 to "Wednesday", 4 to "Thursday",
        5 to "Friday", 6 to "Saturday", 7 to "Sunday"
    )
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("School days", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Choose the days your timetable applies. Weekdays are enabled by default; you can change any day.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        days.forEach { (day, label) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Switch(
                    checked = day in activeSchoolDays,
                    onCheckedChange = { enabled -> onSchoolDayEnabled(day, enabled) }
                )
            }
        }
        Text(
            "You can update this later in Settings → Bell Schedule and days.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
