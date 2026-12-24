package com.viknikux.belltime.widget

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.ColorFilter
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.viknikux.belltime.R
import com.viknikux.belltime.BellTimeApplication
import com.viknikux.belltime.MainActivity
import com.viknikux.belltime.data.entity.AppSettings
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.util.DeveloperClock
import com.viknikux.belltime.util.QuickShiftScheduleResolver
import com.viknikux.belltime.util.SchoolDayStatusResolver
import com.viknikux.belltime.util.ShiftRotationEngine
import com.viknikux.belltime.util.TimeUtils
import com.viknikux.belltime.util.NextSchoolDayResolver
import com.viknikux.belltime.util.NextSchoolStart
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import java.time.Instant
import java.time.ZoneId
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "BellTimeWidget"

private data class WidgetUpcomingClass(
    val subjectName: String,
    val classroom: String?,
    val teacherName: String?,
    val periodNumber: Int?,
    val startTime: String,
    val dayLabel: String
)

internal data class WidgetReminder(
    val title: String,
    val subjectName: String?,
    val dueDateMillis: Long
)

private data class LiveWidgetSnapshot(
    val settings: AppSettings = AppSettings(),
    val periodState: PeriodState = PeriodState.NoScheduleConfigured,
    val upcomingClass: WidgetUpcomingClass? = null,
    val upcomingReminders: List<WidgetReminder> = emptyList(),
    val countdownEndAtMillis: Long? = null,
    val transitionAtMillis: Long? = null,
    val offSchoolTitle: String? = null,
    val offSchoolNote: String? = null
)

class BellTimeWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 110.dp), // 2x2
            DpSize(250.dp, 110.dp), // 4x2
            DpSize(250.dp, 250.dp)  // 4x4
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = try {
            withTimeoutOrNull(8_000L) { loadSnapshot(context) }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            Log.e(TAG, "Unable to load live widget data", error)
            null
        }
        if (snapshot == null) {
            WidgetSyncGuard.hideAndNotify(context)
            provideContent { Box(modifier = GlanceModifier.fillMaxSize()) {} }
            return
        }
        WidgetSyncGuard.recovered(context)

        provideContent {
            GlanceTheme {
                LiveCountdownWidget(snapshot)
            }
        }
    }

    private suspend fun loadSnapshot(context: Context): LiveWidgetSnapshot {
        val app = context.applicationContext as? BellTimeApplication
        val database = app?.database ?: com.viknikux.belltime.data.database.BellTimeDatabase.getDatabase(context.applicationContext)
        val settings = database.appSettingsDao().getSettingsSync() ?: AppSettings()
        val now = DeveloperClock.nowMillis()
        val realNow = System.currentTimeMillis()
        val reminders = runCatching {
            database.reminderDao().getAllRemindersSync()
        }.getOrDefault(emptyList())
            .filterNot { it.isCompleted }
            .sortedBy { it.dueDateMillis }
        val subjectsById = runCatching {
            database.subjectDao().getAllSubjectsSync()
        }.getOrDefault(emptyList()).associateBy { it.id }
        val upcomingReminders = reminders.take(6).map { reminder ->
            WidgetReminder(
                title = reminder.title,
                subjectName = reminder.subjectId?.let(subjectsById::get)?.name,
                dueDateMillis = reminder.dueDateMillis
            )
        }
        val todayIso = TimeUtils.getTodayIsoDate(now)
        val todayDow = TimeUtils.getBellTimeDayOfWeekAt(now)
        val schoolDays = settings.activeSchoolDays.split(',')
            .mapNotNull(String::toIntOrNull)
            .filter { it in 1..7 }
            .toSet()
            .ifEmpty { setOf(1, 2, 3, 4, 5) }
        val dateOverride = database.calendarDateOverrideDao().getForDate(todayIso)
        val allOverrides = database.calendarDateOverrideDao().getAllSync()
        val rotation = database.shiftRotationDao().getShiftRotationSync()
        val allScheduleItems = database.scheduleDao().getAllScheduleItemsWithSubjectSync()
        val periodConfigs = database.periodConfigDao().getAllPeriodConfigsSync()
        val quickShifts = database.quickShiftDao().getAllQuickShiftsSync()
        val nextSchoolStart = NextSchoolDayResolver.resolve(
            nowMillis = now,
            scheduleItems = allScheduleItems,
            periodConfigs = periodConfigs,
            shiftRotation = rotation,
            quickShifts = quickShifts,
            activeDays = schoolDays,
            dateOverrides = allOverrides,
            winterBreakStartIso = settings.winterBreakStartIso,
            winterBreakEndIso = settings.winterBreakEndIso,
            summerBreakStartIso = settings.summerBreakStartIso,
            summerBreakEndIso = settings.summerBreakEndIso,
            permanentHolidays = settings.permanentHolidays
        )
        val nonSchoolStatus = SchoolDayStatusResolver.resolve(
            dayOfWeek = todayDow,
            activeDays = schoolDays,
            override = dateOverride,
            dateIso = todayIso,
            winterBreakStartIso = settings.winterBreakStartIso,
            winterBreakEndIso = settings.winterBreakEndIso,
            summerBreakStartIso = settings.summerBreakStartIso,
            summerBreakEndIso = settings.summerBreakEndIso,
            permanentHolidays = settings.permanentHolidays
        )

        if (nonSchoolStatus != null) {
            val nextSchoolTransition = nextSchoolStart?.toWallClockMillis(now, realNow)
            val transition = nextSchoolTransition?.takeIf { it > realNow }
            val snapshot = LiveWidgetSnapshot(
                settings = settings,
                periodState = PeriodState.OffHours(
                    schoolStartTomorrowTime = nextSchoolStart?.displayText,
                    nextSchoolDaySubject = nonSchoolStatus.title
                ),
                upcomingClass = nextSchoolStart?.toWidgetUpcomingClass(),
                upcomingReminders = upcomingReminders,
                transitionAtMillis = transition,
                offSchoolTitle = nonSchoolStatus.title,
                offSchoolNote = nonSchoolStatus.note.takeIf(String::isNotBlank)
            )
            WidgetSyncGuard.recordNextClass(
                context,
                nextSchoolStart?.subjectName,
                nextSchoolStart?.classroom,
                nextSchoolStart?.startTime
            )
            GlanceUpdateReceiver.scheduleWidgetTransition(context, transition)
            GlanceUpdateReceiver.scheduleWidgetProgressTick(context, active = false)
            return snapshot
        }

        val activeShift = ShiftRotationEngine.calculateActiveShift(now, rotation)
        val baseItems = allScheduleItems.filter { item ->
            val slot = item.scheduleItem
            slot.dayOfWeek == todayDow && (slot.shiftType == 0 || slot.shiftType == activeShift)
        }
        val quickShift = quickShifts.firstOrNull { it.dateIso == todayIso }
        val resolvedItems = QuickShiftScheduleResolver.resolveItems(
            baseItems = baseItems,
            periodConfigs = periodConfigs,
            quickShift = quickShift,
            activeShiftType = activeShift
        )
        val periodState = TimeUtils.determineDetailedPeriodStateResolved(
            resolvedItems = resolvedItems,
            currentSeconds = TimeUtils.getCurrentSecondsFromMidnight(now),
            isDatabaseEmpty = baseItems.isEmpty() && resolvedItems.isEmpty()
        )
        val periodStateWithNextSchool = if (periodState is PeriodState.OffHours && !periodState.isBeforeSchool) {
            periodState.copy(
                schoolStartTomorrowTime = nextSchoolStart?.displayText,
                nextSchoolDaySubject = nextSchoolStart?.subjectName ?: "No upcoming school day"
            )
        } else periodState
        val upcomingClass = when {
            periodState is PeriodState.OffHours && periodState.isBeforeSchool ->
                resolvedItems.minByOrNull { it.startTimeMinutes }?.toWidgetUpcomingClass("Today")
            periodState is PeriodState.OffHours -> nextSchoolStart?.toWidgetUpcomingClass()
            else -> null
        }
        val zone = ZoneId.systemDefault()
        val simulatedDayStart = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val scheduleTransitionSimulated = when (periodState) {
            is PeriodState.InClass -> {
                val matched = resolvedItems.firstOrNull {
                    it.periodIndex == periodState.item.periodIndex &&
                        it.scheduleItem.subjectId == periodState.item.subjectId
                } ?: resolvedItems.firstOrNull { it.scheduleItem.id == periodState.item.id && it.scheduleItem.id > 0L }
                matched?.let { simulatedDayStart + it.endTimeMinutes * 60_000L }
                    ?: (now + (periodState.remainingMinutes * 60 + periodState.remainingSeconds).coerceAtLeast(0) * 1_000L)
            }
            is PeriodState.InBreak -> {
                val next = periodState.nextItem
                val matched = next?.let { target ->
                    resolvedItems.firstOrNull {
                        it.periodIndex == target.periodIndex && it.scheduleItem.subjectId == target.subjectId
                    } ?: resolvedItems.firstOrNull { it.scheduleItem.id == target.id && it.scheduleItem.id > 0L }
                }
                matched?.let { simulatedDayStart + it.startTimeMinutes * 60_000L }
                    ?: (now + (periodState.remainingMinutes * 60 + periodState.remainingSeconds).coerceAtLeast(0) * 1_000L)
            }
            is PeriodState.OffHours -> if (periodState.isBeforeSchool) {
                resolvedItems.minByOrNull { it.startTimeMinutes }
                    ?.let { simulatedDayStart + it.startTimeMinutes * 60_000L }
            } else null
            else -> null
        }
        val dayScheduleJson = org.json.JSONArray().apply {
            resolvedItems.sortedBy { it.startTimeMinutes }.forEach { item ->
                put(org.json.JSONObject().apply {
                    put("periodIndex", item.periodIndex)
                    put("subject", item.subject?.name.orEmpty())
                    put("room", item.scheduleItem.classroom.ifBlank { item.subject?.classroom.orEmpty() })
                    put("startMin", item.startTimeMinutes)
                    put("endMin", item.endTimeMinutes)
                })
            }
        }.toString()
        WidgetSyncGuard.recordDaySchedule(context, dayScheduleJson)
        val scheduleTransitionWall = scheduleTransitionSimulated?.let { realNow + (it - now) }
            ?: nextSchoolStart?.toWallClockMillis(now, realNow)
        val transition = scheduleTransitionWall?.takeIf { it > realNow }
        val progressActive = periodState is PeriodState.InClass || periodState is PeriodState.InBreak
        val snapshot = LiveWidgetSnapshot(
            settings = settings,
            periodState = periodStateWithNextSchool,
            upcomingClass = upcomingClass,
            upcomingReminders = upcomingReminders,
            countdownEndAtMillis = when {
                periodState is PeriodState.InClass || periodState is PeriodState.InBreak -> transition
                periodState is PeriodState.OffHours && periodState.isBeforeSchool -> transition
                else -> null
            },
            transitionAtMillis = transition
        )
        val (nextSub, nextRoom, nextStart) = when (periodState) {
            is PeriodState.InClass -> Triple(periodState.nextSubjectName, periodState.nextClassroom, periodState.nextStartTime)
            is PeriodState.InBreak -> Triple(periodState.nextSubjectName, periodState.nextClassroom, periodState.nextStartTime)
            else -> Triple(upcomingClass?.subjectName, upcomingClass?.classroom, upcomingClass?.startTime)
        }
        WidgetSyncGuard.recordNextClass(context, nextSub, nextRoom, nextStart)
        GlanceUpdateReceiver.scheduleWidgetTransition(context, transition)
        GlanceUpdateReceiver.scheduleWidgetProgressTick(context, active = progressActive)
        return snapshot
    }
}

