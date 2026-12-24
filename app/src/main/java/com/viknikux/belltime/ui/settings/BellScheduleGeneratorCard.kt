package com.viknikux.belltime.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.viknikux.belltime.bellschedule.BellScheduleCompiler
import com.viknikux.belltime.bellschedule.BellSchedulePreset
import com.viknikux.belltime.bellschedule.BellScheduleStorage
import com.viknikux.belltime.bellschedule.BreakRule
import com.viknikux.belltime.bellschedule.DurationRule
import com.viknikux.belltime.bellschedule.IssueCode
import com.viknikux.belltime.bellschedule.IssueSeverity
import com.viknikux.belltime.bellschedule.PeriodOverride
import com.viknikux.belltime.bellschedule.ScheduleProfile
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.util.TimeUtils

/**
 * Standalone Rule-Chain + Sparse Override Ledger Bell Schedule Generator card.
 * Shown only when no [PeriodConfig] data exists yet for either shift.
 */
@Composable
fun BellScheduleGeneratorCard(
    selectedShift: Int,
    onShiftChanged: (Int) -> Unit,
    onConfirmSave: (shiftType: Int, configs: List<PeriodConfig>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPreset by remember { mutableStateOf(BellSchedulePreset.FRONT_LOADED_SPLIT) }
    var profile by remember(selectedShift) {
        mutableStateOf(
            BellScheduleStorage.loadProfile(context, selectedShift)
                ?: BellScheduleStorage.presetProfile(selectedPreset, selectedShift)
        )
    }
    var dayStartText by remember(profile.id, profile.dayStartMin) {
        mutableStateOf(BellScheduleCompiler.formatMinutes24h(profile.dayStartMin))
    }
    var periodCountText by remember(profile.id, profile.periodCount) {
        mutableStateOf(profile.periodCount.toString())
    }
    var defaultDurationText by remember(profile.id, profile.defaultDurationMin) {
        mutableStateOf(profile.defaultDurationMin.toString())
    }
    var defaultBreakText by remember(profile.id, profile.defaultBreakAfterMin) {
        mutableStateOf(profile.defaultBreakAfterMin.toString())
    }
    var editingPeriod by remember { mutableStateOf<Int?>(null) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val compiled = remember(profile) { BellScheduleCompiler.compileSchedule(profile) }
    val activeOverridesCount = profile.overrides.count { it.value.hasAnyValue }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "Quick Bell Schedule Generator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Build a uniform or mixed schedule with rules, breaks, and per-period overrides.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Shift switcher
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedShift == 1,
                    onClick = { onShiftChanged(1) },
                    label = { Text("Shift 1") }
                )
                FilterChip(
                    selected = selectedShift == 2,
                    onClick = { onShiftChanged(2) },
                    label = { Text("Shift 2") }
                )
            }

            // Preset selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BellSchedulePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            val fresh = BellScheduleStorage.presetProfile(
                                preset = preset,
                                shiftType = selectedShift,
                                dayStartMin = TimeUtils.parseTimeToMinutes(dayStartText),
                                periodCount = (periodCountText.toIntOrNull() ?: 7).coerceIn(1, 14)
                            )
                            // Preserve existing overrides across preset switches
                            profile = fresh.copy(overrides = profile.overrides)
                        },
                        label = { Text(preset.label) }
                    )
                }
            }

            // Base day inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = dayStartText,
                    onValueChange = {
                        dayStartText = it
                        profile = profile.copy(dayStartMin = TimeUtils.parseTimeToMinutes(it))
                    },
                    label = { Text("Start (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = periodCountText,
                    onValueChange = { raw ->
                        val clean = raw.filter(Char::isDigit)
                        periodCountText = clean
                        clean.toIntOrNull()?.let { count ->
                            profile = profile.copy(periodCount = count.coerceIn(1, 14))
                        }
                    },
                    label = { Text("Periods") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = defaultDurationText,
                    onValueChange = { raw ->
                        val clean = raw.filter(Char::isDigit)
                        defaultDurationText = clean
                        clean.toIntOrNull()?.let { m ->
                            profile = profile.copy(defaultDurationMin = m.coerceIn(1, 180))
                        }
                    },
                    label = { Text("Default class (m)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = defaultBreakText,
                    onValueChange = { raw ->
                        val clean = raw.filter(Char::isDigit)
                        defaultBreakText = clean
                        clean.toIntOrNull()?.let { m ->
                            profile = profile.copy(defaultBreakAfterMin = m.coerceIn(0, 120))
                        }
                    },
                    label = { Text("Default break (m)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Compact Segment Rules editor (Duration ranges)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Class duration rules", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        val nextFrom = (profile.rules.maxOfOrNull { it.toPeriod ?: profile.periodCount } ?: 0) + 1
                        profile = profile.copy(
                            rules = profile.rules + DurationRule(
                                fromPeriod = nextFrom.coerceAtMost(profile.periodCount),
                                toPeriod = null,
                                minutes = profile.defaultDurationMin
                            )
                        )
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Add rule")
                    }
                }
                if (profile.rules.isEmpty()) {
                    Text(
                        "Using default ${profile.defaultDurationMin} min for every period.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    profile.rules.forEachIndexed { idx, rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = rule.fromPeriod.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter(Char::isDigit).toIntOrNull() ?: return@OutlinedTextField
                                    val updated = profile.rules.toMutableList()
                                    updated[idx] = rule.copy(fromPeriod = v.coerceAtLeast(1))
                                    profile = profile.copy(rules = updated)
                                },
                                label = { Text("From") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = rule.toPeriod?.toString() ?: "",
                                onValueChange = { raw ->
                                    val clean = raw.filter(Char::isDigit)
                                    val updated = profile.rules.toMutableList()
                                    updated[idx] = rule.copy(toPeriod = clean.toIntOrNull())
                                    profile = profile.copy(rules = updated)
                                },
                                label = { Text("To") },
                                placeholder = { Text("End") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = rule.minutes.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter(Char::isDigit).toIntOrNull() ?: return@OutlinedTextField
                                    val updated = profile.rules.toMutableList()
                                    updated[idx] = rule.copy(minutes = v.coerceIn(1, 180))
                                    profile = profile.copy(rules = updated)
                                },
                                label = { Text("Min") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            IconButton(onClick = {
                                profile = profile.copy(rules = profile.rules.filterIndexed { i, _ -> i != idx })
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove rule", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Break rules editor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom break rules", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        profile = profile.copy(
                            breakRules = profile.breakRules + BreakRule(afterPeriod = 2, minutes = 15)
                        )
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Add break")
                    }
                }
                if (profile.breakRules.isEmpty()) {
                    Text(
                        "Using default ${profile.defaultBreakAfterMin} min break between classes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    profile.breakRules.forEachIndexed { idx, bRule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = bRule.afterPeriod.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter(Char::isDigit).toIntOrNull() ?: return@OutlinedTextField
                                    val updated = profile.breakRules.toMutableList()
                                    updated[idx] = bRule.copy(afterPeriod = v.coerceAtLeast(1))
                                    profile = profile.copy(breakRules = updated)
                                },
                                label = { Text("After #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = bRule.minutes.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter(Char::isDigit).toIntOrNull() ?: return@OutlinedTextField
                                    val updated = profile.breakRules.toMutableList()
                                    updated[idx] = bRule.copy(minutes = v.coerceIn(0, 120))
                                    profile = profile.copy(breakRules = updated)
                                },
                                label = { Text("Break (m)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            IconButton(onClick = {
                                profile = profile.copy(breakRules = profile.breakRules.filterIndexed { i, _ -> i != idx })
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove break", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Inline compiler warnings/errors with one-click fixes
            if (compiled.allIssues.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    compiled.allIssues.forEach { issue ->
                        val isError = issue.severity == IssueSeverity.ERROR
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    issue.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                if (issue.code == IssueCode.ORPHANED_OVERRIDE) {
                                    TextButton(onClick = {
                                        val keep = profile.overrides.filterKeys { it in 1..profile.periodCount }
                                        profile = profile.copy(overrides = keep)
                                    }) { Text("Prune") }
                                } else if (issue.code == IssueCode.OVERLAP && issue.periodNumber != null) {
                                    TextButton(onClick = {
                                        val p = issue.periodNumber
                                        val ov = profile.overrides[p] ?: return@TextButton
                                        profile = profile.copy(
                                            overrides = profile.overrides + (p to ov.copy(startMin = null, locked = false))
                                        )
                                    }) { Text("Fix") }
                                }
                            }
                        }
                    }
                }
            }

            // Unified compiled period preview with inline override controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Preview (${compiled.periods.size} periods)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (activeOverridesCount > 0) {
                    TextButton(onClick = { profile = profile.copy(overrides = emptyMap()) }) {
                        Text("Clear overrides ($activeOverridesCount)")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                compiled.periods.forEach { period ->
                    val startStr = BellScheduleCompiler.formatMinutes24h(period.startMin)
                    val endStr = BellScheduleCompiler.formatMinutes24h(period.endMin)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "P${period.periodNumber}: $startStr – $endStr (${period.durationMin}m)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (period.isOverridden) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text(
                                            "Override",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            if (period.breakAfterMin > 0) {
                                Text(
                                    "↳ ${if (period.breakAfterMin >= 10) "Long break" else "Break"}: ${period.breakAfterMin}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val existing = profile.overrides[period.periodNumber]
                                    ?: PeriodOverride(periodNumber = period.periodNumber, startMin = period.startMin)
                                val updated = existing.copy(
                                    locked = !existing.locked,
                                    startMin = if (!existing.locked) period.startMin else existing.startMin
                                )
                                profile = profile.copy(overrides = profile.overrides + (period.periodNumber to updated))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                if (period.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = if (period.isLocked) "Unlock period" else "Lock start time",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (period.isOverridden) {
                            IconButton(
                                onClick = { profile = profile.copy(overrides = profile.overrides - period.periodNumber) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Revert to rule", modifier = Modifier.size(16.dp))
                            }
                        } else {
                            TextButton(onClick = { editingPeriod = period.periodNumber }) {
                                Text("Edit", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { showConfirmDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Confirm & Save Shift $selectedShift Schedule", fontWeight = FontWeight.Bold)
            }
        }
    }

    editingPeriod?.let { pNum ->
        val current = compiled.periods.firstOrNull { it.periodNumber == pNum }
        if (current != null) {
            var durText by remember(pNum) { mutableStateOf(current.durationMin.toString()) }
            var brkText by remember(pNum) { mutableStateOf(current.breakAfterMin.toString()) }
            var startOverrideText by remember(pNum) { mutableStateOf(BellScheduleCompiler.formatMinutes24h(current.startMin)) }
            AlertDialog(
                onDismissRequest = { editingPeriod = null },
                title = { Text("Override Period $pNum") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startOverrideText,
                            onValueChange = { startOverrideText = it },
                            label = { Text("Start time (HH:mm)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = durText,
                            onValueChange = { durText = it.filter(Char::isDigit) },
                            label = { Text("Duration (min)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = brkText,
                            onValueChange = { brkText = it.filter(Char::isDigit) },
                            label = { Text("Break after (min)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val ov = PeriodOverride(
                            periodNumber = pNum,
                            startMin = TimeUtils.parseTimeToMinutes(startOverrideText),
                            durationMin = durText.toIntOrNull()?.coerceIn(1, 180),
                            breakAfterMin = brkText.toIntOrNull()?.coerceIn(0, 120),
                            locked = profile.overrides[pNum]?.locked == true
                        )
                        profile = profile.copy(overrides = profile.overrides + (pNum to ov))
                        editingPeriod = null
                    }) { Text("Save override") }
                },
                dismissButton = {
                    OutlinedButton(onClick = { editingPeriod = null }) { Text("Cancel") }
                }
            )
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Save Shift $selectedShift Bell Schedule?") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Saves ${compiled.periods.size} master timeframes for Shift $selectedShift:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    compiled.periods.forEach { p ->
                        Text(
                            "Period ${p.periodNumber}: ${BellScheduleCompiler.formatMinutes24h(p.startMin)} – ${BellScheduleCompiler.formatMinutes24h(p.endMin)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val configs = BellScheduleCompiler.toPeriodConfigs(compiled, selectedShift)
                    BellScheduleStorage.saveProfile(context, selectedShift, profile)
                    onConfirmSave(selectedShift, configs)
                    showConfirmDialog = false
                    Toast.makeText(context, "Saved ${configs.size} periods for Shift $selectedShift", Toast.LENGTH_SHORT).show()
                }) { Text("Confirm & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}
