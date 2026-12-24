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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import com.viknikux.belltime.ui.navigation.liquid.LiquidGlassSupport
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
    var blurRadiusDraft by remember(state.blurRadius) {
        mutableFloatStateOf(state.blurRadius.coerceIn(4f, 48f))
    }
    var pillOpacityDraft by remember(state.pillOpacity) {
        mutableFloatStateOf(state.pillOpacity.coerceIn(0.1f, 1f))
    }
    var highlighterOpacityDraft by remember(state.navBarHighlighterOpacity) {
        mutableFloatStateOf(state.navBarHighlighterOpacity.coerceIn(0.1f, 1f))
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Navigation Bar Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Personalisation")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = com.viknikux.belltime.ui.navigation.LocalBottomNavScrollPadding.current),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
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

            // 3. Bar Appearance (Floating bar only)
            if (state.navigationBarMode == "FLOATING") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bar Appearance & Surface", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Set transparency, opaque surface, live backdrop blur, or glassmorphism.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val appearances = listOf(
                            "TRANSPARENT" to "Transparent",
                            "OPAQUE" to "Opaque",
                            "BLUR" to "Live Blur",
                            "GLASSMORPHISM" to "Glassmorphism",
                            "LIQUID_GLASS" to "Liquid Glass"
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
                        if (state.navigationBarAppearance.uppercase() == "LIQUID_GLASS") {
                            Text(
                                "Optical meniscus refraction and chromatic dispersion use Android 13+ shaders; older versions use frosted glass with full spring physics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Blur Radius Slider (Floating Live Blur or Glassmorphism mode only; hidden for Liquid Glass preset)
            if (state.navigationBarMode == "FLOATING" &&
                state.navigationBarAppearance.uppercase() in setOf("BLUR", "GLASSMORPHISM")
            ) {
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
                                text = "${blurRadiusDraft.toInt()} dp",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "Adjust the live Gaussian backdrop blur radius. Changes apply when you release the slider.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = blurRadiusDraft,
                            onValueChange = { blurRadiusDraft = it.coerceIn(4f, 48f) },
                            onValueChangeFinished = { viewModel.setBlurRadius(blurRadiusDraft) },
                            valueRange = 4.0f..48.0f
                        )
                    }
                }
            }

            // 4b. Liquid Glass Optics & Physics (Floating Liquid Glass mode only)
            if (state.navigationBarMode == "FLOATING" &&
                state.navigationBarAppearance.uppercase() == "LIQUID_GLASS"
            ) {
                val liquidGlassShaderSupported = LiquidGlassSupport.isRuntimeShaderSupported
                var bouncinessDraft by remember(state.liquidGlassBounciness) {
                    mutableFloatStateOf(state.liquidGlassBounciness.coerceIn(0f, 1f))
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Liquid Glass Physics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (liquidGlassShaderSupported) {
                            var distortionDraft by remember(state.liquidGlassDistortionStrength) {
                                mutableFloatStateOf(state.liquidGlassDistortionStrength.coerceIn(0f, 2f))
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Distortion Strength", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${(distortionDraft * 100).toInt()}%",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = distortionDraft,
                                onValueChange = { distortionDraft = it.coerceIn(0f, 2f) },
                                onValueChangeFinished = { viewModel.setLiquidGlassDistortionStrength(distortionDraft) },
                                valueRange = 0f..2f
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.errorContainer)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "True Liquid Glass distortion is not supported on this device (requires Android 13 or newer). Blur and reflections will be used instead.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Animation Bounciness", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${(bouncinessDraft * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = bouncinessDraft,
                            onValueChange = { bouncinessDraft = it.coerceIn(0f, 1f) },
                            onValueChangeFinished = { viewModel.setLiquidGlassBounciness(bouncinessDraft) },
                            valueRange = 0f..1f
                        )
                    }
                }
            }

            // 4c. Glass Reflections (Floating Liquid Glass & Glassmorphism)
            if (state.navigationBarMode == "FLOATING" &&
                state.navigationBarAppearance.uppercase() in setOf("GLASSMORPHISM", "LIQUID_GLASS")
            ) {
                var reflectionStrengthDraft by remember(state.glassReflectionStrength) {
                    mutableFloatStateOf(state.glassReflectionStrength.coerceIn(0f, 2f))
                }
                var reflectionSensitivityDraft by remember(state.glassReflectionSensitivity) {
                    mutableFloatStateOf(state.glassReflectionSensitivity.coerceIn(0.2f, 2.5f))
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Glass Reflections",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Reflection Strength", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${(reflectionStrengthDraft * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = reflectionStrengthDraft,
                            onValueChange = { reflectionStrengthDraft = it.coerceIn(0f, 2f) },
                            onValueChangeFinished = { viewModel.setGlassReflectionStrength(reflectionStrengthDraft) },
                            valueRange = 0f..2f
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Reflection Sensitivity", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f×", reflectionSensitivityDraft),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = reflectionSensitivityDraft,
                            onValueChange = { reflectionSensitivityDraft = it.coerceIn(0.2f, 2.5f) },
                            onValueChangeFinished = { viewModel.setGlassReflectionSensitivity(reflectionSensitivityDraft) },
                            valueRange = 0.2f..2.5f
                        )
                    }
                }
            }

            // 5. Opacity slider (Floating Transparent preset only)
            if (state.navigationBarMode == "FLOATING" &&
                state.navigationBarAppearance.uppercase() == "TRANSPARENT"
            ) {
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
                            Text(
                                "Floating Bar Transparency",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(pillOpacityDraft * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "Adjust the navigation bar surface opacity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = pillOpacityDraft,
                            onValueChange = { pillOpacityDraft = it.coerceIn(0.1f, 1f) },
                            onValueChangeFinished = { viewModel.setPillOpacity(pillOpacityDraft) },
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
                    FilterChip(
                        selected = state.navBarBackgroundColor.equals("SYSTEM", ignoreCase = true),
                        onClick = { viewModel.setNavBarBackgroundColor("SYSTEM") },
                        label = { Text("System") }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PresetNavBarBgColors.filterNot { it == "SYSTEM" }.forEach { color ->
                            val isSelected = state.navBarBackgroundColor.equals(color, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(color))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable { viewModel.setNavBarBackgroundColor(color) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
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
                    FilterChip(
                        selected = state.navBarHighlighterColor.equals("SYSTEM", ignoreCase = true),
                        onClick = { viewModel.setNavBarHighlighterColor("SYSTEM") },
                        label = { Text("System") }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PresetHighlighterColors.filterNot { it == "SYSTEM" }.forEach { color ->
                            val isSelected = state.navBarHighlighterColor.equals(color, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(color))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable { viewModel.setNavBarHighlighterColor(color) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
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

                    Spacer(Modifier.height(4.dp))
                    Text("Highlighter Pill Surface", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Transparency", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${(highlighterOpacityDraft * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = highlighterOpacityDraft,
                        onValueChange = { highlighterOpacityDraft = it.coerceIn(0.1f, 1f) },
                        onValueChangeFinished = { viewModel.setNavBarHighlighterOpacity(highlighterOpacityDraft) },
                        valueRange = 0.1f..1f
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Live Blur", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Blur the content behind the active indicator using its current shape.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.isNavBarHighlighterBlurEnabled,
                            onCheckedChange = viewModel::setNavBarHighlighterBlurEnabled
                        )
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
            // 8. Disable autohide (Floating pill mode only)
            if (state.navigationBarMode == "FLOATING") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Disable autohide",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Keep the floating navigation pill visible while scrolling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.disableNavBarAutohide,
                            onCheckedChange = viewModel::setDisableNavBarAutohide
                        )
                    }
                }
            }
        }
    }
}
