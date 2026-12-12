package com.viknikux.belltime.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.viknikux.belltime.ui.theme.SYSTEM_ACCENT_COLOR

private val PresetNavBarBgColors = listOf(
    "SYSTEM",
    "#1E1B2E",
    "#182825",
    "#2D1C1C",
    "#1F2937",
    "#000000"
)

private val PresetHighlighterColors = listOf(
    "SYSTEM",
    "#6750A4",
    "#006A60",
    "#9A2500",
    "#D0BCFF",
    "#38BDF8"
)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigationBarSettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var navBgHexDraft by remember(state.navBarBackgroundColor) {
        mutableStateOf(state.navBarBackgroundColor.takeUnless { it == "SYSTEM" }.orEmpty())
    }
    var highlighterHexDraft by remember(state.navBarHighlighterColor) {
        mutableStateOf(state.navBarHighlighterColor.takeUnless { it == "SYSTEM" }.orEmpty())
    }

    Scaffold(modifier = modifier) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Personalisation"
                    )
                }
                Text(
                    text = "Navigation Bar Settings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            // Live Navigation Bar Preview Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Live Navbar Preview",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Simulated Screen Background with gradient to demonstrate opacity & blur
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            )
                            .padding(12.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val isFloating = state.navigationBarMode == "FLOATING"
                        val customBg = if (!state.navBarBackgroundColor.equals("SYSTEM", ignoreCase = true) && state.navBarBackgroundColor.isNotBlank()) {
                            parseHexColor(state.navBarBackgroundColor)
                        } else null
                        val customHighlighter = if (!state.navBarHighlighterColor.equals("SYSTEM", ignoreCase = true) && state.navBarHighlighterColor.isNotBlank()) {
                            parseHexColor(state.navBarHighlighterColor)
                        } else null
                        val baseSurface = customBg ?: MaterialTheme.colorScheme.surface

                        val previewContainerShape: Shape = if (isFloating) {
                            when (state.pillStyle.uppercase()) {
                                "SQUIRCLE", "ROUNDED" -> RoundedCornerShape(16.dp)
                                "RECTANGLE", "COMPACT" -> RoundedCornerShape(0.dp)
                                else -> CircleShape // PILL
                            }
                        } else {
                            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                        }

                        val previewHighlighterShape: Shape = if (isFloating) {
                            when (state.pillStyle.uppercase()) {
                                "SQUIRCLE", "ROUNDED" -> RoundedCornerShape(12.dp)
                                "RECTANGLE", "COMPACT" -> RoundedCornerShape(0.dp)
                                else -> CircleShape // PILL
                            }
                        } else {
                            CircleShape
                        }

                        val surfaceColor = when (state.navigationBarAppearance.uppercase()) {
                            "OPAQUE" -> baseSurface
                            "BLUR" -> baseSurface.copy(alpha = 0.40f)
                            "GLASSMORPHISM" -> baseSurface.copy(alpha = 0.30f)
                            "CUSTOM" -> baseSurface.copy(alpha = state.pillOpacity.coerceIn(0.1f, 1.0f))
                            else -> baseSurface.copy(alpha = state.pillOpacity.coerceIn(0.1f, 1.0f)) // TRANSPARENT
                        }

                        Surface(
                            shape = previewContainerShape,
                            color = surfaceColor,
                            tonalElevation = if (isFloating) 6.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth(if (isFloating) 0.92f else 1f)
                                .height(if (isFloating) 52.dp else 56.dp)
                                .then(
                                    if (state.navigationBarAppearance.uppercase() == "GLASSMORPHISM") {
                                        Modifier.border(
                                            width = 1.2.dp,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.60f),
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f)
                                                )
                                            ),
                                            shape = previewContainerShape
                                        )
                                    } else Modifier
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val items = listOf(
                                    Icons.Rounded.Home to "Glance",
                                    Icons.Rounded.CalendarMonth to "Timetable",
                                    Icons.Rounded.Settings to "Settings"
                                )
                                items.forEachIndexed { idx, (icon, label) ->
                                    val isSelected = idx == 0
                                    val hlColor = customHighlighter ?: MaterialTheme.colorScheme.primaryContainer
                                    val iconTint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

                                    Surface(
                                        shape = previewHighlighterShape,
                                        color = if (isSelected) hlColor else Color.Transparent,
                                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                                            if (isSelected) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = iconTint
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

            // 1. Navigation Bar Mode
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Navigation Bar Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Choose between a modern floating pill or a full-width docked bottom bar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.navigationBarMode == "FLOATING",
                            onClick = { viewModel.setNavigationBarMode("FLOATING") },
                            label = { Text("Floating pill") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = state.navigationBarMode == "DOCKED",
                            onClick = { viewModel.setNavigationBarMode("DOCKED") },
                            label = { Text("Docked") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Floating Pill Style Preset (Only when Floating mode is selected)
            if (state.navigationBarMode == "FLOATING") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Floating Pill Style Preset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Select the corner curvature style for the floating navigation pill.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val stylePresets = listOf(
                            "PILL" to "Pill (Circle)",
                            "SQUIRCLE" to "Squircle (16dp)",
                            "RECTANGLE" to "Rectangle (0dp)"
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            stylePresets.forEach { (key, label) ->
                                FilterChip(
                                    selected = state.pillStyle.uppercase() == key,
                                    onClick = { viewModel.setPillStyle(key) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Bar Appearance
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Bar Appearance & Surface", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Set transparency, opaque surface, live backdrop blur, glassmorphism, or custom colors.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val appearances = listOf(
                        "TRANSPARENT" to "Transparent",
                        "OPAQUE" to "Opaque",
                        "BLUR" to "Live Blur",
                        "GLASSMORPHISM" to "Glassmorphism",
                        "CUSTOM" to "Custom Color"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            appearances.take(3).forEach { (key, label) ->
                                FilterChip(
                                    selected = state.navigationBarAppearance.uppercase() == key,
                                    onClick = { viewModel.setNavigationBarAppearance(key) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            appearances.drop(3).forEach { (key, label) ->
                                FilterChip(
                                    selected = state.navigationBarAppearance.uppercase() == key,
                                    onClick = { viewModel.setNavigationBarAppearance(key) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Blur Radius Slider (Visible in Live Blur or Glassmorphism mode)
            if (state.navigationBarAppearance.uppercase() in setOf("BLUR", "GLASSMORPHISM")) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.BlurOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Blur Radius", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = "${state.blurRadius.toInt()} dp",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "Adjust the live Gaussian backdrop blur radius in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = state.blurRadius,
                            onValueChange = { viewModel.setBlurRadius(it, persist = false) },
                            onValueChangeFinished = { viewModel.persistSettings() },
                            valueRange = 4.0f..48.0f
                        )
                    }
                }
            }

            // 5. Floating Translucency & Opacity Slider (Only when Floating mode is selected)
            if (state.navigationBarMode == "FLOATING") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Floating Translucency & Opacity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${(state.pillOpacity * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "Adjust the surface opacity of the floating navigation bar in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = state.pillOpacity,
                            onValueChange = { viewModel.setPillOpacity(it, persist = false) },
                            onValueChangeFinished = { viewModel.persistSettings() },
                            valueRange = 0.1f..1.0f
                        )
                    }
                }
            }

            // 6. Color Customization
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Color Customization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    // Navbar Background Color
                    Text("Navbar Background Color", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetNavBarBgColors.forEach { color ->
                            val isSystem = color == "SYSTEM"
                            val isSelected = state.navBarBackgroundColor.equals(color, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.setNavBarBackgroundColor(color) },
                                label = { Text(if (isSystem) "System" else color) },
                                leadingIcon = {
                                    if (!isSystem) {
                                        Box(
                                            modifier = Modifier.size(16.dp).clip(CircleShape).background(parseHexColor(color))
                                        )
                                    }
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = navBgHexDraft,
                            onValueChange = { navBgHexDraft = it.take(9) },
                            label = { Text("Custom Background HEX") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                val value = navBgHexDraft.trim()
                                if (value.matches(Regex("#?(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))) {
                                    viewModel.setNavBarBackgroundColor(if (value.startsWith('#')) value else "#$value")
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Apply") }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Highlighter Pill Color
                    Text("Highlighter Pill Color", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetHighlighterColors.forEach { color ->
                            val isSystem = color == "SYSTEM"
                            val isSelected = state.navBarHighlighterColor.equals(color, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.setNavBarHighlighterColor(color) },
                                label = { Text(if (isSystem) "System Accent" else color) },
                                leadingIcon = {
                                    if (!isSystem) {
                                        Box(
                                            modifier = Modifier.size(16.dp).clip(CircleShape).background(parseHexColor(color))
                                        )
                                    }
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = highlighterHexDraft,
                            onValueChange = { highlighterHexDraft = it.take(9) },
                            label = { Text("Custom Highlighter HEX") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                val value = highlighterHexDraft.trim()
                                if (value.matches(Regex("#?(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))) {
                                    viewModel.setNavBarHighlighterColor(if (value.startsWith('#')) value else "#$value")
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Apply") }
                    }
                }
            }

            // 7. Navigation Haptics
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Navigation Haptics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Pulse when selecting or dragging between tabs.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.navigationBarHaptics,
                            onCheckedChange = viewModel::setNavigationBarHaptics
                        )
                    }

                    if (state.navigationBarHaptics) {
                        Text(
                            text = "Haptic Strength",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val strengths = listOf("LIGHT" to "Light", "MEDIUM" to "Medium", "HEAVY" to "Heavy")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            strengths.forEach { (key, label) ->
                                FilterChip(
                                    selected = state.hapticStrength.uppercase() == key,
                                    onClick = { viewModel.setHapticStrength(key) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
