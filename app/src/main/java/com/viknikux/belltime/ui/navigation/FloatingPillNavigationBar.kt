package com.viknikux.belltime.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.runtime.NavKey
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt

internal const val DOCKED_NAV_BAR_HEIGHT_DP = 76

data class BottomNavItem(
    val route: NavKey,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun isNavItemSelected(item: BottomNavItem, currentKey: NavKey): Boolean =
    when {
        item.route is StudyRoute -> currentKey is StudyRoute || currentKey is FocusTimerRoute
        item.route is FocusTimerRoute -> currentKey is FocusTimerRoute
        item.route == SettingsRoute && (
            currentKey is ShiftRotationRoute || currentKey is AboutRoute || currentKey is DeveloperModeRoute ||
                currentKey is AcademicSettingsRoute || currentKey is NavigationBarSettingsRoute
        ) -> true
        else -> item.route == currentKey
    }

/**
 * Pure geometry of the dock for a given (fractional) selection position.
 * Everything - tab widths, tab starts and the highlight pill - is derived from this one number,
 * so the pill and the neighbouring icons are always perfectly in sync and nothing needs to be
 * measured after the fact (no onGloballyPositioned => no mid-animation feedback loops).
 */
private class TabGeometry(val widths: FloatArray, val starts: FloatArray)

private fun computeTabGeometry(
    position: Float,
    total: Float,
    expandedWidths: FloatArray,
    minCompact: Float
): TabGeometry {
    val n = expandedWidths.size
    if (n <= 1) return TabGeometry(floatArrayOf(total), floatArrayOf(0f))

    val pos = position.coerceIn(0f, (n - 1).toFloat())
    val base = total / n
    val maxSelected = maxOf(base, total - minCompact * (n - 1))
    val selected = FloatArray(n) { expandedWidths[it].coerceIn(base, maxSelected) }
    val weights = FloatArray(n) { maxOf(0f, 1f - abs(pos - it)) }

    var selectedBlend = 0f
    for (i in 0 until n) selectedBlend += weights[i] * selected[i]
    // Remaining space is shared by the compact tabs; widths always sum to `total`.
    val compact = (total - selectedBlend) / (n - 1)

    val widths = FloatArray(n) { compact + weights[it] * (selected[it] - compact) }
    val starts = FloatArray(n)
    var running = 0f
    for (i in 0 until n) {
        starts[i] = running
        running += widths[i]
    }
    return TabGeometry(widths, starts)
}

/** Left edge and width of the highlight for a (fractional) position. */
private fun pillRectFor(geometry: TabGeometry, position: Float): Pair<Float, Float> {
    val n = geometry.widths.size
    if (n <= 1) return 0f to geometry.widths[0]
    val pos = position.coerceIn(0f, (n - 1).toFloat())
    val a = floor(pos).toInt().coerceAtMost(n - 2)
    val f = pos - a
    return lerp(geometry.starts[a], geometry.starts[a + 1], f) to
            lerp(geometry.widths[a], geometry.widths[a + 1], f)
}

private fun indexAt(geometry: TabGeometry, x: Float): Int {
    for (i in geometry.widths.indices) {
        if (x < geometry.starts[i] + geometry.widths[i]) return i
    }
    return geometry.widths.lastIndex
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.replace("#", "")
        val colorInt = if (clean.length == 6) {
            ("FF" + clean).toLong(16).toInt()
        } else {
            clean.toLong(16).toInt()
        }
        Color(colorInt)
    } catch (e: Exception) {
        Color(0xFF6750A4)
    }
}

private fun performCustomHaptic(context: Context, haptic: HapticFeedback, strength: String) {
    try {
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (duration, amplitude) = when (strength.uppercase()) {
                    "LIGHT" -> 10L to 60
                    "HEAVY" -> 35L to 255
                    else -> 20L to 140
                }
                vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                return
            }
        }
    } catch (_: Exception) {}
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

