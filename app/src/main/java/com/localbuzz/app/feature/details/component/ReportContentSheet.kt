package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType

/** Reusable report vocabulary (`APP_SPEC.md`'s Chunk 6 list) — a superset
 * of Home's own `feature.home.HomeUiState.ReportReasons` that adds
 * "Business closed", relevant once Business detail can be reported too. */
object DetailReportReasons {
    const val INCORRECT_INFORMATION = "Incorrect information"
    const val CANCELLED_OR_EXPIRED = "Cancelled or expired"
    const val DUPLICATE = "Duplicate"
    const val MISLEADING = "Misleading"
    const val SPAM = "Spam"
    const val INAPPROPRIATE_CONTENT = "Inappropriate content"
    const val BUSINESS_CLOSED = "Business closed"
    const val OTHER = "Other"

    val ALL = listOf(
        INCORRECT_INFORMATION, CANCELLED_OR_EXPIRED, DUPLICATE, MISLEADING,
        SPAM, INAPPROPRIATE_CONTENT, BUSINESS_CLOSED, OTHER,
    )
}

/** State for the shared [ReportContentSheet] — each detail ViewModel owns
 * one of these as a nullable field (`reportSheet: ReportSheetState?`),
 * mirroring `feature.home.HomeUiState`'s established shape. */
data class ReportSheetState(
    val entityType: ReportEntityType,
    val entityId: String,
    val selectedReason: String? = null,
    val details: String = "",
    val isSubmitting: Boolean = false,
    val didSubmit: Boolean = false,
    val errorMessage: String? = null,
    val cooldownActive: Boolean = false,
) {
    val canSubmit: Boolean get() = selectedReason != null && !isSubmitting && !didSubmit && !cooldownActive
}

/**
 * Rendered inside a `ModalBottomSheet` by each detail screen (same pattern
 * as `HomeLocationSheetContent`/`HomeScreen`). Requires authentication and
 * never exposes other users' prior reports (`APP_SPEC.md`) — both enforced
 * by the caller/`ReportRepository`, not this purely-presentational
 * Composable.
 */
@Composable
fun ReportContentSheet(
    state: ReportSheetState,
    onReasonSelected: (String) -> Unit,
    onDetailsChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    reasons: List<String> = DetailReportReasons.ALL,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(LocalBuzzDimens.space16),
        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
    ) {
        if (state.didSubmit) {
            Text(text = "Report submitted", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Thanks — our team reviews every report.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        Text(text = "Report this ${state.entityType.value}", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Reports are reviewed by our team. This report isn't shared with anyone else.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        reasons.forEach { reason ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = state.selectedReason == reason, onClick = { onReasonSelected(reason) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = state.selectedReason == reason, onClick = { onReasonSelected(reason) })
                Text(text = reason, style = MaterialTheme.typography.bodyMedium)
            }
        }

        OutlinedTextField(
            value = state.details,
            onValueChange = { if (it.length <= Report.MAX_DETAILS_LENGTH) onDetailsChanged(it) },
            label = { Text("Additional details (optional)") },
            modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("${state.details.length}/${Report.MAX_DETAILS_LENGTH}") },
        )

        if (state.cooldownActive) {
            Text(
                text = "You've submitted a report recently — please wait a moment before submitting another.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.errorMessage != null) {
            Text(text = state.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        PrimaryButton(text = "Submit report", onClick = onSubmit, enabled = state.canSubmit, isLoading = state.isSubmitting)
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportContentSheetPreview() {
    LocalBuzzTheme {
        ReportContentSheet(
            state = ReportSheetState(entityType = ReportEntityType.EVENT, entityId = "demo", selectedReason = DetailReportReasons.SPAM),
            onReasonSelected = {},
            onDetailsChanged = {},
            onSubmit = {},
        )
    }
}
