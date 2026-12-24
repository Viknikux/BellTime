package com.viknikux.belltime.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.viknikux.belltime.R

private enum class Page {
    WELCOME, CHOICE, MANUAL_HUB, AI_IMPORT, TIMETABLE, BELL_SCHEDULE, SHIFT_ROTATION, HOLIDAYS_BREAKS, PERSONALISATION
}

@Composable
fun OnboardingFlowScreen(
    hasConfiguredTimetable: Boolean,
    hasBellSchedule: Boolean,
    aiImportContent: @Composable () -> Unit,
    timetableSetupContent: @Composable () -> Unit,
    bellScheduleContent: @Composable (onBack: () -> Unit) -> Unit,
    shiftRotationContent: @Composable (onBack: () -> Unit) -> Unit,
    holidaysBreaksContent: @Composable (onBack: () -> Unit) -> Unit,
    personalisationContent: @Composable (onBack: () -> Unit) -> Unit,
    onChooseBackupImport: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var page by rememberSaveable { mutableStateOf(Page.WELCOME.name) }
    val currentPage = runCatching { Page.valueOf(page) }.getOrDefault(Page.WELCOME)

    fun goBack() {
        page = when (currentPage) {
            Page.WELCOME -> Page.WELCOME.name
            Page.CHOICE -> Page.WELCOME.name
            Page.MANUAL_HUB -> Page.CHOICE.name
            Page.AI_IMPORT -> Page.CHOICE.name
            else -> Page.MANUAL_HUB.name
        }
    }

    BackHandler {
        if (currentPage == Page.WELCOME || currentPage == Page.CHOICE) onSkip() else goBack()
    }

    var bottomBarOffsetPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val maxOffsetPx = with(density) { 90.dp.toPx() }

    LaunchedEffect(currentPage) {
        bottomBarOffsetPx = 0f
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -4f) {
                    bottomBarOffsetPx = (bottomBarOffsetPx - available.y * 1.2f).coerceAtMost(maxOffsetPx)
                } else if (available.y > 4f) {
                    bottomBarOffsetPx = (bottomBarOffsetPx - available.y * 1.2f).coerceAtLeast(0f)
                }
                return Offset.Zero
            }
        }
    }

    val animatedBottomBarOffset by animateFloatAsState(
        targetValue = bottomBarOffsetPx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bottomBarOffset"
    )

    val title = when (currentPage) {
        Page.WELCOME -> "Welcome to BellTime!"
        Page.CHOICE -> "Set up BellTime"
        Page.MANUAL_HUB -> "Manual Setup"
        Page.AI_IMPORT -> "AI Schedule Import"
        Page.TIMETABLE -> "Timetable Setup"
        Page.BELL_SCHEDULE -> "Bell Schedule and Days"
        Page.SHIFT_ROTATION -> "Shift Rotation Setup"
        Page.HOLIDAYS_BREAKS -> "Holidays and Breaks"
        Page.PERSONALISATION -> "Personalisation"
    }

    val isEmbeddedSettingsPage = currentPage in setOf(
        Page.TIMETABLE,
        Page.BELL_SCHEDULE,
        Page.SHIFT_ROTATION,
        Page.HOLIDAYS_BREAKS,
        Page.PERSONALISATION,
        Page.AI_IMPORT
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .nestedScroll(nestedScrollConnection),
        verticalArrangement = Arrangement.spacedBy(if (isEmbeddedSettingsPage) 4.dp else 12.dp)
    ) {
        if (currentPage != Page.WELCOME) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentPage != Page.CHOICE) {
                    IconButton(onClick = ::goBack, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when (currentPage) {
                            Page.CHOICE -> "Choose how you want to add your school schedule."
                            Page.MANUAL_HUB -> "Open a setup area, then return here to continue."
                            else -> "Setup changes are saved as you make them."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally { width -> width } + fadeIn(tween(300))).togetherWith(
                            slideOutHorizontally { width -> -width } + fadeOut(tween(300))
                        )
                    } else {
                        (slideInHorizontally { width -> -width } + fadeIn(tween(300))).togetherWith(
                            slideOutHorizontally { width -> width } + fadeOut(tween(300))
                        )
                    }
                },
                label = "OnboardingPageTransition"
            ) { targetPage ->
                when (targetPage) {
                    Page.WELCOME -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.belltime_logo),
                            contentDescription = "BellTime Logo",
                            modifier = Modifier.size(120.dp)
                        )
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "Welcome to BellTime!",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Your intelligent timetable, schedule, and study focus companion.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(Modifier.height(36.dp))
                        Button(
                            onClick = { page = Page.CHOICE.name },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = "Get Started",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onSkip) {
                            Text("Skip for now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Page.CHOICE -> Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SetupOptionCard(
                            title = "AI Automatic Schedule Import",
                            description = "Import a timetable from a picture, document, or prepared schedule data.",
                            icon = Icons.Rounded.UploadFile,
                            onClick = { page = Page.AI_IMPORT.name }
                        )
                        SetupOptionCard(
                            title = "Manual Setup",
                            description = "Build a timetable and configure BellTime using the existing settings screens.",
                            icon = Icons.Rounded.Schedule,
                            onClick = { page = Page.MANUAL_HUB.name }
                        )
                        SetupOptionCard(
                            title = ".btb Backup Import",
                            description = "Choose a BellTime backup file and restore it directly.",
                            icon = Icons.Rounded.Backup,
                            onClick = onChooseBackupImport
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "You can skip setup and return to it any time from the Glance screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        )
                    }

                    Page.MANUAL_HUB -> Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SetupCategoryCard("Timetable Setup", "Required", "Add subjects and their slots for each school day.", Icons.Rounded.CalendarMonth) {
                            page = Page.TIMETABLE.name
                        }
                        SetupCategoryCard("Bell Schedule and Days", "Required", "Set master period times and active school days.", Icons.Rounded.Schedule) {
                            page = Page.BELL_SCHEDULE.name
                        }
                        SetupCategoryCard("Shift Rotation Setup", "Recommended", "Choose the starting shift and configure rotation dates.", Icons.Rounded.Repeat) {
                            page = Page.SHIFT_ROTATION.name
                        }
                        SetupCategoryCard("Holidays and Breaks", "Recommended", "Add school breaks and permanent holiday dates.", Icons.Rounded.Event) {
                            page = Page.HOLIDAYS_BREAKS.name
                        }
                        SetupCategoryCard("Personalisation", "Optional", "Choose the app appearance and display preferences.", Icons.Rounded.Palette) {
                            page = Page.PERSONALISATION.name
                        }
                        Text(
                            "${if (hasConfiguredTimetable) "Timetable added" else "Timetable not set up yet"} · ${if (hasBellSchedule) "Bell schedule added" else "Bell schedule not set up yet"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }

                    else -> when (targetPage) {
                        Page.AI_IMPORT -> aiImportContent()
                        Page.TIMETABLE -> timetableSetupContent()
                        Page.BELL_SCHEDULE -> bellScheduleContent(::goBack)
                        Page.SHIFT_ROTATION -> shiftRotationContent(::goBack)
                        Page.HOLIDAYS_BREAKS -> holidaysBreaksContent(::goBack)
                        Page.PERSONALISATION -> personalisationContent(::goBack)
                        else -> Unit
                    }
                }
            }
        }

        if (currentPage == Page.CHOICE || currentPage == Page.MANUAL_HUB) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .graphicsLayer { translationY = animatedBottomBarOffset },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentPage == Page.CHOICE) {
                    FilledTonalButton(onClick = onSkip, modifier = Modifier.weight(1f), shape = CircleShape) {
                        Text("Skip Setup")
                    }
                } else {
                    OutlinedButton(onClick = ::goBack, modifier = Modifier.weight(1f), shape = CircleShape) {
                        Text("Back")
                    }
                    Button(onClick = onFinish, modifier = Modifier.weight(1.3f), shape = CircleShape) {
                        Text("Finish Setup", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(12.dp).size(24.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SetupCategoryCard(
    title: String,
    badge: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
