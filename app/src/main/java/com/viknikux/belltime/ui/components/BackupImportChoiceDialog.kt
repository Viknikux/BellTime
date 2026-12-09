package com.viknikux.belltime.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun BackupImportChoiceDialog(
    onOverwrite: () -> Unit,
    onAddAsNewProfile: () -> Unit,
    onCancel: () -> Unit,
    isBusy: Boolean = false
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onCancel() },
        title = { Text("Import BellTime backup?") },
        text = {
            Text(
                "This app already has saved data. Choose whether to replace the current profile " +
                    "or import the backup as a separate profile."
            )
        },
        confirmButton = {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Button(onClick = onOverwrite, enabled = !isBusy) {
                    Text("Overwrite current profile")
                }
                TextButton(onClick = onAddAsNewProfile, enabled = !isBusy) {
                    Text("Add as new profile")
                }
                TextButton(onClick = onCancel, enabled = !isBusy) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    )
}
