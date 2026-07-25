package com.localbuzz.app.feature.admin.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Shared confirmation dialog for any admin action that needs a free-text
 * reason/note (hide, remove, reject, suspend, dismiss, ...) — one
 * component instead of duplicating the same `AlertDialog` shape across
 * every detail screen. [reasonRequired] disables Confirm until non-blank
 * (verification rejections and account suspensions always require one;
 * dismiss/hide/restore leave it optional). */
@Composable
fun AdminReasonDialog(
    title: String,
    confirmLabel: String,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit,
    reasonRequired: Boolean = false,
    reasonLabel: String = "Reason",
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text(reasonLabel) },
                modifier = Modifier,
                minLines = 2,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(reason.trim()) },
                enabled = !reasonRequired || reason.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