private fun NextSchoolStart.toWallClockMillis(simulatedNowMillis: Long, realNowMillis: Long): Long {
    val zone = ZoneId.systemDefault()
    val targetSimulatedMillis = date.atStartOfDay(zone).toInstant().toEpochMilli() +
        TimeUtils.parseTimeToMinutes(startTime) * 60_000L
    return realNowMillis + (targetSimulatedMillis - simulatedNowMillis)
}

private fun NextSchoolStart.toWidgetUpcomingClass() = WidgetUpcomingClass(
    subjectName = subjectName ?: "First class",
    classroom = classroom,
    teacherName = teacherName,
    periodNumber = periodNumber,
    startTime = startTime,
    dayLabel = dayLabel
)

private fun ResolvedScheduleItemWithSubject.toWidgetUpcomingClass(dayLabel: String) = WidgetUpcomingClass(
    subjectName = subject?.name ?: "First class",
    classroom = scheduleItem.classroom.ifBlank { subject?.classroom.orEmpty() }.takeIf(String::isNotBlank),
    teacherName = subject?.teacher?.takeIf(String::isNotBlank),
    periodNumber = periodIndex,
    startTime = TimeUtils.formatMinutesToTime(startTimeMinutes),
    dayLabel = dayLabel
)

class BellTimeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BellTimeWidget()
}

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
private fun LiveCountdownWidget(snapshot: LiveWidgetSnapshot) {
    val size = LocalSize.current
    val context = LocalContext.current
    val systemColors = GlanceTheme.colors
    val accentSetting = snapshot.settings.accentColor
    val useSystemAccent = accentSetting.isBlank() || accentSetting.equals("SYSTEM", ignoreCase = true)
    val customAccent = if (useSystemAccent) null else runCatching { Color(AndroidColor.parseColor(accentSetting)) }.getOrNull()
    val selectedWidgetBackground = snapshot.settings.widgetBackgroundColor
        .takeUnless { it.isBlank() || it.equals("SYSTEM", ignoreCase = true) }
        ?.let { runCatching { Color(AndroidColor.parseColor(it)) }.getOrNull() }
    val night = when (snapshot.settings.displayMode.uppercase()) {
        "LIGHT" -> false
        "DARK", "OLED", "OLED_PLUS" -> true
        "TIME_CYCLE" -> java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) !in 7..18
        else -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    val breakCard = snapshot.periodState is PeriodState.InBreak
    val offHoursCard = snapshot.periodState is PeriodState.OffHours ||
        snapshot.periodState is PeriodState.NoScheduleConfigured ||
        snapshot.periodState is PeriodState.BeforeSchool ||
        snapshot.periodState is PeriodState.AfterSchool ||
        snapshot.periodState is PeriodState.OffDay
    if (offHoursCard && snapshot.settings.offHoursWidgetMode.equals("HIDDEN", ignoreCase = true)) {
        Box(modifier = GlanceModifier.fillMaxSize()) {}
        return
    }

    val surfaceColor = systemColors.surface.getColor(context)
    val baseCardColor = selectedWidgetBackground ?: customAccent ?: when {
        breakCard -> systemColors.tertiaryContainer.getColor(context)
        offHoursCard -> systemColors.surfaceVariant.getColor(context)
        else -> systemColors.primaryContainer.getColor(context)
    }
    val cardBackground = colorProvider(
        baseCardColor.copy(alpha = snapshot.settings.opacityWidget.coerceIn(0f, 1f))
            .compositeOver(surfaceColor)
    )
    val foreground = (selectedWidgetBackground ?: customAccent)?.let { colorProvider(contrastingColor(it)) } ?: when {
        breakCard -> systemColors.onTertiaryContainer
        offHoursCard -> systemColors.onSurfaceVariant
        else -> systemColors.onPrimaryContainer
    }
    val foregroundColor = foreground.getColor(context)
    val softForeground = colorProvider(foregroundColor.copy(alpha = 0.78f))
    val brightAccent = customAccent?.let { if (night) it.copy(alpha = 0.8f) else it } ?: if (breakCard) systemColors.tertiary.getColor(context) else systemColors.primary.getColor(context)
    val trackColor = colorProvider(foregroundColor.copy(alpha = 0.22f))
    val pillBackground = colorProvider(foregroundColor.copy(alpha = 0.10f))
    val palette = WidgetPalette(
        foreground = foreground,
        softForeground = softForeground,
        mutedForeground = colorProvider(foregroundColor.copy(alpha = 0.72f)),
        progressTrack = trackColor,
        pillBackground = pillBackground,
        pillForeground = foreground,
        cardBackground = cardBackground,
        progressFill = colorProvider(brightAccent)
    )
    val scale = WidgetScale.forSize(size)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(30.dp)
            .background(palette.cardBackground)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        when {
            offHoursCard && snapshot.settings.offHoursWidgetMode.equals("SHOW_REMINDERS", ignoreCase = true) ->
                RemindersWidgetContent(snapshot.upcomingReminders, palette, scale, size)
            else -> when (val state = snapshot.periodState) {
                is PeriodState.InClass -> InClassCountdownContent(state, palette, scale, size, snapshot.countdownEndAtMillis)
                is PeriodState.InBreak -> BreakCountdownContent(state, palette, scale, size, snapshot.countdownEndAtMillis)
                is PeriodState.OffHours -> OffHoursCountdownContent(snapshot, state, palette, scale, size)
                is PeriodState.NoScheduleConfigured -> EmptyScheduleContent(palette, scale, size)
                is PeriodState.InPeriod -> LegacyPeriodCountdownContent(state, palette, scale, size, snapshot.countdownEndAtMillis)
                else -> OffHoursCountdownContent(
                    snapshot,
                    PeriodState.OffHours(null, "No upcoming school day"),
                    palette,
                    scale,
                    size
                )
            }
        }
    }
}

