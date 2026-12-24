// Optical shader math & dual specular rim adapted from Kyant0/AndroidLiquidGlass
// and compose-miuix-ui (Apache 2.0), implemented with standard Android / Jetpack Compose APIs.

package com.viknikux.belltime.ui.navigation.liquid

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tunable optical and motion parameters for BellTime's Liquid Glass & Glassmorphism navbar.
 * Centralizing these values makes QA tuning and future settings sliders straightforward.
 */
@Immutable
data class LiquidGlassConfig(
    /** Peak UV displacement inside the curved perimeter meniscus (dp). */
    val edgeDistortionStrengthDp: Float = 18f,
    /** Width of the SDF rim band where refraction happens; the interior stays calm (dp). */
    val refractionBandDp: Float = 18f,
    /** Hard clamp on UV sample offset so Macedonian labels & icons never smear (dp). */
    val maxSampleOffsetDp: Float = 10f,
    /** Edge-weighted, luminance/saturation-gated RGB dispersion strength (0 = off). */
    val dispersionAmount: Float = 0.35f,
    /** Base backdrop blur radius inside the liquid glass lens (dp). */
    val blurRadiusDp: Float = 4f,
    /** Saturation vibrancy multiplier applied before blur/refraction. */
    val saturation: Float = 1.45f,
    /** Primary tight grazing rim highlight alpha (0..1). */
    val primaryHighlightIntensity: Float = 0.38f,
    /** Angular width of the primary grazing arc (fraction of perimeter 0..0.5). */
    val primaryHighlightSpread: Float = 0.16f,
    /** Secondary broad counter-lobe sheen alpha (0..1). */
    val secondaryHighlightIntensity: Float = 0.16f,
    /** Angular width of the secondary broad counter-lobe (fraction of perimeter 0..0.5). */
    val secondaryHighlightSpread: Float = 0.36f,
    /** Exponential smoothing factor for gyro tilt updates (lower = calmer). */
    val gyroDamping: Float = 0.16f,
    /** Minimum tilt magnitude in radians before moving highlights (~5.7 deg). */
    val gyroDeadzoneRad: Float = 0.10f,
    /** Translucent surface tint opacity for the floating bar container. */
    val barTintOpacity: Float = 0.28f,
    /** Translucent recessed tint opacity for the active indicator lens. */
    val activePillTintOpacity: Float = 0.36f,
) {
    companion object {
        @Stable
        val Default = LiquidGlassConfig()
    }
}

/** Smoothed 2D tilt state derived from device gravity/orientation sensors. */
@Immutable
data class GyroTilt(
    val pitchRad: Float = 0f,
    val rollRad: Float = 0f,
    /** Primary directional light angle in radians (derived from pitch + roll). */
    val lightAngleRad: Float = (-PI / 2.0).toFloat()
)

object LiquidGlassSupport {
    /** True on Android 13+ (API 33+) where AGSL RuntimeShader refraction & dispersion are available. */
    val isRuntimeShaderSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** True on Android 12+ (API 31+) where GPU RenderEffect blur is available. */
    val isRenderEffectSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

private const val ROUNDED_RECT_SDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0) + float2(1e-5));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

private const val ROUNDED_RECT_REFRACTION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float maxOffsetPx;
uniform float depthEffect;

$ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    // Keep interior strictly untouched so Macedonian labels & icons remain razor-sharp.
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float t = clamp(1.0 - (-sd / max(refractionHeight, 1.0)), 0.0, 1.0);
    float d = clamp(circleMap(t) * refractionAmount, -maxOffsetPx, maxOffsetPx);
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 baseGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 depthDir = centeredCoord / max(length(centeredCoord), 1e-4);
    float2 grad = normalize(baseGrad + depthEffect * depthDir + float2(1e-5));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

private const val ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float maxOffsetPx;
uniform float depthEffect;
uniform float chromaticAberration;

$ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    // Guarantee zero dispersion & zero warp inside the interior label/icon zone.
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float t = clamp(1.0 - (-sd / max(refractionHeight, 1.0)), 0.0, 1.0);
    float edgeMask = smoothstep(0.0, 1.0, t);
    float d = clamp(circleMap(t) * refractionAmount, -maxOffsetPx, maxOffsetPx);
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 baseGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 depthDir = centeredCoord / max(length(centeredCoord), 1e-4);
    float2 grad = normalize(baseGrad + depthEffect * depthDir + float2(1e-5));

    float2 refractedCoord = coord + d * grad;
    half4 baseSample = content.eval(refractedCoord);

    // Gate RGB shift by local backdrop luminance & saturation so bright/saturated
    // edges (like blue icons crossing the rim) get subtle prismatic tint without fringing text.
    float luma = dot(baseSample.rgb, half3(0.299, 0.587, 0.114));
    float cMax = max(max(baseSample.r, baseSample.g), baseSample.b);
    float cMin = min(min(baseSample.r, baseSample.g), baseSample.b);
    float sat = cMax - cMin;
    float chromaGate = clamp(0.25 + 0.75 * max(luma, sat * 1.4), 0.25, 1.0);

    float cornerFactor = clamp(abs(centeredCoord.x * centeredCoord.y) / max(halfSize.x * halfSize.y, 1.0), 0.0, 1.0);
    float rimWeight = mix(0.45, 1.0, cornerFactor) * edgeMask * chromaGate;
    float2 dispersedCoord = d * grad * (chromaticAberration * rimWeight);

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    color.g += baseSample.g / 3.5;
    color.a += baseSample.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""

/**
 * Tracks smoothed 2D device tilt `(pitch, roll)` with deadzone, exponential damping,
 * and 3-degree angle quantization so glass reflections glide smoothly without jitter.
 * Automatically pauses sensor updates when leaving the foreground.
 */
