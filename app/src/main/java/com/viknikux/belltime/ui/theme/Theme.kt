package com.viknikux.belltime.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import java.util.Calendar

const val SYSTEM_ACCENT_COLOR = "SYSTEM"

@Composable
fun BellTimeTheme(
    displayMode: String = "SYSTEM",
    accentColorHex: String? = null,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (displayMode) {
        "LIGHT" -> false
        "DARK", "OLED", "OLED_PLUS" -> true
        "TIME_CYCLE" -> {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            hour < 7 || hour >= 19
        }
        else -> systemDark
    }

    val context = LocalContext.current
    val isOled = displayMode == "OLED"
    val isOledPlus = displayMode == "OLED_PLUS"

    val defaultAccent = Color(0xFF3F51B5) // Vibrant Indigo accent
    val useSystemAccent = accentColorHex.isNullOrBlank() ||
        accentColorHex.equals(SYSTEM_ACCENT_COLOR, ignoreCase = true)
    val userAccent = if (!useSystemAccent) parseColor(accentColorHex.orEmpty()) ?: defaultAccent else defaultAccent

    val finalColorScheme = when {
        useSystemAccent && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val systemScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            when {
                isOledPlus -> systemScheme.copy(
                    background = Color.Black,
                    onBackground = Color.White,
                    surface = Color.Black,
                    onSurface = Color.White,
                    surfaceContainerLowest = Color.Black,
                    surfaceContainerLow = Color.Black,
                    surfaceContainer = Color.Black,
                    surfaceContainerHigh = Color.Black,
                    surfaceContainerHighest = Color.Black,
                    surfaceTint = systemScheme.primary
                )
                isOled -> systemScheme.copy(
                    background = Color.Black,
                    onBackground = Color.White,
                    surface = Color(0xFF141414),
                    onSurface = Color.White,
                    surfaceContainerLowest = Color.Black,
                    surfaceContainerLow = Color(0xFF121212),
                    surfaceContainer = Color(0xFF181818),
                    surfaceContainerHigh = Color(0xFF202020),
                    surfaceContainerHighest = Color(0xFF282828),
                    surfaceTint = systemScheme.primary
                )
                else -> systemScheme
            }
        }
        else -> {
            createCustomColorScheme(userAccent, isDark, isOled, isOledPlus)
        }
    }

    MaterialTheme(
        colorScheme = finalColorScheme,
        typography = Typography,
        content = content
    )
}

private fun createCustomColorScheme(
    accent: Color,
    isDark: Boolean,
    isOled: Boolean,
    isOledPlus: Boolean
): androidx.compose.material3.ColorScheme {
    val bg = when {
        isOledPlus || isOled -> Color(0xFF000000)
        isDark -> Color(0xFF121212)
        else -> Color(0xFFFBFAFC)
    }
    val surface = when {
        isOledPlus -> Color(0xFF000000)
        isOled -> Color(0xFF141414)
        isDark -> Color(0xFF1E1E1E)
        else -> Color(0xFFFFFFFF)
    }
    val surfaceLow = when {
        isOledPlus -> Color(0xFF000000)
        isOled -> Color(0xFF121212)
        isDark -> Color(0xFF181818)
        else -> Color(0xFFF8F7FA)
    }
    val surfaceHigh = when {
        isOledPlus -> Color(0xFF000000)
        isOled -> Color(0xFF202020)
        isDark -> Color(0xFF262626)
        else -> Color(0xFFF3F1F6)
    }
    val surfaceHighest = when {
        isOledPlus -> Color(0xFF000000)
        isOled -> Color(0xFF282828)
        isDark -> Color(0xFF262626)
        else -> Color(0xFFF3F1F6)
    }

    return if (isDark || isOled || isOledPlus) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.Black,
            primaryContainer = accent.copy(alpha = 0.3f),
            onPrimaryContainer = Color.White,
            secondary = accent,
            onSecondary = Color.Black,
            secondaryContainer = accent.copy(alpha = 0.2f),
            onSecondaryContainer = Color.White,
            tertiary = accent,
            onTertiary = Color.Black,
            tertiaryContainer = accent.copy(alpha = 0.25f),
            onTertiaryContainer = Color.White,
            background = bg,
            onBackground = Color.White,
            surface = surface,
            onSurface = Color.White,
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = surfaceLow,
            surfaceContainer = if (isOled) Color(0xFF181818) else surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            surfaceTint = accent
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.15f),
            onPrimaryContainer = accent,
            secondary = accent,
            onSecondary = Color.White,
            secondaryContainer = accent.copy(alpha = 0.1f),
            onSecondaryContainer = accent,
            tertiary = accent,
            onTertiary = Color.White,
            tertiaryContainer = accent.copy(alpha = 0.12f),
            onTertiaryContainer = accent,
            background = bg,
            onBackground = Color.Black,
            surface = surface,
            onSurface = Color.Black,
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            surfaceTint = accent
        )
    }
}

private fun parseColor(hex: String): Color? {
    return try {
        val clean = hex.replace("#", "")
        val colorInt = if (clean.length == 6) {
            ("FF" + clean).toLong(16).toInt()
        } else {
            clean.toLong(16).toInt()
        }
        Color(colorInt)
    } catch (e: Exception) {
        null
    }
}