private data class WidgetPalette(
    val foreground: ColorProvider,
    val softForeground: ColorProvider,
    val mutedForeground: ColorProvider,
    val progressTrack: ColorProvider,
    val pillBackground: ColorProvider,
    val pillForeground: ColorProvider,
    val cardBackground: ColorProvider,
    val progressFill: ColorProvider
)

private data class WidgetScale(
    val horizontalPadding: androidx.compose.ui.unit.Dp,
    val verticalPadding: androidx.compose.ui.unit.Dp,
    val titleSize: Int,
    val metadataSize: Int,
    val metadataIconSize: androidx.compose.ui.unit.Dp,
    val labelSize: Int,
    val countdownSize: Int,
    val progressHeight: androidx.compose.ui.unit.Dp,
    val pillTextSize: Int,
    val pillTimeWidth: androidx.compose.ui.unit.Dp,
    val pillHorizontalPadding: androidx.compose.ui.unit.Dp,
    val pillVerticalPadding: androidx.compose.ui.unit.Dp
) {
    companion object {
        fun forSize(size: androidx.compose.ui.unit.DpSize): WidgetScale {
            val narrow = size.width < 240.dp
            val short = size.height < 210.dp
            return WidgetScale(
                horizontalPadding = when {
                    size.width < 230.dp -> 14.dp
                    size.width < 300.dp -> 18.dp
                    else -> 20.dp
                },
                verticalPadding = when {
                    size.height < 210.dp -> 12.dp
                    size.height < 270.dp -> 16.dp
                    else -> 20.dp
                },
                titleSize = when {
                    size.height < 155.dp -> 18
                    size.width < 230.dp -> 21
                    size.width < 300.dp -> 26
                    else -> 30
                },
                metadataSize = when {
                    narrow -> 12
                    size.width < 300.dp -> 13
                    else -> 14
                },
                metadataIconSize = if (narrow) 14.dp else 16.dp,
                labelSize = if (narrow) 11 else 13,
                countdownSize = when {
                    size.height < 155.dp -> 25
                    size.width < 230.dp -> 29
                    short -> 34
                    size.height < 270.dp -> 38
                    else -> 42
                },
                progressHeight = if (short) 10.dp else 12.dp,
                pillTextSize = when {
                    size.width < 230.dp -> 12
                    size.width < 300.dp -> 14
                    else -> 15
                },
                pillTimeWidth = when {
                    size.width < 240.dp -> 58.dp
                    size.width < 320.dp -> 72.dp
                    else -> 86.dp
                },
                pillHorizontalPadding = if (narrow) 10.dp else 14.dp,
                pillVerticalPadding = if (short) 8.dp else 12.dp
            )
        }
    }
}