@Composable
fun rememberGyroTiltState(
    enabled: Boolean,
    config: LiquidGlassConfig = LiquidGlassConfig.Default
): State<GyroTilt> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tiltState = remember { mutableStateOf(GyroTilt()) }

    if (!enabled) return tiltState

    DisposableEffect(context, lifecycleOwner, config.gyroDamping, config.gyroDeadzoneRad) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val stepRad = (3.0 * PI / 180.0).toFloat()
        val damping = config.gyroDamping.coerceIn(0.04f, 0.5f)
        val deadzone = config.gyroDeadzoneRad.coerceIn(0f, 0.35f)
        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var smoothPitch = tiltState.value.pitchRad
        var smoothRoll = tiltState.value.rollRad
        var smoothAngle = tiltState.value.lightAngleRad

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (rawPitch, rawRoll) = when (event.sensor.type) {
                    Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                        val gx = event.values.getOrElse(0) { 0f }
                        val gy = event.values.getOrElse(1) { 0f }
                        val gz = event.values.getOrElse(2) { 9.81f }
                        val r = atan2(gx.toDouble(), sqrt((gy * gy + gz * gz).toDouble())).toFloat()
                        val p = atan2(gy.toDouble(), gz.toDouble()).toFloat()
                        p to r
                    }
                    else -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientation)
                        orientation[1] to orientation[2]
                    }
                }

                val mag = sqrt(rawPitch * rawPitch + rawRoll * rawRoll)
                val targetAngle = if (mag > deadzone) {
                    (atan2(rawPitch, rawRoll) / stepRad).roundToInt() * stepRad
                } else {
                    (-PI / 2.0).toFloat()
                }

                // Shortest angular delta across -PI..+PI wraparound
                var angleDelta = targetAngle - smoothAngle
                while (angleDelta > PI.toFloat()) angleDelta -= (2.0 * PI).toFloat()
                while (angleDelta < -PI.toFloat()) angleDelta += (2.0 * PI).toFloat()

                smoothPitch += (rawPitch - smoothPitch) * damping
                smoothRoll += (rawRoll - smoothRoll) * damping
                smoothAngle += angleDelta * damping

                val prev = tiltState.value
                if (abs(smoothAngle - prev.lightAngleRad) > 0.008f ||
                    abs(smoothPitch - prev.pitchRad) > 0.008f ||
                    abs(smoothRoll - prev.rollRad) > 0.008f
                ) {
                    tiltState.value = GyroTilt(smoothPitch, smoothRoll, smoothAngle)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (sensor != null && sensorManager != null) {
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        fun unregister() {
            sensorManager?.unregisterListener(listener)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }

        register()
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return tiltState
}

/**
 * Applies vibrancy + subtle blur + rounded-rect meniscus refraction (with clamped UV offset
 * and luminance/saturation-gated 7-band chromatic dispersion on Android 13+).
 * Gracefully degrades to vibrancy + blur on Android 12 and a no-op on Android 11 and below.
 */
@Composable
fun Modifier.liquidGlassLensEffect(
    shape: Shape,
    enabled: Boolean,
    blurRadiusDp: Dp = 4.dp,
    refractionHeightDp: Dp = 18.dp,
    refractionAmountDp: Dp = 18.dp,
    maxOffsetDp: Dp = 10.dp,
    depthEffect: Boolean = false,
    chromaticAberration: Float = 0f,
    saturation: Float = 1.45f
): Modifier {
    if (!enabled || !LiquidGlassSupport.isRenderEffectSupported) return this
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val blurPx = with(density) { blurRadiusDp.toPx() }.coerceAtLeast(0f)
    val refrHeightPx = with(density) { refractionHeightDp.toPx() }.coerceAtLeast(0f)
    val refrAmountPx = with(density) { refractionAmountDp.toPx() }.coerceAtLeast(0f)
    val maxOffsetPx = with(density) { maxOffsetDp.toPx() }.coerceAtLeast(1f)

    val useShader = LiquidGlassSupport.isRuntimeShaderSupported && refrHeightPx > 0f && refrAmountPx > 0f
    val dispersion = chromaticAberration > 0f
    val shader = remember(useShader, dispersion) {
        if (!useShader) null
        else createRuntimeShader(dispersion)
    }

    return this.graphicsLayer {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            var effect: AndroidRenderEffect? = null

            // 1. Vibrancy boost so refracted colors stay rich under tint
            val colorMatrix = ColorMatrix().apply { setSaturation(saturation) }
            effect = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(colorMatrix))

            // 2. Subtle optical blur
            if (blurPx > 0.5f) {
                val blurEffect = AndroidRenderEffect.createBlurEffect(
                    blurPx, blurPx, Shader.TileMode.CLAMP
                )
                effect = AndroidRenderEffect.createChainEffect(blurEffect, effect)
            }

            // 3. AGSL Meniscus Refraction (API 33+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && size.width > 1f && size.height > 1f) {
                val radii = resolveCornerRadii(shape, size, layoutDirection, density)
                if (radii != null) {
                    shader.setFloatUniform("size", size.width, size.height)
                    shader.setFloatUniform("offset", 0f, 0f)
                    shader.setFloatUniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
                    shader.setFloatUniform("refractionHeight", refrHeightPx.coerceAtMost(size.minDimension * 0.5f))
                    shader.setFloatUniform("refractionAmount", -refrAmountPx)
                    shader.setFloatUniform("maxOffsetPx", maxOffsetPx)
                    shader.setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
                    if (dispersion) {
                        shader.setFloatUniform("chromaticAberration", chromaticAberration)
                    }
                    val shaderEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
                    effect = AndroidRenderEffect.createChainEffect(shaderEffect, effect)
                }
            }

            renderEffect = effect?.asComposeRenderEffect()
            clip = true
            this.shape = shape
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createRuntimeShader(dispersion: Boolean): RuntimeShader =
    RuntimeShader(
        if (dispersion) ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER
        else ROUNDED_RECT_REFRACTION_SHADER
    )

private fun resolveCornerRadii(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: androidx.compose.ui.unit.Density
): FloatArray? {
    val maxRadius = min(size.width, size.height) / 2f
    val cornerShape = shape as? CornerBasedShape ?: return floatArrayOf(maxRadius, maxRadius, maxRadius, maxRadius)
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val tl = (if (isLtr) cornerShape.topStart else cornerShape.topEnd).toPx(size, density).coerceAtMost(maxRadius)
    val tr = (if (isLtr) cornerShape.topEnd else cornerShape.topStart).toPx(size, density).coerceAtMost(maxRadius)
    val br = (if (isLtr) cornerShape.bottomEnd else cornerShape.bottomStart).toPx(size, density).coerceAtMost(maxRadius)
    val bl = (if (isLtr) cornerShape.bottomStart else cornerShape.bottomEnd).toPx(size, density).coerceAtMost(maxRadius)
    return floatArrayOf(tl, tr, br, bl)
}

/**
 * Dual gyro-driven specular rim replacing the old single heavy white hotspot:
 * 1. Primary grazing rim arc: tighter, lower-alpha directional highlight driven by `(pitch, roll)`.
 * 2. Secondary broad sheen: wider, softer counter-lobe (~165 deg opposite) moving depth across the bar.
 */
fun Modifier.dualGyroGlassRim(
    shape: Shape,
    gyroTilt: GyroTilt,
    config: LiquidGlassConfig = LiquidGlassConfig.Default,
    intensity: Float = 1f,
    strokeWidth: Dp = 1.dp,
    accent: Color = Color.White,
    angleOffsetRad: Float = 0f
): Modifier = this.drawWithContent {
    drawContent()
    val scale = intensity.coerceIn(0f, 1f)
    if (scale <= 0.01f) return@drawWithContent

    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply {
        when (outline) {
            is Outline.Generic -> addPath(outline.path)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Rectangle -> addRect(outline.rect)
        }
    }

    val basePhase = (((gyroTilt.lightAngleRad + angleOffsetRad) / (2.0 * PI).toFloat()) % 1f + 1f) % 1f
    val secondaryPhase = (basePhase + 0.46f) % 1f // ~165 deg counter-lobe
    val primarySpread = config.primaryHighlightSpread.coerceIn(0.05f, 0.45f)
    val secondarySpread = config.secondaryHighlightSpread.coerceIn(0.12f, 0.5f)

    val stops = Array(33) { index ->
        val pos = index / 32f
        val d1Raw = abs(pos - basePhase)
        val d1 = minOf(d1Raw, 1f - d1Raw)
        val lobe1 = ((1f - d1 / primarySpread).coerceIn(0f, 1f)).let { it * it } *
            config.primaryHighlightIntensity * scale

        val d2Raw = abs(pos - secondaryPhase)
        val d2 = minOf(d2Raw, 1f - d2Raw)
        val lobe2 = ((1f - d2 / secondarySpread).coerceIn(0f, 1f)) *
            config.secondaryHighlightIntensity * scale

        val baseAlpha = 0.06f * scale
        val alpha = (baseAlpha + lobe1 + lobe2).coerceIn(0f, 0.72f)
        val mixWhite = (lobe1 / (lobe1 + lobe2 + 0.01f)).coerceIn(0f, 1f)
        val r = accent.red + (1f - accent.red) * (0.55f + 0.45f * mixWhite)
        val g = accent.green + (1f - accent.green) * (0.55f + 0.45f * mixWhite)
        val b = accent.blue + (1f - accent.blue) * (0.55f + 0.45f * mixWhite)
        pos to Color(r, g, b, alpha)
    }

    val rimBrush = Brush.sweepGradient(*stops)
    val strokePx = strokeWidth.toPx()
    val stroke = Stroke(width = strokePx)
    val inset = strokePx * 0.5f
    when (outline) {
        is Outline.Rounded -> {
            val rr = outline.roundRect
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(inset, inset),
                size = Size((size.width - strokePx).coerceAtLeast(1f), (size.height - strokePx).coerceAtLeast(1f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                    (rr.topLeftCornerRadius.x - inset).coerceAtLeast(0f),
                    (rr.topLeftCornerRadius.y - inset).coerceAtLeast(0f)
                ),
                style = stroke
            )
        }
        is Outline.Rectangle -> {
            drawRect(
                brush = rimBrush,
                topLeft = Offset(inset, inset),
                size = Size((size.width - strokePx).coerceAtLeast(1f), (size.height - strokePx).coerceAtLeast(1f)),
                style = stroke
            )
        }
        is Outline.Generic -> {
            drawPath(path = path, brush = rimBrush, style = stroke)
        }
    }

    // Subtle secondary broad interior sheen shifted opposite the primary tilt vector.
    // Standard SrcOver alpha blending renders reliably across Android 12–17.
    val shiftX = cos(gyroTilt.lightAngleRad + angleOffsetRad) * size.width * 0.14f
    val shiftY = sin(gyroTilt.lightAngleRad + angleOffsetRad) * size.height * 0.25f
    val sheenCenter = Offset(size.width * 0.5f - shiftX, size.height * 0.5f - shiftY)
    val sheenBrush = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = config.secondaryHighlightIntensity * 0.42f * scale),
            Color.Transparent
        ),
        center = sheenCenter,
        radius = (size.width * 0.52f).coerceAtLeast(1f)
    )
    drawPath(path = path, brush = sheenBrush)
}

