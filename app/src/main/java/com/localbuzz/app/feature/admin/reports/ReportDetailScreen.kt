package com.localbuzz.app.feature.admin.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.usecase.admin.ReportResolutionAction
import com.localbuzz.app.feature.admin.component.AdminReasonDialog

@Composable
fun ReportDetailRoute(
    onNavigateBack: () -> Unit,
    viewModel: ReportDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf<ReportResolutionAction?>(null) }
    var pendingNote by remember { mutableStateOf("") }

    LaunchedEffect(uiState.didComplete) { if (uiState.didComplete) onNavigateBack() }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Report", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.report == null -> ErrorState(
                message = uiState.errorMessage ?: "Not found.",
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val report = uiState.report!!
                Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(LocalBuzzDimens.space16),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    ) {
                        Text("Entity: ${report.entityType.value} (${report.entityId})", style = MaterialTheme.typography.titleMedium)
                        Text("Reason: ${report.reason}")
                        report.details?.let { Text("Details: $it") }
                        Text("Status: ${report.status.value}")
                        report.resolution?.let { Text("Notes on file: $it", style = MaterialTheme.typography.bodySmall) }
                        uiState.errorMessage?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val availableActions = actionsFor(report.entityType)
                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = LocalBuzzDimens.space16),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    ) {
                        items(availableActions) { action ->
                            FilterChip(
                                selected = false,
                                onClick = { pendingAction = action },
                                enabled = !uiState.isSubmitting,
                                label = { Text(action.label()) },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        AdminReasonDialog(
            title = action.label(),
            confirmLabel = "Confirm",
            reasonRequired = action == ReportResolutionAction.MARK_DUPLICATE,
            reasonLabel = if (action == ReportResolutionAction.MARK_DUPLICATE) "Duplicate report ID + notes" else "Notes (optional)",
            onConfirm = { note ->
                pendingAction = null
                pendingNote = note
                viewModel.requestResolve(action, note)
            },
            onDismiss = { pendingAction = null },
        )
    }

    if (uiState.showSelfSuspensionConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSelfSuspensionConfirmation,
            title = { Text("Suspend your own account?") },
            text = { Text("You're about to suspend the admin account you're currently signed in with. This is unusual — confirm you really mean to do this.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resolve(ReportResolutionAction.SUSPEND_USER, pendingNote, confirmSelfSuspension = true)
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissSelfSuspensionConfirmation) { Text("Cancel") } },
        )
    }
}

private fun actionsFor(entityType: ReportEntityType): List<ReportResolutionAction> = when (entityType) {
    ReportEntityType.USER -> listOf(
        ReportResolutionAction.DISMISS,
        ReportResolutionAction.ESCALATE,
        ReportResolutionAction.SUSPEND_USER,
        ReportResolutionAction.REACTIVATE_USER,
        ReportResolutionAction.ADD_NOTE,
        ReportResolutionAction.MARK_DUPLICATE,
    )
    ReportEntityType.BUZZ_MESSAGE -> listOf(
        ReportResolutionAction.DISMISS,
        ReportResolutionAction.ESCALATE,
        ReportResolutionAction.ADD_NOTE,
        ReportResolutionAction.MARK_DUPLICATE,
    )
    else -> ReportResolutionAction.entries
}

private fun ReportResolutionAction.label(): String = when (this) {
    ReportResolutionAction.DISMISS -> "Dismiss"
    ReportResolutionAction.HIDE -> "Hide content"
    ReportResolutionAction.REMOVE -> "Remove content"
    ReportResolutionAction.RESTORE -> "Restore content"
    ReportResolutionAction.ESCALATE -> "Escalate"
    ReportResolutionAction.SUSPEND_USER -> "Suspend user"
    ReportResolutionAction.REACTIVATE_USER -> "Reactivate user"
    ReportResolutionAction.ADD_NOTE -> "Add internal note"
    ReportResolutionAction.MARK_DUPLICATE -> "Mark duplicate"
}
