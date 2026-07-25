package com.localbuzz.app.feature.home.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.feature.home.HomeUiAction
import com.localbuzz.app.feature.home.ReportReasons
import com.localbuzz.app.feature.home.ReportSheetUiState

/** The minimal report flow (`APP_SPEC.md` §"Reporting behavior"): reason
 * selection, optional details, submit, confirmation — a plain dialog rather
 * than a full moderation UI, which arrives later. */
@Composable
fun ReportDialog(state: ReportSheetUiState, onAction: (HomeUiAction) -> Unit, onDismiss: () -> Unit) {
    if (state.didSubmit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
            title = { Text("Report submitted") },
            text = { Text("Thanks for letting us know — our team will review this.") },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onAction(HomeUiAction.SubmitReport) }, enabled = !state.isSubmitting) {
                Text(if (state.isSubmitting) "Submitting…" else "Submit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Report this content") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                ReportReasons.ALL.forEach { reason ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(HomeUiAction.ReportReasonSelected(reason)) },
                    ) {
                        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = state.selectedReason == reason,
                                onClick = { onAction(HomeUiAction.ReportReasonSelected(reason)) },
                            )
                            Text(reason)
                        }
                    }
                }
                LocalBuzzTextField(
                    value = state.details,
                    onValueChange = { onAction(HomeUiAction.ReportDetailsChanged(it)) },
                    label = "Additional details (optional)",
                    modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                )
                if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                    )
                }
            }
        },
    )
}
