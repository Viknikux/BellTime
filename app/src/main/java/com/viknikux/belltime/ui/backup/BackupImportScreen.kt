package com.viknikux.belltime.ui.backup

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.viknikux.belltime.receiver.GlanceUpdateReceiver
import com.viknikux.belltime.service.LiveGlanceForegroundService
import com.viknikux.belltime.ui.navigation.BackupImportRoute
import com.viknikux.belltime.util.BackupImportTarget
import com.viknikux.belltime.util.BtbBackupManager
import com.viknikux.belltime.util.ProfileRestartManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupImportScreen(
    route: BackupImportRoute,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isImporting by remember(route.cacheId) { mutableStateOf(false) }
    var importError by remember(route.cacheId) { mutableStateOf(route.errorMessage) }

    fun import(target: BackupImportTarget) {
        val cacheId = route.cacheId ?: return
        if (isImporting) return
        isImporting = true
        importError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                BtbBackupManager.importCachedBackup(context, cacheId, target)
            }
            isImporting = false
            result.fold(
                onSuccess = { imported ->
                    BtbBackupManager.deleteCachedIncomingBackup(context, cacheId)
                    Toast.makeText(context, "Backup imported into ${imported.profileName}.", Toast.LENGTH_LONG).show()
                    if (imported.createdNewProfile) {
                        GlanceUpdateReceiver.cancelAlarms(context)
                        LiveGlanceForegroundService.stop(context)
                        ProfileRestartManager.restart(context)
                    } else {
                        GlanceUpdateReceiver.enqueueUpdate(context)
                        onClose()
                    }
                },
                onFailure = { error -> importError = error.message ?: "This backup could not be imported." }
            )
        }
    }

    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onClose, enabled = !isImporting) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Restore backup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        route.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Choose where to restore this BellTime backup. Replacing the current profile overwrites its saved timetable and selected backup data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (importError != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(
                        importError.orEmpty(),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (route.cacheId == null) {
                Text("Open a valid .btb backup file to try again.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Button(
                    onClick = { import(BackupImportTarget.CURRENT_PROFILE) },
                    enabled = !isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isImporting) CircularProgressIndicator(strokeWidth = 2.dp)
                    else Text("Overwrite current profile")
                }
                OutlinedButton(
                    onClick = { import(BackupImportTarget.NEW_PROFILE) },
                    enabled = !isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add as new profile") }
            }

            Spacer(Modifier.height(2.dp))
            TextButton(onClick = onClose, enabled = !isImporting, modifier = Modifier.align(Alignment.End)) {
                Text("Cancel")
            }
        }
    }
}
