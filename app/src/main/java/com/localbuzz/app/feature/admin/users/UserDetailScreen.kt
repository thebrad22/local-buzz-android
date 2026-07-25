package com.localbuzz.app.feature.admin.users

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.feature.admin.component.AdminReasonDialog

@Composable
fun UserDetailRoute(
    onNavigateBack: () -> Unit,
    viewModel: UserDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSuspendDialog by remember { mutableStateOf(false) }
    var showReactivateDialog by remember { mutableStateOf(false) }
    var selfSuspensionConfirmed by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.didComplete) { if (uiState.didComplete) onNavigateBack() }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Account", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.user == null -> ErrorState(
                message = uiState.errorMessage ?: "Not found.",
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val user = uiState.user!!
                Column(
                    modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    Text(user.displayName?.takeIf { it.isNotBlank() } ?: user.uid, style = MaterialTheme.typography.titleMedium)
                    Text("UID: ${user.uid}")
                    user.email?.let { Text("Email: $it") }
                    Text("Status: ${user.accountStatus.value}")
                    if (uiState.isSelf) {
                        Text(
                            "This is your own account.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    uiState.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (user.accountStatus == AccountStatus.SUSPENDED) {
                        PrimaryButton(text = "Reactivate", onClick = { showReactivateDialog = true }, isLoading = uiState.isSubmitting)
                    } else {
                        SecondaryButton(
                            text = "Suspend",
                            onClick = {
                                viewModel.requestSuspend()
                                if (!uiState.isSelf) showSuspendDialog = true
                            },
                            enabled = !uiState.isSubmitting,
                        )
                    }
                }
            }
        }
    }

    if (showSuspendDialog) {
        AdminReasonDialog(
            title = "Suspend account",
            confirmLabel = "Suspend",
            reasonRequired = true,
            reasonLabel = "Reason (required)",
            onConfirm = { reason ->
                showSuspendDialog = false
                viewModel.suspend(reason, confirmSelf = selfSuspensionConfirmed)
                selfSuspensionConfirmed = false
            },
            onDismiss = { showSuspendDialog = false; selfSuspensionConfirmed = false },
        )
    }
    if (showReactivateDialog) {
        AdminReasonDialog(
            title = "Reactivate account",
            confirmLabel = "Reactivate",
            reasonLabel = "Notes (optional)",
            onConfirm = { note -> showReactivateDialog = false; viewModel.reactivate(note) },
            onDismiss = { showReactivateDialog = false },
        )
    }
    if (uiState.showSelfSuspensionConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSelfSuspensionConfirmation,
            title = { Text("Suspend your own account?") },
            text = { Text("You're about to suspend the admin account you're currently signed in with. This is unusual — confirm you really mean to do this.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissSelfSuspensionConfirmation()
                    selfSuspensionConfirmed = true
                    showSuspendDialog = true
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissSelfSuspensionConfirmation) { Text("Cancel") } },
        )
    }
}