@Composable
private fun InClassCountdownContent(
    state: PeriodState.InClass,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize,
    countdownEndAtMillis: Long?
) {
    val subject = state.subject?.name ?: "Current class"
    val room = state.item.classroom.ifBlank { state.subject?.classroom.orEmpty() }
    val metadata = listOfNotNull(state.subject?.teacher?.takeIf(String::isNotBlank), room.takeIf(String::isNotBlank))
        .joinToString(" · ")
    StandardWidgetCard(
        title = "${state.item.periodIndex}. $subject",
        metadata = metadata.ifBlank { "Class in progress" },
        showPersonIcon = metadata.isNotBlank(),
        countdownLabel = "Remaining",
        countdown = TimeUtils.formatSecondsToFormattedTime((state.remainingMinutes * 60 + state.remainingSeconds).coerceAtLeast(0)),
        countdownEndAtMillis = countdownEndAtMillis,
        progress = state.elapsedPercentage,
        palette = palette,
        scale = scale,
        size = size
    ) {
        NextClassPill(
            subjectName = state.nextSubjectName ?: "End of school day",
            classroom = state.nextClassroom,
            startTime = state.nextStartTime,
            palette = palette,
            scale = scale
        )
    }
}

@Composable
private fun BreakCountdownContent(
    state: PeriodState.InBreak,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize,
    countdownEndAtMillis: Long?
) {
    val breakTitle = if (state.totalMinutes >= 10) "Long break" else "Short break"
    val metadata = listOfNotNull(
        "${state.totalMinutes.coerceAtLeast(1)} min break",
        state.nextSubject?.teacher?.takeIf(String::isNotBlank),
        state.nextClassroom?.takeIf(String::isNotBlank)
    ).joinToString(" · ")
    StandardWidgetCard(
        title = breakTitle,
        metadata = metadata,
        showPersonIcon = !state.nextSubject?.teacher.isNullOrBlank() || !state.nextClassroom.isNullOrBlank(),
        countdownLabel = "Remaining",
        countdown = TimeUtils.formatSecondsToFormattedTime((state.remainingMinutes * 60 + state.remainingSeconds).coerceAtLeast(0)),
        countdownEndAtMillis = countdownEndAtMillis,
        progress = state.elapsedPercentage,
        palette = palette,
        scale = scale,
        size = size
    ) {
        NextClassPill(
            subjectName = state.nextSubjectName ?: "End of school day",
            classroom = state.nextClassroom,
            startTime = state.nextStartTime,
            palette = palette,
            scale = scale
        )
    }
}

