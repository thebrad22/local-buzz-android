package com.localbuzz.app.feature.admin.audit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.usecase.admin.AdminAuditLogEntry

@Composable
fun AuditLogRoute(
    onNavigateBack: () -> Unit,
    viewModel: AuditLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorMessage = uiState.errorMessage
    Scaffold(topBar = { LocalBuzzTopBar(title = "Audit log", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            uiState.entries.isEmpty() -> Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space24),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { Text("No audit log entries yet.") }
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(LocalBuzzDimens.space16),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
            ) {
                items(uiState.entries, key = { it.id }) { entry -> AuditLogRow(entry) }
            }
        }
    }
}

@Composable
private fun AuditLogRow(entry: AdminAuditLogEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = entry.actionType, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${entry.entityType}: ${entry.entityId}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "by ${entry.actorUid} (${entry.actorRoles.joinToString(", ")})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            entry.beforeSummary?.let { Text("Before: $it", style = MaterialTheme.typography.bodySmall) }
            entry.afterSummary?.let { Text("After: $it", style = MaterialTheme.typography.bodySmall) }
            entry.reason?.let { Text("Reason: $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
