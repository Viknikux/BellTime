package com.viknikux.belltime.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.EaseOut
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.viknikux.belltime.ui.navigation.liquid.InnerShadow
import com.viknikux.belltime.ui.navigation.liquid.LiquidGlassConfig
import com.viknikux.belltime.ui.navigation.liquid.dualGyroGlassRim
import com.viknikux.belltime.ui.navigation.liquid.innerShadow
import com.viknikux.belltime.ui.navigation.liquid.liquidGlassLensEffect
import com.viknikux.belltime.ui.navigation.liquid.liquidTouchGlow
import com.viknikux.belltime.ui.navigation.liquid.rememberGyroTiltState
import kotlin.math.PI
import kotlin.math.sign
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.viknikux.belltime.ui.navigation.liquid.LiquidGlassSupport
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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

val LocalBottomNavScrollPadding = androidx.compose.runtime.compositionLocalOf { 24.dp }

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
    // Match QuickShift slider's crisp subtle tick directly for the LIGHT preset.
    if (strength.equals("LIGHT", ignoreCase = true)) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        return
    }
    try {
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (duration, amplitude) = when (strength.uppercase()) {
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
    if (app != "BLUR" && app != "GLASSMORPHISM" && app != "LIQUID_GLASS") return this
    val state = hazeState ?: return background(surfaceColor.copy(alpha = 0.88f), shape)
    val effectiveBlur = if (app == "LIQUID_GLASS") minOf(blurRadiusDp, 10.dp) else blurRadiusDp
    val bgAlpha = when (app) {
        "LIQUID_GLASS" -> 0.18f
        "GLASSMORPHISM" -> 0.22f
        else -> 0.34f
    }
    val tintAlpha = when (app) {
        "LIQUID_GLASS" -> 0.08f
        "GLASSMORPHISM" -> 0.12f
        else -> 0.18f
    }
    return this
        .clip(shape)
        .hazeEffect(
            state = state,
            style = HazeStyle(
                blurRadius = effectiveBlur,
                backgroundColor = surfaceColor.copy(alpha = bgAlpha),
                tint = HazeTint(surfaceColor.copy(alpha = tintAlpha))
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
    appearance: String = "GLASSMORPHISM",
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
    backdropLayer: GraphicsLayer? = null,
    liquidGlassDistortionStrength: Float = 1.0f,
    glassReflectionStrength: Float = 1.0f,
    glassReflectionSensitivity: Float = 1.0f,
    liquidGlassBounciness: Float = 0.5f,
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
    val safeDistortion = liquidGlassDistortionStrength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f
    val safeReflectionStrength = glassReflectionStrength.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 1f
    val safeReflectionSensitivity = glassReflectionSensitivity.takeIf(Float::isFinite)?.coerceIn(0.2f, 2.5f) ?: 1f
    val safeBounciness = liquidGlassBounciness.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.5f
    val liquidGlassConfig = LiquidGlassConfig.Default.copy(
        edgeDistortionStrengthDp = 18f * safeDistortion,
        refractionBandDp = 18f * safeDistortion.coerceAtLeast(0.15f),
        maxSampleOffsetDp = 10f * safeDistortion,
        primaryHighlightIntensity = (0.38f * safeReflectionStrength).coerceIn(0f, 0.90f),
        secondaryHighlightIntensity = (0.16f * safeReflectionStrength).coerceIn(0f, 0.50f),
        gyroDamping = (0.16f * safeReflectionSensitivity).coerceIn(0.04f, 0.5f),
        gyroDeadzoneRad = (0.10f / safeReflectionSensitivity).coerceIn(0.02f, 0.25f)
    )
    val effectiveAppearance = if (isDocked && appearance.uppercase() in setOf("GLASSMORPHISM", "LIQUID_GLASS")) {
        "BLUR"
    } else {
        appearance.uppercase()
    }
    val glassmorphismActive = effectiveAppearance == "GLASSMORPHISM"
    val liquidGlassActive = effectiveAppearance == "LIQUID_GLASS"
    val isGlassStyle = glassmorphismActive || liquidGlassActive
    val gyroTilt by rememberGyroTiltState(
        enabled = isGlassStyle && !disableAnimations,
        config = liquidGlassConfig
    )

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
        val dockBottomPadding = if (imeBottomPx > 0) imeBottomDp else navBarBottomDp
        val isDockedBlur = effectiveAppearance == "BLUR"
        val isDockedOpaque = effectiveAppearance == "OPAQUE"
        val dockSurfaceColor = when {
            isDockedOpaque -> baseSurface
            isDockedBlur -> baseSurface.copy(alpha = (safePillOpacity * 0.45f).coerceIn(0.1f, 0.7f))
            else -> baseSurface.copy(alpha = safePillOpacity) // TRANSPARENT
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(Color.Transparent),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dockShape)
                    .then(
                        if (isDockedBlur && hazeState != null) {
                            Modifier.hazeEffect(
                                state = hazeState,
                                style = HazeStyle(
                                    blurRadius = safeBlurRadius.dp,
                                    backgroundColor = dockSurfaceColor,
                                    tint = HazeTint(baseSurface.copy(alpha = 0.16f))
                                )
                            )
                        } else {
                            Modifier.background(dockSurfaceColor, dockShape)
                        }
                    )
                    .padding(bottom = dockBottomPadding)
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
        var dragPointerX by remember { mutableFloatStateOf(0f) }
        var grabFraction by remember { mutableFloatStateOf(0.5f) }
        val dragWidthAnim = remember { Animatable(0f) }
        val dragWidth = dragWidthAnim.value
        // 1 = pill is fully under the finger, 0 = pill is fully driven by the layout.
        val dragBlend = remember { Animatable(0f) }

        val pillDamping = lerp(0.95f, 0.35f, safeBounciness)
        val grabDamping = lerp(0.92f, 0.32f, safeBounciness)

        val animatedGrabExtraH by animateDpAsState(
            targetValue = if (isGrabbed) 6.dp else 0.dp,
            animationSpec = spring(dampingRatio = grabDamping, stiffness = Spring.StiffnessMedium),
            label = "pillGrabExtraH"
        )
        val animatedGrabExtraV by animateDpAsState(
            targetValue = if (isGrabbed) 10.dp else 0.dp, // 6dp inset + 4dp beyond the dock edge
            animationSpec = spring(dampingRatio = grabDamping, stiffness = Spring.StiffnessMedium),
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

        // ── Liquid Glass spring physics (velocity squash/stretch + rubber-band panel shift) ──
        val liquidPressProgress = remember { Animatable(0f) }
        val liquidVelocity = remember { Animatable(0f) }
        val liquidPanelRawOffset = remember { Animatable(0f) }
        val liquidRubberBandPx = with(density) { 4.dp.toPx() }
        val touchGlowProgress = remember { Animatable(0f) }
        var touchGlowCenter by remember { mutableStateOf(Offset.Zero) }
        val liquidScaleX by animateFloatAsState(
            targetValue = if (liquidGlassActive && isGrabbed) 1.08f else 1f,
            animationSpec = spring(dampingRatio = pillDamping, stiffness = 250f),
            label = "liquidScaleX"
        )
        val liquidScaleY by animateFloatAsState(
            targetValue = if (liquidGlassActive && isGrabbed) 1.08f else 1f,
            animationSpec = spring(dampingRatio = pillDamping, stiffness = 250f),
            label = "liquidScaleY"
        )
        LaunchedEffect(isGrabbed, liquidGlassActive, disableAnimations) {
            if (!liquidGlassActive) return@LaunchedEffect
            val target = if (isGrabbed) 1f else 0f
            if (disableAnimations) {
                liquidPressProgress.snapTo(target)
                touchGlowProgress.snapTo(target)
            } else if (isGrabbed) {
                launch { liquidPressProgress.animateTo(target, spring(1f, 1000f, 0.001f)) }
                launch { touchGlowProgress.animateTo(target, spring(0.5f, 300f, 0.001f)) }
            } else {
                // Masked release transition: cross-fade material over 220ms ease-out
                // so the clear drag glass dissolves smoothly into frosted glass while
                // the geometry springs back instead of popping on a single frame.
                launch { liquidPressProgress.animateTo(target, tween(durationMillis = 220, easing = FastOutSlowInEasing)) }
                launch { touchGlowProgress.animateTo(target, tween(durationMillis = 200, easing = EaseOut)) }
            }
        }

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
            "GLASSMORPHISM" -> baseSurface.copy(alpha = liquidGlassConfig.barTintOpacity + 0.06f)
            "LIQUID_GLASS" -> baseSurface.copy(alpha = liquidGlassConfig.barTintOpacity)
            "CUSTOM" -> baseSurface.copy(alpha = safePillOpacity)
            else -> baseSurface.copy(alpha = safePillOpacity) // TRANSPARENT
        }

        val liquidPanelShiftPx = if (liquidGlassActive && !disableAnimations) {
            val fraction = (liquidPanelRawOffset.value / 320f).coerceIn(-1f, 1f)
            liquidRubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
        } else 0f

        var dockRootOffset by remember { mutableStateOf(Offset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(outerHeight)
                .onGloballyPositioned { coords -> dockRootOffset = coords.positionInRoot() }
                .graphicsLayer {
                    translationX = liquidPanelShiftPx
                }
        ) {
            // Dock background: when Liquid Glass + backdropLayer are active, draw the real
            // scrolling screen content translated into dock space inside the AGSL lens layer
            // so the curved meniscus shader physically distorts pixels beneath the bar.
            if (liquidGlassActive && backdropLayer != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!disableAnimations) {
                                val w = size.width.coerceAtLeast(1f)
                                val s = lerp(1f, 1f + with(density) { 12.dp.toPx() } / w, liquidPressProgress.value)
                                scaleX = s
                                scaleY = s
                            }
                        }
                        .clip(containerShape)
                        .liquidGlassLensEffect(
                            shape = containerShape,
                            enabled = true,
                            blurRadiusDp = liquidGlassConfig.blurRadiusDp.dp,
                            refractionHeightDp = liquidGlassConfig.refractionBandDp.dp,
                            refractionAmountDp = liquidGlassConfig.edgeDistortionStrengthDp.dp,
                            maxOffsetDp = liquidGlassConfig.maxSampleOffsetDp.dp,
                            depthEffect = false,
                            chromaticAberration = 0f,
                            saturation = liquidGlassConfig.saturation
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                translate(left = -dockRootOffset.x, top = -dockRootOffset.y) {
                                    drawLayer(backdropLayer)
                                }
                            }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(floatingSurfaceColor)
                    )
                }
            } else {
                Surface(
                    shape = containerShape,
                    color = floatingSurfaceColor,
                    tonalElevation = if (isGlassStyle) 2.dp else 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (liquidGlassActive && !disableAnimations) {
                                val w = size.width.coerceAtLeast(1f)
                                val s = lerp(1f, 1f + with(density) { 12.dp.toPx() } / w, liquidPressProgress.value)
                                scaleX = s
                                scaleY = s
                            }
                        }
                        .thenIfBackdropBlur(effectiveAppearance, hazeState, baseSurface, safeBlurRadius.dp, containerShape)
                        .liquidGlassLensEffect(
                            shape = containerShape,
                            enabled = liquidGlassActive,
                            blurRadiusDp = liquidGlassConfig.blurRadiusDp.dp,
                            refractionHeightDp = liquidGlassConfig.refractionBandDp.dp,
                            refractionAmountDp = liquidGlassConfig.edgeDistortionStrengthDp.dp,
                            maxOffsetDp = liquidGlassConfig.maxSampleOffsetDp.dp,
                            depthEffect = false,
                            chromaticAberration = 0f,
                            saturation = liquidGlassConfig.saturation
                        )
                        .then(
                            if (!isGlassStyle) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    shape = containerShape
                                )
                            } else Modifier
                        )
                ) {}
            }

            // Render specular dual-gyro rim & touch glow in a sibling overlay outside
            // RenderEffect clipping so it renders reliably on Android 12–17.
            if (isGlassStyle) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (liquidGlassActive && !disableAnimations) {
                                val w = size.width.coerceAtLeast(1f)
                                val s = lerp(1f, 1f + with(density) { 12.dp.toPx() } / w, liquidPressProgress.value)
                                scaleX = s
                                scaleY = s
                            }
                        }
                        .clip(containerShape)
                        .then(
                            if (liquidGlassActive) {
                                Modifier.liquidTouchGlow(
                                    centerProvider = { touchGlowCenter },
                                    progressProvider = { touchGlowProgress.value }
                                )
                            } else Modifier
                        )
                        .dualGyroGlassRim(
                            shape = containerShape,
                            gyroTilt = gyroTilt,
                            config = liquidGlassConfig,
                            intensity = if (liquidGlassActive) 0.90f else 0.78f,
                            strokeWidth = 1.1.dp,
                            accent = MaterialTheme.colorScheme.primary,
                            angleOffsetRad = (-PI / 4.0).toFloat()
                        )
                )
            }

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
                // Keep the pill anchored under the finger while dragWidthAnim smoothly shrinks/expands
                // to the hovered tab's natural width so long labels never block edge slots.
                val liveDragLeft = if (isGrabbed) {
                    (dragPointerX - grabFraction * dragWidth).coerceIn(0f, (totalPx - dragWidth).coerceAtLeast(0f))
                } else {
                    dragLeft
                }
                val displayedLeft = lerp(layoutLeft, liveDragLeft, blend)
                val displayedWidth = lerp(layoutWidth, dragWidth, blend)

                val latestGeometry by rememberUpdatedState(geometry)
                val latestExpandedWidths by rememberUpdatedState(expandedWidths)
                val latestMinCompact by rememberUpdatedState(minCompactPx)
                val latestTotal by rememberUpdatedState(totalPx)
                val latestLeft by rememberUpdatedState(displayedLeft)
                val latestWidth by rememberUpdatedState(displayedWidth)
                val latestCurrentKey by rememberUpdatedState(currentKey)
                val latestOnTabSelected by rememberUpdatedState(onTabSelected)
                val latestDisableAnimations by rememberUpdatedState(disableAnimations)
                val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
                val latestHapticStrength by rememberUpdatedState(hapticStrength)

                // ── Highlight pill (below tabs Row so active icons & labels stay razor-sharp;
                //    when stationary, sits cleanly on the dock's already-blurred surface with zero
                //    raw backdrop bleed; when dragging, fades in full LIQUID_GLASS backdrop distortion) ──
                val dragGlassAlpha = if (liquidGlassActive) liquidPressProgress.value.coerceIn(0f, 1f) else 0f
                val usePillLens = liquidGlassActive && LiquidGlassSupport.isRuntimeShaderSupported && backdropLayer != null
                var pillRootOffset by remember { mutableStateOf(Offset.Zero) }
                val extraHPx = with(density) { grabExtraH.coerceAtLeast(0.dp).toPx() }
                val extraVPx = with(density) { grabExtraV.coerceAtLeast(0.dp).toPx() }
                val pillBaseAlpha = if (isGlassStyle) {
                    (liquidGlassConfig.activePillTintOpacity * safeHighlighterOpacity).coerceIn(0.18f, 0.78f)
                } else {
                    highlighterColor.alpha
                }
                val pillSurfaceColor = highlighterColor.copy(alpha = pillBaseAlpha)

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (displayedLeft - extraHPx).roundToInt(),
                                (-extraVPx).roundToInt()
                            )
                        }
                        .width(with(density) { (displayedWidth + extraHPx * 2).toDp() })
                        .height(innerHeight + grabExtraV.coerceAtLeast(0.dp) * 2)
                        .onGloballyPositioned { coords -> pillRootOffset = coords.positionInRoot() }
                        .graphicsLayer {
                            if (liquidGlassActive && !disableAnimations) {
                                val v = (liquidVelocity.value / 10f).coerceIn(-2f, 2f)
                                scaleX = liquidScaleX / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
                                scaleY = liquidScaleY * (1f - (v * 0.25f).coerceIn(-0.2f, 0.2f))
                            }
                        }
                        .clip(highlighterShape)
                        .then(
                            if (!usePillLens) {
                                Modifier.thenIfBackdropBlur(
                                    if (isNavBarHighlighterBlurEnabled || isGlassStyle) "BLUR" else "TRANSPARENT",
                                    hazeState,
                                    customHighlighter ?: MaterialTheme.colorScheme.primaryContainer,
                                    if (isGlassStyle) minOf(safeBlurRadius, 12f).dp else safeBlurRadius.dp,
                                    highlighterShape
                                )
                            } else Modifier
                        )
                        .liquidGlassLensEffect(
                            shape = highlighterShape,
                            enabled = usePillLens && dragGlassAlpha > 0.01f && safeDistortion > 0.01f,
                            blurRadiusDp = 1.dp,
                            refractionHeightDp = (10f * safeDistortion.coerceAtLeast(0.15f) * dragGlassAlpha).dp,
                            refractionAmountDp = (14f * safeDistortion * dragGlassAlpha).dp,
                            maxOffsetDp = liquidGlassConfig.maxSampleOffsetDp.dp,
                            depthEffect = true,
                            chromaticAberration = liquidGlassConfig.dispersionAmount * safeDistortion * dragGlassAlpha,
                            saturation = 1.25f
                        )
                ) {
                    if (usePillLens && backdropLayer != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = dragGlassAlpha }
                                .drawWithContent {
                                    translate(left = -pillRootOffset.x, top = -pillRootOffset.y) {
                                        drawLayer(backdropLayer)
                                    }
                                }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(pillSurfaceColor, highlighterShape)
                    )
                }

                // Sibling reflection & inner-shadow overlay rendered OUTSIDE RenderEffect so
                // the highlighter's dual gyro rim is always crisp and visible on Android 12–17.
                if (isGlassStyle) {
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (displayedLeft - extraHPx).roundToInt(),
                                    (-extraVPx).roundToInt()
                                )
                            }
                            .width(with(density) { (displayedWidth + extraHPx * 2).toDp() })
                            .height(innerHeight + grabExtraV.coerceAtLeast(0.dp) * 2)
                            .graphicsLayer {
                                if (liquidGlassActive && !disableAnimations) {
                                    val v = (liquidVelocity.value / 10f).coerceIn(-2f, 2f)
                                    scaleX = liquidScaleX / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
                                    scaleY = liquidScaleY * (1f - (v * 0.25f).coerceIn(-0.2f, 0.2f))
                                }
                            }
                            .clip(highlighterShape)
                            .innerShadow(shape = highlighterShape) {
                                InnerShadow(
                                    radius = 5.dp,
                                    color = Color.Black.copy(alpha = 0.14f),
                                    alpha = 0.45f
                                )
                            }
                            .dualGyroGlassRim(
                                shape = highlighterShape,
                                gyroTilt = gyroTilt,
                                config = liquidGlassConfig,
                                intensity = (0.72f * safeReflectionStrength).coerceIn(0f, 1f),
                                strokeWidth = 1.0.dp,
                                accent = Color.White,
                                angleOffsetRad = (PI / 2.0).toFloat()
                            )
                    )
                }

                // ── Tabs + gesture layer (always above pill so icons & labels are razor-sharp) ──
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(itemCount, liquidGlassActive) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val hitLeft = latestLeft
                                val hitRight = latestLeft + latestWidth
                                if (down.position.x !in hitLeft..hitRight) return@awaitEachGesture

                                // ── Grab ────────────────────────────────────────────────
                                val startWidth = latestWidth.coerceAtLeast(1f)
                                dragLeft = latestLeft
                                dragPointerX = down.position.x
                                grabFraction = ((down.position.x - latestLeft) / startWidth).coerceIn(0f, 1f)
                                touchGlowCenter = down.position
                                val velocityTracker = VelocityTracker()
                                previewIndex = indexAt(latestGeometry, down.position.x.coerceIn(0f, latestTotal))
                                isGrabbed = true
                                if (latestHapticsEnabled) performCustomHaptic(context, haptic, latestHapticStrength)
                                scope.launch {
                                    dragWidthAnim.snapTo(startWidth)
                                    dragBlend.snapTo(1f)
                                }

                                fun targetWidthFor(idx: Int): Float {
                                    val hoveredGeom = computeTabGeometry(
                                        position = idx.toFloat(),
                                        total = latestTotal,
                                        expandedWidths = latestExpandedWidths,
                                        minCompact = latestMinCompact
                                    )
                                    return hoveredGeom.widths[idx]
                                }

                                fun moveBy(dx: Float, position: Offset, eventTimeMillis: Long) {
                                    dragPointerX = position.x
                                    val currentW = dragWidthAnim.value.coerceAtLeast(1f)
                                    val maxL = (latestTotal - currentW).coerceAtLeast(0f)
                                    dragLeft = (position.x - grabFraction * currentW).coerceIn(0f, maxL)
                                    touchGlowCenter = position
                                    if (liquidGlassActive && !latestDisableAnimations) {
                                        velocityTracker.addPosition(eventTimeMillis, position)
                                        val normVel = (velocityTracker.calculateVelocity().x / latestTotal.coerceAtLeast(1f))
                                        scope.launch {
                                            liquidVelocity.snapTo(normVel)
                                            liquidPanelRawOffset.snapTo(liquidPanelRawOffset.value + dx)
                                        }
                                    }
                                    // Hit-test the finger's X position against the bar so a wide pill
                                    // from a long label (e.g. Timetable / QuickShift) can always slot
                                    // into shorter edge tabs (e.g. Glance / Study).
                                    val idx = indexAt(latestGeometry, position.x.coerceIn(0f, latestTotal))
                                    if (idx != previewIndex) {
                                        previewIndex = idx
                                        if (latestHapticsEnabled) performCustomHaptic(context, haptic, latestHapticStrength)
                                        val targetW = targetWidthFor(idx)
                                        scope.launch {
                                            if (latestDisableAnimations) {
                                                dragWidthAnim.snapTo(targetW)
                                            } else {
                                                dragWidthAnim.animateTo(
                                                    targetW,
                                                    spring(dampingRatio = pillDamping, stiffness = Spring.StiffnessMedium)
                                                )
                                            }
                                        }
                                    }
                                }

                                // ── Drag ────────────────────────────────────────────────
                                val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                                    change.consume()
                                    moveBy(overSlop, change.position, change.uptimeMillis)
                                }
                                var dragFinished = false
                                if (slop != null) {
                                    dragFinished = horizontalDrag(slop.id) { change ->
                                        moveBy(change.positionChange().x, change.position, change.uptimeMillis)
                                        change.consume()
                                    }
                                }

                                // ── Release: snap onto the tab under the finger ─────────
                                val settleIndex = if (slop == null || dragFinished) previewIndex else targetIndex
                                val finalW = dragWidthAnim.value.coerceAtLeast(1f)
                                dragLeft = (dragPointerX - grabFraction * finalW)
                                    .coerceIn(0f, (latestTotal - finalW).coerceAtLeast(0f))
                                isGrabbed = false
                                targetIndex = settleIndex
                                scope.launch {
                                    if (latestDisableAnimations) {
                                        dragBlend.snapTo(0f)
                                        liquidVelocity.snapTo(0f)
                                        liquidPanelRawOffset.snapTo(0f)
                                    } else {
                                        launch {
                                            dragBlend.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                        launch {
                                            liquidVelocity.animateTo(0f, spring(0.5f, 300f, 0.01f))
                                        }
                                        launch {
                                            liquidPanelRawOffset.animateTo(0f, spring(1f, 300f, 0.5f))
                                        }
                                    }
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