@Composable
private fun rememberGyroHighlightPhase(active: Boolean): Float {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val phase = remember { mutableFloatStateOf(0.18f) }

    DisposableEffect(context, lifecycleOwner, active) {
        if (!active) {
            phase.floatValue = 0.18f
            onDispose { }
        } else {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (manager == null || sensor == null) {
                onDispose { }
            } else {
                var registered = false
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val angle = if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                            val x = event.values.getOrElse(0) { 0f }
                            val y = event.values.getOrElse(1) { 0f }
                            val z = event.values.getOrElse(2) { 9.81f }
                            val roll = atan2(x.toDouble(), sqrt((y * y + z * z).toDouble())).toFloat()
                            val pitch = atan2(y.toDouble(), z.toDouble()).toFloat()
                            roll + pitch * 0.5f
                        } else {
                            val matrix = FloatArray(9)
                            val orientation = FloatArray(3)
                            SensorManager.getRotationMatrixFromVector(matrix, event.values)
                            SensorManager.getOrientation(matrix, orientation)
                            // Primary device tilt axes: orientation[2] = roll (horizontal tilt on X-axis), orientation[1] = pitch (vertical tilt on Y-axis)
                            val pitch = orientation[1]
                            val roll = orientation[2]
                            roll + pitch * 0.5f
                        }
                        val raw = ((angle / (2f * Math.PI.toFloat()) + 0.5f) % 1f + 1f) % 1f
                        val previous = phase.floatValue
                        var delta = raw - previous
                        if (delta > 0.5f) delta -= 1f
                        if (delta < -0.5f) delta += 1f
                        phase.floatValue = (previous + delta * 0.22f + 1f) % 1f
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                fun startListening() {
                    if (!registered) {
                        registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }

                fun stopListening() {
                    if (registered) {
                        manager.unregisterListener(listener)
                        registered = false
                    }
                }

                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> startListening()
                        Lifecycle.Event.ON_STOP -> stopListening()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startListening()
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    stopListening()
                }
            }
        }
    }
    return phase.floatValue
}

private fun Modifier.gyroGlassHighlight(shape: Shape, phase: Float, accent: Color): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply {
        when (outline) {
            is Outline.Generic -> addPath(outline.path)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Rectangle -> addRect(outline.rect)
        }
    }
    val safePhase = (phase % 1f + 1f) % 1f
    val stops = Array(33) { index ->
        val position = index / 32f
        val rawDistance = abs(position - safePhase)
        val distance = minOf(rawDistance, 1f - rawDistance)
        val intensity = (1f - distance / 0.17f).coerceIn(0f, 1f)
        val low = accent.copy(alpha = 0.16f)
        val high = Color.White.copy(alpha = 0.92f)
        val color = Color(
            red = low.red + (high.red - low.red) * intensity,
            green = low.green + (high.green - low.green) * intensity,
            blue = low.blue + (high.blue - low.blue) * intensity,
            alpha = low.alpha + (high.alpha - low.alpha) * intensity
        )
        position to color
    }
    val brush = Brush.sweepGradient(*stops)
    val stroke = Stroke(width = 1.6.dp.toPx())
    onDrawWithContent {
        drawContent()
        drawPath(path = path, brush = brush, style = stroke)
    }
}

/** Draws a live blur of the app content registered with the shared Haze state. */
private fun Modifier.thenIfBackdropBlur(
    appearance: String,
    hazeState: HazeState?,
    surfaceColor: Color,
    blurRadiusDp: Dp = 24.dp,
    shape: Shape = CircleShape
): Modifier {
    val app = appearance.uppercase()
    if (app != "BLUR" && app != "GLASSMORPHISM") return this
    val state = hazeState ?: return background(surfaceColor.copy(alpha = 0.88f), shape)
    return this
        .clip(shape)
        .hazeEffect(
            state = state,
            style = HazeStyle(
                blurRadius = blurRadiusDp,
                backgroundColor = surfaceColor.copy(alpha = if (app == "GLASSMORPHISM") 0.22f else 0.34f),
                tint = HazeTint(surfaceColor.copy(alpha = if (app == "GLASSMORPHISM") 0.12f else 0.18f))
            )
        )
}

