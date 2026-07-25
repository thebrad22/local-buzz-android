package com.localbuzz.app.feature.admin.moderation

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
import com.localbuzz.app.domain.usecase.admin.ContentModerationAction
import com.localbuzz.app.feature.admin.component.AdminReasonDialog

@Composable
fun ModerationDetailRoute(
    onNavigateBack: () -> Unit,
    viewModel: ModerationDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf<ContentModerationAction?>(null) }

    LaunchedEffect(uiState.didComplete) { if (uiState.didComplete) onNavigateBack() }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Moderation item", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.item == null -> ErrorState(
                message = uiState.errorMessage ?: "Not found.",
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val item = uiState.item!!
                Column(
                    modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    Text("Entity: ${item.entityType.value} (${item.entityId})", style = MaterialTheme.typography.titleMedium)
                    Text("Reason/label: ${item.reason}")
                    Text("Flagged by: ${item.flaggedBy}")
                    Text("Status: ${item.status.value}")
                    uiState.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    PrimaryButton(text = "Hide", onClick = { pendingAction = ContentModerationAction.HIDE }, isLoading = uiState.isSubmitting)
                    SecondaryButton(text = "Remove", onClick = { pendingAction = ContentModerationAction.REMOVE }, enabled = !uiState.isSubmitting)
                    SecondaryButton(text = "Restore (dismiss)", onClick = { pendingAction = ContentModerationAction.RESTORE }, enabled = !uiState.isSubmitting)
                }
            }
        }
    }

    pendingAction?.let { action ->
        AdminReasonDialog(
            title = "${action.name.lowercase().replaceFirstChar { it.uppercase() }} content",
            confirmLabel = "Confirm",
            onConfirm = { reason -> pendingAction = null; viewModel.moderate(action, reason) },
            onDismiss = { pendingAction = null },
        )
    }
}
