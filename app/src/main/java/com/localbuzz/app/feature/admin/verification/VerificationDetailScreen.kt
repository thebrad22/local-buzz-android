package com.localbuzz.app.feature.admin.verification

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.feature.admin.component.AdminReasonDialog

@Composable
fun VerificationDetailRoute(
    onNavigateBack: () -> Unit,
    viewModel: VerificationDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showApproveDialog by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.didComplete) { if (uiState.didComplete) onNavigateBack() }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Verification request", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.request == null -> ErrorState(
                message = uiState.errorMessage ?: "Not found.",
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val request = uiState.request!!
                Column(
                    modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    Text("Business ID: ${request.businessId}", style = MaterialTheme.typography.titleMedium)
                    Text("Requested by: ${request.requesterUid}")
                    Text("Method: ${request.method.name.lowercase()}")
                    request.businessEmail?.let { Text("Business email: $it") }
                    request.businessPhone?.let { Text("Business phone: $it") }
                    request.notes?.let { Text("Notes: $it") }
                    Text("Status: ${request.status.name.lowercase()}")
                    if (request.evidenceStoragePath != null) {
                        Text(
                            "Evidence is on file (not publicly accessible) — a signed/authenticated download " +
                                "link isn't wired up yet in this environment; see Storage rules for the raw path.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    uiState.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (request.status.name == "PENDING") {
                        PrimaryButton(text = "Approve", onClick = { showApproveDialog = true }, isLoading = uiState.isSubmitting)
                        SecondaryButton(text = "Reject", onClick = { showRejectDialog = true }, enabled = !uiState.isSubmitting)
                    }
                }
            }
        }
    }

    if (showApproveDialog) {
        AdminReasonDialog(
            title = "Approve verification",
            confirmLabel = "Approve",
            reasonLabel = "Notes (optional)",
            onConfirm = { reason -> showApproveDialog = false; viewModel.approve(reason) },
            onDismiss = { showApproveDialog = false },
        )
    }
    if (showRejectDialog) {
        AdminReasonDialog(
            title = "Reject verification",
            confirmLabel = "Reject",
            reasonLabel = "Reason (required)",
            reasonRequired = true,
            onConfirm = { reason -> showRejectDialog = false; viewModel.reject(reason) },
            onDismiss = { showRejectDialog = false },
        )
    }
}