/** Draws an additive radial touch-reactive glow that tracks the dragged pill position. */
fun Modifier.liquidTouchGlow(
    centerProvider: () -> Offset,
    progressProvider: () -> Float
): Modifier = this.drawWithContent {
    val progress = progressProvider().coerceIn(0f, 1f)
    if (progress > 0.01f) {
        drawRect(
            color = Color.White.copy(alpha = 0.06f * progress),
            blendMode = BlendMode.Plus
        )
        val center = centerProvider()
        val radius = size.minDimension * 1.25f
        val glowBrush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.15f * progress),
                Color.White.copy(alpha = 0.04f * progress),
                Color.Transparent
            ),
            center = Offset(
                center.x.coerceIn(0f, size.width),
                center.y.coerceIn(0f, size.height)
            ),
            radius = radius.coerceAtLeast(1f)
        )
        drawRect(brush = glowBrush, blendMode = BlendMode.Plus)
    }
    drawContent()
}

@Immutable
data class InnerShadow(
    val radius: Dp = 8.dp,
    val offset: DpOffset = DpOffset(0.dp, radius),
    val color: Color = Color.Black.copy(alpha = 0.18f),
    val alpha: Float = 1f,
    val blendMode: BlendMode = DrawScope.DefaultBlendMode,
) {
    companion object {
        @Stable
        val Default: InnerShadow = InnerShadow()
    }
}

