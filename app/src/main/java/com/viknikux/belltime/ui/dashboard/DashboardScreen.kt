package com.viknikux.belltime.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.Reminder
import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.data.entity.ReminderType
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import com.viknikux.belltime.ui.theme.BellTimeTheme
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.NonSchoolDayStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onNavigateToQuickShift: () -> Unit,
    onNavigateToOnboarding: () -> Unit,
    onToggleReminderCompletion: (Reminder) -> Unit,
    onClearQuickShift: () -> Unit,
    onStartReminderFocus: (Reminder) -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onFocusAction: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val context = LocalContext.current
    val bannerPrefs = remember(context) { context.getSharedPreferences("belltime_ui", android.content.Context.MODE_PRIVATE) }
    var quickShiftBannerDismissed by remember(bannerPrefs) {
        mutableStateOf(bannerPrefs.getBoolean("quickshift_banner_dismissed", false))
    }

    Scaffold(
                modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { DashboardHeader() }

            // The active timer takes the glance card's place on non-school days.
            item {
                val activeFocus = state.focusSession?.takeIf { it.status == "RUNNING" || it.status == "PAUSED" }
                if (state.nonSchoolDayStatus != null && activeFocus != null) {
                    FocusTimerDashboardCard(
                        session = activeFocus,
                        remainingMillis = state.focusRemainingMillis,
                        onAction = onFocusAction,
                        onClick = onNavigateToFocus,
                        nonSchoolStatus = state.nonSchoolDayStatus,
                        nextSchoolDay = (state.periodState as? PeriodState.OffHours)?.schoolStartTomorrowTime
                    )
                } else {
                    LiveGlanceCard(
                        periodState = state.periodState,
                        onNavigateToOnboarding = onNavigateToOnboarding,
                        nonSchoolStatus = state.nonSchoolDayStatus,
                        pendingReminders = state.todaysReminders,
                        onToggleReminderCompletion = onToggleReminderCompletion,
                        onStartReminderFocus = onStartReminderFocus
                    )
                }
            }

            state.focusSession?.takeIf { (it.status == "RUNNING" || it.status == "PAUSED") && state.nonSchoolDayStatus == null }?.let { session ->
                item {
                    FocusTimerDashboardCard(
                        session = session,
                        remainingMillis = state.focusRemainingMillis,
                        onAction = onFocusAction,
                        onClick = onNavigateToFocus
                    )
                }
            }

            if (state.todaysReminders.isNotEmpty()) {
                item {
                    val isNonSchoolOrOffHours = state.nonSchoolDayStatus != null || state.periodState is PeriodState.OffHours
                    Text(
                        text = if (isNonSchoolOrOffHours) "Pending Reminders:" else "Reminders for today:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(state.todaysReminders) { reminderItem ->
                    DashboardReminderCard(
                        reminderItem = reminderItem,
                        onToggleCompletion = { onToggleReminderCompletion(reminderItem.reminder) },
                        onStartFocus = { onStartReminderFocus(reminderItem.reminder) }
                    )
                }
            }

            if (state.nonSchoolDayStatus == null) {
                // Middle Section: Quick Shift Trigger & Active Override Chip
                item {
                    QuickShiftSection(
                        quickShiftActive = state.quickShiftActive,
                        onNavigateToQuickShift = onNavigateToQuickShift,
                        onClearQuickShift = onClearQuickShift,
                        showIntroBanner = !state.hasAnySchedule && !quickShiftBannerDismissed,
                        onDismissBanner = {
                            bannerPrefs.edit().putBoolean("quickshift_banner_dismissed", true).apply()
                            quickShiftBannerDismissed = true
                        }
                    )
                }
            } else if (!state.hasAnySchedule && !quickShiftBannerDismissed) {
                item {
                    QuickShiftSection(
                        quickShiftActive = null,
                        onNavigateToQuickShift = onNavigateToQuickShift,
                        onClearQuickShift = onClearQuickShift,
                        showIntroBanner = true,
                        onDismissBanner = {
                            bannerPrefs.edit().putBoolean("quickshift_banner_dismissed", true).apply()
                            quickShiftBannerDismissed = true
                        }
                    )
                }
            }

            if (state.nonSchoolDayStatus == null) {
            // Bottom Section Header: Remaining Classes
            item {
                Text(
                    text = "Today's Schedule",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (state.todaysSchedule.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No classes scheduled for today",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.todaysSchedule) { itemWithSubject ->
                    val isCurrentClass = state.periodState is PeriodState.InClass &&
                            (state.periodState as PeriodState.InClass).item.id == itemWithSubject.scheduleItem.id
                    ScheduleItemRow(
                        itemWithSubject = itemWithSubject,
                        isCurrentClass = isCurrentClass
                    )
                }
            }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun DashboardHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(48.dp)
                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(id = com.viknikux.belltime.R.drawable.belltime_logo),
                    contentDescription = "BellTime logo",
                    contentScale = ContentScale.FillBounds,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier
                        .size(width = 31.dp, height = 27.dp)
                        .clip(CircleShape)
                )
            }
        }
        Text(
            text = "BellTime",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
    }
}