@Composable
private fun OffHoursCountdownContent(
    snapshot: LiveWidgetSnapshot,
    state: PeriodState.OffHours,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize
) {
    val upcoming = snapshot.upcomingClass
    val classTitle = upcoming?.let { "${it.periodNumber?.let { number -> "$number. " }.orEmpty()}${it.subjectName}" }
    val title = snapshot.offSchoolTitle
        ?: classTitle
        ?: if (state.isBeforeSchool) "School starts soon" else "Not in school"
    val metadata = buildList {
        snapshot.offSchoolNote?.let(::add)
        upcoming?.dayLabel?.let(::add)
        upcoming?.teacherName?.takeIf(String::isNotBlank)?.let(::add)
        upcoming?.classroom?.takeIf(String::isNotBlank)?.let(::add)
        if (upcoming == null) add(state.nextSchoolDaySubject ?: "No upcoming school day")
    }.distinct().joinToString(" · ")
    val countdownLabel = when {
        state.isBeforeSchool -> "First class begins in"
        upcoming != null -> "Next school day starts"
        else -> "School schedule"
    }
    val countdown = when {
        state.isBeforeSchool -> formatCountdown(state.minutesUntilStart.coerceAtLeast(0) * 60_000L)
        upcoming != null -> upcoming.startTime
        else -> "—"
    }
    StandardWidgetCard(
        title = title,
        metadata = metadata,
        showPersonIcon = upcoming?.teacherName?.isNotBlank() == true || upcoming?.classroom?.isNotBlank() == true,
        countdownLabel = countdownLabel,
        countdown = countdown,
        countdownEndAtMillis = if (state.isBeforeSchool) snapshot.countdownEndAtMillis else null,
        progress = null,
        palette = palette,
        scale = scale,
        size = size
    ) {
        NextClassPill(
            subjectName = upcoming?.subjectName ?: "No upcoming classes",
            classroom = upcoming?.classroom,
            startTime = upcoming?.startTime,
            palette = palette,
            scale = scale
        )
    }
}