/** Offscreen GraphicsLayer inner shadow (adapted from Kyant0/AndroidLiquidGlass). */
fun Modifier.innerShadow(
    shape: Shape,
    shadow: () -> InnerShadow?,
): Modifier = this then InnerShadowElement(shape, shadow)

private class InnerShadowElement(
    val shape: Shape,
    val shadow: () -> InnerShadow?,
) : ModifierNodeElement<InnerShadowNode>() {
    override fun create(): InnerShadowNode = InnerShadowNode(shape, shadow)
    override fun update(node: InnerShadowNode) {
        node.shape = shape
        node.shadow = shadow
        node.invalidateDraw()
    }
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InnerShadowElement) return false
        return shape == other.shape && shadow == other.shadow
    }
    override fun hashCode(): Int = 31 * shape.hashCode() + shadow.hashCode()
}

private class InnerShadowNode(
    var shape: Shape,
    var shadow: () -> InnerShadow?,
) : Modifier.Node(), DrawModifierNode {
    override val shouldAutoInvalidate: Boolean = false
    private var shadowLayer: GraphicsLayer? = null
    private val paint = Paint()
    private val clipPath = Path()
    private var prevRadius = Float.NaN

    override fun ContentDrawScope.draw() {
        drawContent()
        val shadow = shadow() ?: return
        val layer = shadowLayer ?: return
        val alpha = shadow.alpha.coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        val radius = shadow.radius.toPx()
        val offsetX = shadow.offset.x.toPx()
        val offsetY = shadow.offset.y.toPx()

        val outline = shape.createOutline(size, layoutDirection, this)
        clipPath.reset()
        when (outline) {
            is Outline.Rectangle -> clipPath.addRect(outline.rect)
            is Outline.Rounded -> clipPath.addRoundRect(outline.roundRect)
            is Outline.Generic -> clipPath.addPath(outline.path)
        }

        paint.color = shadow.color
        layer.alpha = alpha
        layer.blendMode = shadow.blendMode
        if (prevRadius != radius && LiquidGlassSupport.isRenderEffectSupported) {
            layer.renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
            prevRadius = radius
        }

        layer.record {
            drawContext.canvas.let { canvas ->
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawOutline(outline, paint)
                canvas.translate(offsetX, offsetY)
                canvas.drawOutline(outline, ShadowMaskPaint)
                canvas.translate(-offsetX, -offsetY)
                canvas.restore()
            }
        }

        drawContext.canvas.let { canvas ->
            canvas.save()
            canvas.clipPath(clipPath)
            drawLayer(layer)
            canvas.restore()
        }
    }

    override fun onAttach() {
        shadowLayer = requireGraphicsContext().createGraphicsLayer().apply {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }

    override fun onDetach() {
        shadowLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            shadowLayer = null
        }
    }
}

private val ShadowMaskPaint: Paint = Paint().apply {
    blendMode = BlendMode.Clear
}