@Composable
fun LiveGlanceCard(
    periodState: PeriodState,
    onNavigateToOnboarding: () -> Unit,
    nonSchoolStatus: NonSchoolDayStatus? = null,
    pendingReminders: List<DashboardReminderItem> = emptyList(),
    onToggleReminderCompletion: (Reminder) -> Unit = {},
    onStartReminderFocus: (Reminder) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = when (periodState) {
            is PeriodState.InClass -> MaterialTheme.colorScheme.primaryContainer
            is PeriodState.InBreak -> MaterialTheme.colorScheme.tertiaryContainer
            is PeriodState.OffHours -> MaterialTheme.colorScheme.surfaceContainerHigh
            is PeriodState.NoScheduleConfigured -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(500),
        label = "glanceColor"
    )

    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(if (periodState is PeriodState.InClass) 10.dp else 16.dp)
        ) {
            when (periodState) {
                is PeriodState.InClass -> {
                    InClassGlanceContent(inClass = periodState)
                }

                is PeriodState.InBreak -> {
                    InBreakGlanceContent(inBreak = periodState)
                }

                is PeriodState.OffHours -> {
                    OffHoursGlanceContent(
                        offHours = periodState,
                        nonSchoolStatus = nonSchoolStatus,
                        pendingReminders = pendingReminders,
                        onToggleReminderCompletion = onToggleReminderCompletion,
                        onStartReminderFocus = onStartReminderFocus
                    )
                }

                is PeriodState.NoScheduleConfigured -> {
                    NoScheduleGlanceContent(onNavigateToOnboarding = onNavigateToOnboarding)
                }

                // Legacy fallback handling
                is PeriodState.InPeriod -> {
                    val converted = PeriodState.InClass(
                        item = periodState.item,
                        subject = periodState.subject,
                        remainingMinutes = periodState.minutesRemaining,
                        remainingSeconds = 0,
                        elapsedPercentage = periodState.progress
                    )
                    InClassGlanceContent(inClass = converted)
                }

                is PeriodState.BeforeSchool -> {
                    val startMin = PeriodResolver.resolvePeriodTimes(
                        periodState.firstItem.periodNumber,
                        periodState.firstItem.shiftType
                    ).first
                    val converted = PeriodState.OffHours(
                        schoolStartTomorrowTime = TimeUtils.formatMinutesToTime(startMin),
                        nextSchoolDaySubject = periodState.firstSubject?.name,
                        isBeforeSchool = true,
                        minutesUntilStart = periodState.minutesUntilStart
                    )
                    OffHoursGlanceContent(
                        offHours = converted,
                        pendingReminders = pendingReminders,
                        onToggleReminderCompletion = onToggleReminderCompletion,
                        onStartReminderFocus = onStartReminderFocus
                    )
                }

                is PeriodState.AfterSchool -> {
                    val converted = PeriodState.OffHours(
                        schoolStartTomorrowTime = null,
                        nextSchoolDaySubject = periodState.lastSubject?.name,
                        isBeforeSchool = false
                    )
                    OffHoursGlanceContent(
                        offHours = converted,
                        pendingReminders = pendingReminders,
                        onToggleReminderCompletion = onToggleReminderCompletion,
                        onStartReminderFocus = onStartReminderFocus
                    )
                }

                is PeriodState.OffDay -> {
                    OffHoursGlanceContent(
                        offHours = PeriodState.OffHours(null, "No upcoming school day"),
                        pendingReminders = pendingReminders,
                        onToggleReminderCompletion = onToggleReminderCompletion,
                        onStartReminderFocus = onStartReminderFocus
                    )
                }
            }
        }
    }
}