@Composable
private fun RemindersWidgetContent(
    reminders: List<WidgetReminder>,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize
) {
    val maxRows = when {
        size.height < 160.dp -> 1
        size.height < 220.dp -> 2
        else -> 3
    }
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(
            horizontal = scale.horizontalPadding,
            vertical = scale.verticalPadding
        )
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Upcoming reminders",
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = palette.foreground, fontSize = scale.titleSize.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(
                text = reminders.size.toString(),
                style = TextStyle(color = palette.softForeground, fontSize = scale.metadataSize.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
        if (reminders.isEmpty()) {
            Box(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No active reminders",
                    style = TextStyle(color = palette.softForeground, fontSize = scale.metadataSize.sp),
                    maxLines = 1
                )
            }
        } else {
            reminders.take(maxRows).forEach { reminder ->
                val dueText = remember(reminder.dueDateMillis) {
                    if (reminder.dueDateMillis < System.currentTimeMillis()) "Overdue"
                    else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(reminder.dueDateMillis))
                }
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = reminder.title,
                            style = TextStyle(color = palette.foreground, fontSize = scale.metadataSize.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                        reminder.subjectName?.let { subject ->
                            Text(
                                text = subject,
                                style = TextStyle(color = palette.softForeground, fontSize = scale.labelSize.sp),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = dueText,
                        modifier = GlanceModifier.padding(start = 6.dp),
                        style = TextStyle(color = palette.mutedForeground, fontSize = scale.labelSize.sp, textAlign = TextAlign.End),
                        maxLines = 1
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "Tap to open reminders",
                style = TextStyle(color = palette.softForeground, fontSize = scale.labelSize.sp),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyScheduleContent(palette: WidgetPalette, scale: WidgetScale, size: androidx.compose.ui.unit.DpSize) {
    StandardWidgetCard(
        title = "Set up your timetable",
        metadata = "Tap to open BellTime",
        showPersonIcon = false,
        countdownLabel = "Your schedule",
        countdown = "—",
        progress = null,
        palette = palette,
        scale = scale,
        size = size
    ) {
        NextClassPill("No class to show", null, null, palette, scale)
    }
}

@Composable
private fun LegacyPeriodCountdownContent(
    state: PeriodState.InPeriod,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize,
    countdownEndAtMillis: Long?
) {
    StandardWidgetCard(
        title = "${state.item.periodIndex}. ${state.subject?.name ?: "Current class"}",
        metadata = listOfNotNull(state.subject?.teacher, state.subject?.classroom)
            .filter(String::isNotBlank).joinToString(" · ").ifBlank { "Class in progress" },
        showPersonIcon = !state.subject?.teacher.isNullOrBlank() || !state.subject?.classroom.isNullOrBlank(),
        countdownLabel = "Remaining",
        countdown = formatCountdown(state.minutesRemaining.coerceAtLeast(0) * 60_000L),
        countdownEndAtMillis = countdownEndAtMillis,
        progress = state.progress,
        palette = palette,
        scale = scale,
        size = size
    ) {
        NextClassPill("Next class", null, null, palette, scale)
    }
}

@Composable
private fun StandardWidgetCard(
    title: String,
    metadata: String,
    showPersonIcon: Boolean,
    countdownLabel: String,
    countdown: String,
    countdownEndAtMillis: Long? = null,
    progress: Float?,
    palette: WidgetPalette,
    scale: WidgetScale,
    size: androidx.compose.ui.unit.DpSize,
    bottomContent: @Composable () -> Unit
) {
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(
            horizontal = scale.horizontalPadding,
            vertical = scale.verticalPadding
        )
    ) {
        Column {
            Text(
                text = title,
                style = TextStyle(color = palette.foreground, fontSize = scale.titleSize.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            WidgetMetadata(metadata, showPersonIcon, palette, scale)
        }
        Spacer(GlanceModifier.defaultWeight())
        Column {
            Text(
                countdownLabel,
                style = TextStyle(color = palette.softForeground, fontSize = scale.labelSize.sp, fontWeight = FontWeight.Normal),
                maxLines = 1
            )
            CountdownReadout(
                fallback = countdown,
                endAtMillis = countdownEndAtMillis,
                palette = palette,
                scale = scale
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        WidgetProgressSection(progress, scale, palette)
        Spacer(GlanceModifier.defaultWeight())
        bottomContent()
    }
}

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
private fun CountdownReadout(
    fallback: String,
    endAtMillis: Long?,
    palette: WidgetPalette,
    scale: WidgetScale
) {
    val context = LocalContext.current
    val activeEnd = endAtMillis?.takeIf { it > System.currentTimeMillis() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N }
    if (activeEnd == null) {
        Text(
            text = fallback,
            style = TextStyle(
                color = palette.foreground,
                fontSize = scale.countdownSize.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        return
    }

    val chronometer = remember(activeEnd, palette.foreground, scale.countdownSize) {
        RemoteViews(context.packageName, R.layout.widget_countdown_chronometer).apply {
            val remainingMillis = (activeEnd - System.currentTimeMillis()).coerceAtLeast(0L)
            val baseElapsedRealtime = SystemClock.elapsedRealtime() + remainingMillis
            setChronometer(R.id.widget_countdown_chronometer, baseElapsedRealtime, "%s", true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                setChronometerCountDown(R.id.widget_countdown_chronometer, true)
            }
            setTextColor(R.id.widget_countdown_chronometer, palette.foreground.getColor(context).toArgb())
            setTextViewTextSize(
                R.id.widget_countdown_chronometer,
                android.util.TypedValue.COMPLEX_UNIT_SP,
                scale.countdownSize.toFloat()
            )
        }
    }
    AndroidRemoteViews(
        remoteViews = chronometer,
        modifier = GlanceModifier.fillMaxWidth().height((scale.countdownSize + 12).dp)
    )
}

@Composable
private fun WidgetMetadata(text: String, showPersonIcon: Boolean, palette: WidgetPalette, scale: WidgetScale) {
    if (text.isBlank()) return
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showPersonIcon) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_person),
                contentDescription = null,
                modifier = GlanceModifier.size(scale.metadataIconSize),
                colorFilter = ColorFilter.tint(palette.softForeground)
            )
            Spacer(GlanceModifier.width(5.dp))
        }
        Text(
            text = text,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = palette.softForeground, fontSize = scale.metadataSize.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetProgressSection(progress: Float?, scale: WidgetScale, palette: WidgetPalette) {
    val value = progress?.coerceIn(0f, 1f)
    LinearProgressIndicator(
        progress = value ?: 0f,
        modifier = GlanceModifier.fillMaxWidth().height(scale.progressHeight).cornerRadius(50.dp),
        color = palette.progressFill,
        backgroundColor = palette.progressTrack
    )
}

@Composable
private fun NextClassPill(
    subjectName: String,
    classroom: String?,
    startTime: String?,
    palette: WidgetPalette,
    scale: WidgetScale
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth()
            .cornerRadius(24.dp)
            .background(palette.pillBackground)
            .padding(horizontal = scale.pillHorizontalPadding, vertical = scale.pillVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_arrow_forward),
            contentDescription = null,
            modifier = GlanceModifier.size(if (scale.pillTextSize < 14) 16.dp else 18.dp),
            colorFilter = ColorFilter.tint(palette.pillForeground)
        )
        Spacer(GlanceModifier.width(6.dp))
        val nextText = if (classroom.isNullOrBlank()) subjectName else "$classroom · $subjectName"
        Text(
            text = nextText,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = palette.pillForeground, fontSize = scale.pillTextSize.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
        if (!startTime.isNullOrBlank()) {
            Text(
                text = startTime,
                modifier = GlanceModifier.width(scale.pillTimeWidth),
                style = TextStyle(color = palette.mutedForeground, fontSize = scale.pillTextSize.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.End),
                maxLines = 1
            )
        }
    }
}

@Suppress("RestrictedApi")
private fun colorProvider(color: Color): ColorProvider = ColorProvider(color)

private fun contrastingColor(color: Color): Color = if (color.luminance() > 0.45f) Color.Black else Color.White

private fun formatRemainingMinutes(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    if (safeSeconds <= 0) return "Break"
    val totalMinutes = (safeSeconds + 59) / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${"%02d".format(minutes)}m" else "$minutes min"
}

private fun formatCountdown(millis: Long): String =
    formatRemainingMinutes((millis.coerceAtLeast(0L) / 1_000L).toInt())
