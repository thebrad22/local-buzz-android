package com.localbuzz.app.feature.account.export

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.DataExportRequest
import com.localbuzz.app.domain.model.DataExportStatus
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DataExportRoute(
    onNavigateBack: () -> Unit,
    viewModel: DataExportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(uiState.downloadUrlToOpen) {
        uiState.downloadUrlToOpen?.let {
            ExternalIntents.launchWebsite(context, it)
            viewModel.onAction(DataExportUiAction.DownloadUrlOpened)
        }
    }
    DataExportScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun DataExportScreen(
    uiState: DataExportUiState,
    onAction: (DataExportUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a").withZone(ZoneId.systemDefault())

    Scaffold(topBar = { LocalBuzzTopBar(title = "Export my data", onNavigateBack = onNavigateBack) }) { padding ->
        if (uiState.isLoading) {
            LoadingScreen(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16)) {
            Text(
                text = "Your export includes your account and private profile, saved items, trips, businesses you own or manage, events/specials you authored, Buzz messages, blocked users, and notification preferences. It never includes other users' data, moderation notes, or payment details.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            PrimaryButton(
                text = "Request export",
                onClick = { onAction(DataExportUiAction.RequestExport) },
                isLoading = uiState.isRequesting,
                enabled = uiState.latestRequest?.status !in setOf(DataExportStatus.REQUESTED, DataExportStatus.PROCESSING),
            )
            if (uiState.errorMessage != null) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(text = uiState.errorMessage, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            HorizontalDivider()
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Text(text = "Export history", style = MaterialTheme.typography.titleSmall)

            if (uiState.requests.isEmpty()) {
                Text(
                    text = "No export requests yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                )
            } else {
                uiState.requests.forEach { request ->
                    ListItem(
                        headlineContent = { Text(request.status.toDisplayLabel()) },
                        supportingContent = {
                            Text(request.requestedAt?.let { "Requested ${formatter.format(it)}" } ?: "")
                        },
                        trailingContent = {
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                if (request.status == DataExportStatus.READY) {
                                    TextButton(
                                        onClick = { onAction(DataExportUiAction.DownloadRequested(request.id)) },
                                        enabled = uiState.requestIdResolvingDownload != request.id,
                                    ) {
                                        Text(if (uiState.requestIdResolvingDownload == request.id) "Preparing…" else "Download")
                                    }
                                }
                                TextButton(onClick = { onAction(DataExportUiAction.DeleteRequested(request.id)) }) {
                                    Text("Delete")
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (uiState.pendingDeleteRequestId != null) {
        ConfirmationDialog(
            title = "Delete this export?",
            text = "This removes the export record and its downloadable file.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onAction(DataExportUiAction.DeleteConfirmed) },
            onDismiss = { onAction(DataExportUiAction.DeleteDismissed) },
        )
    }
}

private fun DataExportStatus.toDisplayLabel(): String = when (this) {
    DataExportStatus.REQUESTED -> "Requested"
    DataExportStatus.PROCESSING -> "Processing"
    DataExportStatus.READY -> "Ready to download"
    DataExportStatus.FAILED -> "Failed"
    DataExportStatus.EXPIRED -> "Expired"
    DataExportStatus.DOWNLOADED -> "Downloaded"
    DataExportStatus.UNKNOWN -> "Unknown"
}

@Preview(showBackground = true)
@Composable
private fun DataExportScreenPreview() {
    LocalBuzzTheme {
        DataExportScreen(uiState = DataExportUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