@Composable
private fun InClassGlanceContent(inClass: PeriodState.InClass) {
    val totalSeconds = inClass.remainingMinutes * 60 + inClass.remainingSeconds
    val countdownText = TimeUtils.formatSecondsToFormattedTime(totalSeconds)

    val animatedProgress by animateFloatAsState(
        targetValue = inClass.elapsedPercentage,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "progressAnim"
    )

    // Subject Name & Details
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${inClass.item.periodIndex}. ${inClass.subject?.name ?: "Current Class"}",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!inClass.subject?.classroom.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = inClass.subject?.classroom ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (!inClass.subject?.teacher.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = inClass.subject?.teacher ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }

    // High contrast countdown display
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Remaining",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = countdownText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
            Text(
                text = "${(inClass.elapsedPercentage * 100).toInt()}%",
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
        )
    }

    // Next Class Preview Card
    if (!inClass.nextSubjectName.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = buildList {
                        inClass.nextClassroom?.takeIf(String::isNotBlank)?.let(::add)
                        inClass.nextSubjectName?.takeIf(String::isNotBlank)?.let(::add)
                    }.joinToString(" · "),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )

                if (!inClass.nextStartTime.isNullOrBlank()) {
                    Text(
                        text = inClass.nextStartTime,
                        modifier = Modifier.width(72.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun InBreakGlanceContent(inBreak: PeriodState.InBreak) {
    val totalSeconds = inBreak.remainingMinutes * 60 + inBreak.remainingSeconds
    val countdownText = TimeUtils.formatSecondsToFormattedTime(totalSeconds)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiary
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "BREAK TIME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiary
                )
            }
        }
        Text(
            text = "Recess",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = countdownText,
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
        Text(
            text = "until next period starts",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
        )
    }

    LinearProgressIndicator(
        progress = { inBreak.elapsedPercentage },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape),
        color = MaterialTheme.colorScheme.tertiary,
        trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.2f)
    )

    if (!inBreak.nextSubjectName.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.1f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = buildList {
                        inBreak.nextClassroom?.takeIf(String::isNotBlank)?.let(::add)
                        inBreak.nextSubjectName?.takeIf(String::isNotBlank)?.let(::add)
                    }.joinToString(" · "),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (!inBreak.nextStartTime.isNullOrBlank()) {
                    Text(
                        text = inBreak.nextStartTime,
                        modifier = Modifier.width(72.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun OffHoursGlanceContent(
    offHours: PeriodState.OffHours,
    nonSchoolStatus: NonSchoolDayStatus? = null,
    pendingReminders: List<DashboardReminderItem> = emptyList(),
    onToggleReminderCompletion: (Reminder) -> Unit = {},
    onStartReminderFocus: (Reminder) -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = when {
                    nonSchoolStatus != null -> nonSchoolStatus.title
                    offHours.isBeforeSchool -> "School Starts Soon"
                    else -> "Not in school"
                },
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val desc = when {
                !nonSchoolStatus?.note.isNullOrBlank() -> "${nonSchoolStatus.note} · Next school day: ${offHours.schoolStartTomorrowTime ?: "No upcoming school day"}"
                nonSchoolStatus != null -> "Next school day: ${offHours.schoolStartTomorrowTime ?: "No upcoming school day"}"
                offHours.isBeforeSchool && offHours.schoolStartTomorrowTime != null ->
                    "First class starts at ${offHours.schoolStartTomorrowTime}"
                offHours.isBeforeSchool -> "No class time is configured for today."
                offHours.schoolStartTomorrowTime != null ->
                    "Next school day: ${offHours.schoolStartTomorrowTime}"
                else -> "No upcoming school day is configured."
            }

            Text(
                text = desc,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (pendingReminders.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Pending Reminders (${pendingReminders.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    pendingReminders.take(5).forEach { reminderItem ->
                        val reminder = reminderItem.reminder
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleReminderCompletion(reminder) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = reminder.isCompleted,
                                    onCheckedChange = { onToggleReminderCompletion(reminder) },
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reminder.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (reminder.note.isNotBlank()) {
                                        Text(
                                            text = reminder.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (reminderItem.classPeriodNumber != null) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "P${reminderItem.classPeriodNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (pendingReminders.size > 5) {
                        Text(
                            text = "+ ${pendingReminders.size - 5} more pending reminders",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoScheduleGlanceContent(onNavigateToOnboarding: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Event,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = "Welcome to BellTime!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        Text(
            text = "No timetable configured yet. Use AI Schedule Import or build your timetable to enable automatic bell countdowns.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
        )

        Button(
            onClick = onNavigateToOnboarding,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Import / Create Timetable",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


@Composable
private fun FocusTimerDashboardCard(
    session: FocusSession,
    remainingMillis: Long,
    onAction: (String) -> Unit,
    onClick: () -> Unit,
    nonSchoolStatus: NonSchoolDayStatus? = null,
    nextSchoolDay: String? = null
) {
    val total = session.phaseDurationMillis.coerceAtLeast(1L)
    val elapsedProgress = (1f - remainingMillis.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val countdownText = TimeUtils.formatSecondsToFormattedTime((remainingMillis / 1_000L).toInt())
    val phaseName = when (session.phase) {
        "SHORT_BREAK" -> "Short Break"
        "LONG_BREAK" -> "Long Break"
        else -> "Focus"
    }
    val title = if (session.reminderId != null) session.taskTitle.takeIf(String::isNotBlank) ?: "Focus" else "Focus"
    val subtitle = session.subjectName?.takeIf { it.isNotBlank() && it != title }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    subtitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = phaseName,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            nonSchoolStatus?.let { status ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = status.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (status.note.isNotBlank()) {
                        Text(
                            text = status.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Next school day: ${nextSchoolDay ?: "No upcoming school day"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    )
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = "${(elapsedProgress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            LinearProgressIndicator(
                progress = { elapsedProgress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusGlanceAction(
                    label = "Skip",
                    description = "Skip focus interval",
                    icon = Icons.Rounded.SkipNext,
                    onClick = { onAction("SKIP") }
                )
                FocusGlanceAction(
                    label = if (session.status == "RUNNING") "Pause" else "Play",
                    description = if (session.status == "RUNNING") "Pause focus timer" else "Play focus timer",
                    icon = if (session.status == "RUNNING") Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    onClick = { onAction("TOGGLE") }
                )
                FocusGlanceAction(
                    label = "Stop",
                    description = "Stop focus timer",
                    icon = Icons.Rounded.Stop,
                    onClick = { onAction("STOP") }
                )
            }
        }
    }
}

@Composable
private fun FocusGlanceAction(
    label: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1
        )
    }
}

@Composable
fun QuickShiftSection(
    quickShiftActive: QuickShift?,
    onNavigateToQuickShift: () -> Unit,
    onClearQuickShift: () -> Unit,
    showIntroBanner: Boolean = true,
    onDismissBanner: () -> Unit = {}
) {
    if (quickShiftActive == null && !showIntroBanner) return
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (quickShiftActive != null)
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
            else
                MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (quickShiftActive != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ElectricBolt,
                            contentDescription = "Quick Shift",
                            tint = if (quickShiftActive != null) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column {
                    Text(
                        text = if (quickShiftActive != null) "Active Today Override" else "Quick Shift Adjuster",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (quickShiftActive != null) {
                            val offset = quickShiftActive.quickShiftMinutes
                            when {
                                offset < 0 -> "Classes shortened ${-offset} min each"
                                offset > 0 -> "Classes lengthened $offset min each"
                                else -> "Today's schedule adjusted"
                            }
                        } else {
                            "Shift or modify today's timetable instantly"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (quickShiftActive != null) {
                IconButton(onClick = onClearQuickShift) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Reset Quick Shift",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismissBanner) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Dismiss QuickShift introduction",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onNavigateToQuickShift,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Adjust",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleItemRow(
    itemWithSubject: ResolvedScheduleItemWithSubject,
    isCurrentClass: Boolean
) {
    val item = itemWithSubject.scheduleItem
    val subject = itemWithSubject.subject
    val color = parseHexColor(subject?.colorHex ?: "#3F51B5")

    val hasReminder = itemWithSubject.hasReminderDueToday
    val orangeGlowColor = Color(0xFFFF9800)

    val containerColor = when {
        isCurrentClass -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        hasReminder -> orangeGlowColor.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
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
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period Index Badge with Subject Color Accent
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = color.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${item.periodIndex}.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = color
                    )
                }
            }

            // Subject Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = subject?.name ?: "${item.periodIndex}.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val room = item.classroom.ifBlank { subject?.classroom ?: "" }
                if (room.isNotBlank()) {
                    Text(
                        text = room,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Time range display
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = TimeUtils.formatMinutesToTime(itemWithSubject.startTimeMinutes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = TimeUtils.formatMinutesToTime(itemWithSubject.endTimeMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun DashboardReminderCard(
    reminderItem: DashboardReminderItem,
    onToggleCompletion: () -> Unit,
    onStartFocus: () -> Unit = {}
) {
    val reminder = reminderItem.reminder
    val categoryColor = when (reminder.type) {
        ReminderType.HOMEWORK -> Color(0xFFFF9800)
        ReminderType.EXAM, ReminderType.TEST -> MaterialTheme.colorScheme.error
        ReminderType.OTHER, ReminderType.UNCATEGORIZED, ReminderType.CUSTOM -> MaterialTheme.colorScheme.primary
    }

    val categoryText = when (reminder.type) {
        ReminderType.HOMEWORK -> "HOMEWORK"
        ReminderType.EXAM, ReminderType.TEST -> "EXAM"
        else -> "OTHER"
    }

    val categoryIcon = when (reminder.type) {
        ReminderType.HOMEWORK -> Icons.AutoMirrored.Rounded.Assignment
        ReminderType.EXAM, ReminderType.TEST -> Icons.Rounded.Quiz
        else -> Icons.Rounded.Bookmark
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onStartFocus() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Checkbox(
                checked = reminder.isCompleted,
                onCheckedChange = { onToggleCompletion() },
                colors = CheckboxDefaults.colors(
                    checkedColor = categoryColor
                )
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reminderItem.classPeriodNumber?.let { periodNum ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "$periodNum.",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = categoryColor.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = categoryColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = categoryText,
                                style = MaterialTheme.typography.labelMedium,
                                color = categoryColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (reminder.note.isNotBlank()) {
                    Text(
                        text = reminder.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }

                if (reminder.focusMinutesLogged > 0) {
                    Text(
                        text = "${reminder.focusMinutesLogged} focus minutes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun parseHexColor(colorStr: String): Color {
    return try {
        var clean = colorStr.trim()
        if (!clean.startsWith("#")) clean = "#$clean"
        if (clean.length == 7) clean = "#FF" + clean.substring(1)
        Color(android.graphics.Color.parseColor(clean))
    } catch (e: Exception) {
        Color(0xFF6750A4)
    }
}

// Composables Previews

@Preview(showBackground = true)
@Composable
fun DashboardScreenInClassPreview() {
    BellTimeTheme {
        val sampleMath = Subject(id = 1, name = "Mathematics", colorHex = "#4CAF50", classroom = "Room 204", teacher = "Mr. Smith")
        val sampleItem = ScheduleItem(id = 1, dayOfWeek = 1, subjectId = 1, periodIndex = 1)
        val sampleResolved = PeriodResolver.resolveItem(ScheduleItemWithSubject(sampleItem, sampleMath))
        val inClassState = PeriodState.InClass(
            item = sampleItem,
            subject = sampleMath,
            remainingMinutes = 14,
            remainingSeconds = 32,
            elapsedPercentage = 0.68f,
            nextSubjectName = "Physics",
            nextClassroom = "Lab 108",
            nextStartTime = "08:55 AM"
        )
        DashboardScreen(
            state = DashboardUiState(
                periodState = inClassState,
                activeShift = 1,
                todaysSchedule = listOf(sampleResolved),
                todaysReminders = listOf(
                    DashboardReminderItem(
                        Reminder(id = 1, title = "Math Homework Page 42", type = ReminderType.HOMEWORK, dueDateMillis = System.currentTimeMillis(), note = "Solve exercises 1 to 10"),
                        classPeriodNumber = 1
                    ),
                    DashboardReminderItem(
                        Reminder(id = 2, title = "Physics Midterm Exam", type = ReminderType.EXAM, dueDateMillis = System.currentTimeMillis(), note = "Chapters 1-4 review"),
                        classPeriodNumber = 3
                    )
                )
            ),
            onNavigateToQuickShift = {},
            onNavigateToOnboarding = {},
            onToggleReminderCompletion = {},
            onClearQuickShift = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun DashboardScreenInBreakPreview() {
    BellTimeTheme {
        val inBreakState = PeriodState.InBreak(
            remainingMinutes = 4,
            remainingSeconds = 12,
            elapsedPercentage = 0.5f,
            nextSubjectName = "Chemistry",
            nextClassroom = "Room 302"
        )
        DashboardScreen(
            state = DashboardUiState(
                periodState = inBreakState,
                activeShift = 2,
                todaysSchedule = emptyList()
            ),
            onNavigateToQuickShift = {},
            onNavigateToOnboarding = {},
            onToggleReminderCompletion = {},
            onClearQuickShift = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun DashboardScreenOffHoursPreview() {
    BellTimeTheme {
        val offHoursState = PeriodState.OffHours(
            schoolStartTomorrowTime = null,
            nextSchoolDaySubject = "Mathematics"
        )
        DashboardScreen(
            state = DashboardUiState(
                periodState = offHoursState,
                activeShift = 1,
                todaysSchedule = emptyList()
            ),
            onNavigateToQuickShift = {},
            onNavigateToOnboarding = {},
            onToggleReminderCompletion = {},
            onClearQuickShift = {},
        )
    }
}