@Composable
fun FloatingPillNavigationBar(
    bottomNavItems: List<BottomNavItem>,
    currentKey: NavKey,
    animatedNavBarOffset: Float,
    onTabSelected: (NavKey) -> Unit,
    isDocked: Boolean = false,
    isQuickShiftActive: Boolean = false,
    disableAnimations: Boolean = false,
    appearance: String = "TRANSPARENT",
    hapticsEnabled: Boolean = true,
    hapticStrength: String = "MEDIUM",
    pillOpacity: Float = 0.85f,
    isPillBlurEnabled: Boolean = true,
    pillStyle: String = "PILL",
    navBarBackgroundColor: String = "SYSTEM",
    navBarHighlighterColor: String = "SYSTEM",
    navBarHighlighterOpacity: Float = 0.85f,
    isNavBarHighlighterBlurEnabled: Boolean = false,
    blurRadius: Float = 24.0f,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val pillOffsetDp = with(density) { (-animatedNavBarOffset).toDp() }

    val qsPulseTransition = rememberInfiniteTransition(label = "qsPulseTransition")
    val qsPulseScale by qsPulseTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qsPulseScale"
    )

    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    val navBarBottomDp = with(density) { navBarBottomPx.toDp() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeBottomDp = with(density) { imeBottomPx.toDp() }
    val haptic = LocalHapticFeedback.current

    val customBg = if (!navBarBackgroundColor.equals("SYSTEM", ignoreCase = true) && navBarBackgroundColor.isNotBlank()) {
        parseHexColor(navBarBackgroundColor)
    } else null
    val customHighlighter = if (!navBarHighlighterColor.equals("SYSTEM", ignoreCase = true) && navBarHighlighterColor.isNotBlank()) {
        parseHexColor(navBarHighlighterColor)
    } else null

    val baseSurface = customBg ?: MaterialTheme.colorScheme.surface
    val safePillOpacity = pillOpacity.takeIf(Float::isFinite)?.coerceIn(0.1f, 1f) ?: 0.85f
    val safeHighlighterOpacity = navBarHighlighterOpacity.takeIf(Float::isFinite)?.coerceIn(0.1f, 1f) ?: 0.85f
    val safeBlurRadius = blurRadius.takeIf(Float::isFinite)?.coerceIn(4f, 48f) ?: 24f
    val effectiveAppearance = if (isDocked && appearance.equals("GLASSMORPHISM", ignoreCase = true)) {
        "BLUR"
    } else {
        appearance.uppercase()
    }
    val glassmorphismActive = effectiveAppearance == "GLASSMORPHISM"
    val gyroHighlightPhase = rememberGyroHighlightPhase(glassmorphismActive)

    val smartBottomPadding = when {
        imeBottomPx > 0 -> imeBottomDp + 12.dp
        // 3-button navigation: large bottom inset (> 40.dp)
        navBarBottomDp > 40.dp -> navBarBottomDp + 12.dp
        // Gesture navigation: small bottom inset, tight and natural padding
        else -> maxOf(navBarBottomDp + 8.dp, 16.dp)
    }

    if (isDocked) {
        val dockShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        val dockSelectionColor = (customHighlighter ?: MaterialTheme.colorScheme.primaryContainer)
            .copy(alpha = safeHighlighterOpacity)
        val dockSurfaceColor = when (effectiveAppearance) {
            "OPAQUE" -> baseSurface
            "BLUR" -> Color.Transparent
            "GLASSMORPHISM" -> baseSurface.copy(alpha = 0.35f)
            "CUSTOM" -> baseSurface.copy(alpha = safePillOpacity)
            else -> baseSurface.copy(alpha = safePillOpacity) // TRANSPARENT
        }
        val dockBottomPadding = if (imeBottomPx > 0) imeBottomDp else navBarBottomDp
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(if (effectiveAppearance == "BLUR") Color.Transparent else dockSurfaceColor)
                .padding(bottom = dockBottomPadding),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = dockShape,
                color = if (effectiveAppearance == "BLUR") Color.Transparent else dockSurfaceColor,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .thenIfBackdropBlur(effectiveAppearance, hazeState, baseSurface, safeBlurRadius.dp, dockShape)
                    .then(
                        if (effectiveAppearance == "GLASSMORPHISM") {
                            Modifier.border(
                                width = 1.2.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.50f),
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f)
                                    )
                                ),
                                shape = dockShape
                            )
                        } else Modifier
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(DOCKED_NAV_BAR_HEIGHT_DP.dp)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    bottomNavItems.forEach { item ->
                        val selected = isNavItemSelected(item, currentKey)
                        val isQsTab = item.route == QuickShiftRoute
                        val isPulseActive = isQsTab && isQuickShiftActive
                        val contentColor = when {
                            selected -> MaterialTheme.colorScheme.primary
                            isPulseActive -> MaterialTheme.colorScheme.tertiary
                            else -> Color(0xFF92919D)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    role = Role.Tab,
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    if (!selected) {
                                        if (hapticsEnabled) performCustomHaptic(context, haptic, hapticStrength)
                                        onTabSelected(item.route)
                                    }
                                }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .wrapContentWidth()
                                    .clip(CircleShape)
                                    .thenIfBackdropBlur(
                                        if (selected && isNavBarHighlighterBlurEnabled) "BLUR" else "TRANSPARENT",
                                        hazeState,
                                        customHighlighter ?: MaterialTheme.colorScheme.primaryContainer,
                                        safeBlurRadius.dp,
                                        CircleShape
                                    )
                                    .background(if (selected) dockSelectionColor else Color.Transparent)
                                    .padding(horizontal = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.icon,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer {
                                            if (isPulseActive) {
                                                scaleX = qsPulseScale
                                                scaleY = qsPulseScale
                                            }
                                        }
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val outerHeight = 64.dp
    val containerModifier = if (isDocked) {
        modifier.offset(y = pillOffsetDp).padding(bottom = navBarBottomDp).fillMaxWidth()
    } else {
        modifier.offset(y = pillOffsetDp).padding(bottom = smartBottomPadding).fillMaxWidth().padding(horizontal = 24.dp)
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center
    ) {
        val scope = rememberCoroutineScope()

        // ── Concentric geometry: one uniform inset all around the dock ──────────────────────
        val innerPadding = 6.dp
        val innerHeight = outerHeight - (innerPadding * 2)

        val currentIndex = bottomNavItems.indexOfFirst { isNavItemSelected(it, currentKey) }.coerceAtLeast(0)

        // The tab we are (animating) towards. Kept locally so the highlight starts moving on the
        // very first frame instead of waiting for the navigation state to round-trip.
        var targetIndex by remember { mutableIntStateOf(currentIndex) }
        LaunchedEffect(currentIndex) { targetIndex = currentIndex }

        // Single animated value that drives pill + tab widths + icon positions.
        val selectionPosition = remember { Animatable(currentIndex.toFloat()) }
        LaunchedEffect(targetIndex, disableAnimations) {
            if (disableAnimations) {
                selectionPosition.snapTo(targetIndex.toFloat())
            } else {
                selectionPosition.animateTo(
                    targetIndex.toFloat(),
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                )
            }
        }

        // Grab / drag state
        var isGrabbed by remember { mutableStateOf(false) }
        var previewIndex by remember { mutableIntStateOf(currentIndex) }
        var dragLeft by remember { mutableFloatStateOf(0f) }
        var dragWidth by remember { mutableFloatStateOf(0f) }
        // 1 = pill is fully under the finger, 0 = pill is fully driven by the layout.
        val dragBlend = remember { Animatable(0f) }

        val animatedGrabExtraH by animateDpAsState(
            targetValue = if (isGrabbed) 6.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
            label = "pillGrabExtraH"
        )
        val animatedGrabExtraV by animateDpAsState(
            targetValue = if (isGrabbed) 10.dp else 0.dp, // 6dp inset + 4dp beyond the dock edge
            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
            label = "pillGrabExtraV"
        )
        val animatedPillShadow by animateDpAsState(
            targetValue = if (isGrabbed) 12.dp else 3.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "pillShadow"
        )
        val grabExtraH = if (disableAnimations) if (isGrabbed) 6.dp else 0.dp else animatedGrabExtraH
        val grabExtraV = if (disableAnimations) if (isGrabbed) 10.dp else 0.dp else animatedGrabExtraV
        val pillShadow = if (disableAnimations) if (isGrabbed) 12.dp else 3.dp else animatedPillShadow

        val textMeasurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
        val labelWidthsPx = remember(bottomNavItems, labelStyle) {
            bottomNavItems.map {
                textMeasurer.measure(AnnotatedString(it.label), style = labelStyle).size.width.toFloat()
            }
        }

        val containerShape: Shape = when (pillStyle.uppercase()) {
            "SQUIRCLE", "ROUNDED" -> RoundedCornerShape(16.dp)
            "RECTANGLE", "COMPACT" -> RoundedCornerShape(0.dp)
            else -> CircleShape // PILL
        }

        val highlighterShape: Shape = when (pillStyle.uppercase()) {
            "SQUIRCLE", "ROUNDED" -> RoundedCornerShape(12.dp)
            "RECTANGLE", "COMPACT" -> RoundedCornerShape(0.dp)
            else -> CircleShape // PILL
        }

        val highlighterColor: Color = (customHighlighter ?: MaterialTheme.colorScheme.primaryContainer)
            .copy(alpha = safeHighlighterOpacity)

        val floatingSurfaceColor = when (effectiveAppearance) {
            "OPAQUE" -> baseSurface
            "BLUR" -> Color.Transparent
            "GLASSMORPHISM" -> baseSurface.copy(alpha = 0.35f)
            "CUSTOM" -> baseSurface.copy(alpha = safePillOpacity)
            else -> baseSurface.copy(alpha = safePillOpacity) // TRANSPARENT
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(outerHeight)
        ) {
            // Dock background
            Surface(
                shape = containerShape,
                color = floatingSurfaceColor,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .thenIfBackdropBlur(effectiveAppearance, hazeState, baseSurface, safeBlurRadius.dp, containerShape)
                    .then(
                        if (effectiveAppearance == "GLASSMORPHISM") {
                            Modifier.gyroGlassHighlight(
                                shape = containerShape,
                                phase = gyroHighlightPhase,
                                accent = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Modifier.border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                shape = containerShape
                            )
                        }
                    )
            ) {}

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopStart
            ) {
                val totalPx = constraints.maxWidth.toFloat()
                val itemCount = bottomNavItems.size
                val extraPerTabPx = with(density) { 50.dp.toPx() } // 20 icon + 6 gap + 24 padding
                val minCompactPx = with(density) { 44.dp.toPx() }
                val gapPx = with(density) { 6.dp.toPx() }
                val iconPx = with(density) { 20.dp.toPx() }

                val expandedWidths = FloatArray(itemCount) { labelWidthsPx[it] + extraPerTabPx }

                // Derived purely from the animated position - no layout callbacks.
                val position = selectionPosition.value
                val geometry = computeTabGeometry(position, totalPx, expandedWidths, minCompactPx)
                val (layoutLeft, layoutWidth) = pillRectFor(geometry, position)

                val blend = dragBlend.value
                val displayedLeft = lerp(layoutLeft, dragLeft, blend)
                val displayedWidth = lerp(layoutWidth, dragWidth, blend)

                val latestGeometry by rememberUpdatedState(geometry)
                val latestTotal by rememberUpdatedState(totalPx)
                val latestLeft by rememberUpdatedState(displayedLeft)
                val latestWidth by rememberUpdatedState(displayedWidth)
                val latestCurrentKey by rememberUpdatedState(currentKey)
                val latestOnTabSelected by rememberUpdatedState(onTabSelected)
                val latestDisableAnimations by rememberUpdatedState(disableAnimations)

                // ── Highlight pill (sibling, so it can grow beyond the dock without clipping) ──
                val extraHPx = with(density) { grabExtraH.coerceAtLeast(0.dp).toPx() }
                val extraVPx = with(density) { grabExtraV.coerceAtLeast(0.dp).toPx() }
                Surface(
                    shape = highlighterShape,
                    color = highlighterColor,
                    tonalElevation = 2.dp,
                    shadowElevation = pillShadow,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (displayedLeft - extraHPx).roundToInt(),
                                (-extraVPx).roundToInt()
                            )
                        }
                        .width(with(density) { (displayedWidth + extraHPx * 2).toDp() })
                        .height(innerHeight + grabExtraV.coerceAtLeast(0.dp) * 2)
                        .thenIfBackdropBlur(
                            if (isNavBarHighlighterBlurEnabled) "BLUR" else "TRANSPARENT",
                            hazeState,
                            customHighlighter ?: MaterialTheme.colorScheme.primaryContainer,
                            safeBlurRadius.dp,
                            highlighterShape
                        )
                ) {}

                // ── Tabs + gesture layer ────────────────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(itemCount) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val hitLeft = latestLeft
                                val hitRight = latestLeft + latestWidth
                                if (down.position.x !in hitLeft..hitRight) return@awaitEachGesture

                                // ── Grab ────────────────────────────────────────────────
                                dragLeft = latestLeft
                                dragWidth = latestWidth
                                val maxLeft = { (latestTotal - dragWidth).coerceAtLeast(0f) }
                                previewIndex = indexAt(latestGeometry, dragLeft + dragWidth / 2f)
                                isGrabbed = true
                                if (hapticsEnabled) performCustomHaptic(context, haptic, hapticStrength)
                                scope.launch { dragBlend.snapTo(1f) }

                                fun moveBy(dx: Float) {
                                    dragLeft = (dragLeft + dx).coerceIn(0f, maxLeft())
                                    val idx = indexAt(latestGeometry, dragLeft + dragWidth / 2f)
                                    if (idx != previewIndex) {
                                        previewIndex = idx
                                        if (hapticsEnabled) performCustomHaptic(context, haptic, hapticStrength)
                                    }
                                }

                                // ── Drag ────────────────────────────────────────────────
                                val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                                    change.consume()
                                    moveBy(overSlop)
                                }
                                var dragFinished = false
                                if (slop != null) {
                                    dragFinished = horizontalDrag(slop.id) { change ->
                                        moveBy(change.positionChange().x)
                                        change.consume()
                                    }
                                }

                                // ── Release: snap onto the tab under the pill ───────────
                                val settleIndex = if (slop == null || dragFinished) previewIndex else targetIndex
                                isGrabbed = false
                                targetIndex = settleIndex
                                scope.launch {
                                    if (latestDisableAnimations) dragBlend.snapTo(0f)
                                    else dragBlend.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                                val item = bottomNavItems[settleIndex]
                                if (!isNavItemSelected(item, latestCurrentKey)) {
                                    latestOnTabSelected(item.route)
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    bottomNavItems.forEachIndexed { index, item ->
                        val isQsTab = item.route == QuickShiftRoute
                        val isPulseActive = isQsTab && isQuickShiftActive
                        val highlighted = if (isGrabbed) previewIndex == index else targetIndex == index
                        val targetContentColor = when {
                            highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
                            isPulseActive -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val animatedContentColor by animateColorAsState(
                            targetValue = targetContentColor,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                            label = "navItemColor_$index"
                        )
                        val contentColor = if (disableAnimations) targetContentColor else animatedContentColor

                        // Label fade is independent of the pill spring: it never blocks or delays it.
                        val showLabel = targetIndex == index && !isGrabbed
                        val animatedTextAlpha by animateFloatAsState(
                            targetValue = if (showLabel) 1f else 0f,
                            animationSpec = if (showLabel) tween(200, delayMillis = 60) else tween(80),
                            label = "textAlpha_$index"
                        )
                        val textAlpha = if (disableAnimations) if (showLabel) 1f else 0f else animatedTextAlpha

                        // How "selected" this tab currently is (1 = fully expanded). Used only to
                        // reserve horizontal room so the icon glides to its centred position.
                        val reveal = (1f - abs(position - index)).coerceIn(0f, 1f)
                        val tabWidth = with(density) { geometry.widths[index].toDp() }
                        val labelRevealWidth = with(density) { (labelWidthsPx[index] * reveal).toDp() }
                        val gapWidth = with(density) { (gapPx * reveal).toDp() }

                        Box(
                            modifier = Modifier
                                .width(tabWidth)
                                .fillMaxHeight()
                                .clickable(
                                    role = Role.Tab,
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    targetIndex = index
                                    previewIndex = index
                                    if (hapticsEnabled) performCustomHaptic(context, haptic, hapticStrength)
                                    if (currentKey != item.route) onTabSelected(item.route)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(with(density) { iconPx.toDp() })
                                        .graphicsLayer {
                                            if (isPulseActive) {
                                                scaleX = qsPulseScale
                                                scaleY = qsPulseScale
                                            }
                                        }
                                )
                                Spacer(Modifier.width(gapWidth))
                                Box(
                                    modifier = Modifier
                                        .width(labelRevealWidth)
                                        .clipToBounds()
                                ) {
                                    Text(
                                        text = item.label,
                                        style = labelStyle,
                                        color = contentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .wrapContentWidth(Alignment.Start, unbounded = true)
                                            .graphicsLayer { alpha = textAlpha }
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
