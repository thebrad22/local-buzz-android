package com.localbuzz.app.feature.admin.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

@Composable
fun AdminDashboardRoute(
    onOpenVerifications: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenModeration: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenMetrics: () -> Unit,
    onOpenConfig: () -> Unit,
    viewModel: AdminDashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AdminDashboardScreen(
        uiState = uiState,
        onRetry = viewModel::refresh,
        onOpenVerifications = onOpenVerifications,
        onOpenReports = onOpenReports,
        onOpenModeration = onOpenModeration,
        onOpenUsers = onOpenUsers,
        onOpenContent = onOpenContent,
        onOpenAuditLog = onOpenAuditLog,
        onOpenMetrics = onOpenMetrics,
        onOpenConfig = onOpenConfig,
    )
}

@Composable
private fun AdminDashboardScreen(
    uiState: AdminDashboardUiState,
    onRetry: () -> Unit,
    onOpenVerifications: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenModeration: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenMetrics: () -> Unit,
    onOpenConfig: () -> Unit,
) {
    val errorMessage = uiState.errorMessage
    Scaffold(topBar = { LocalBuzzTopBar(title = "Admin") }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = onRetry,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val counters = uiState.counters
                Column(modifier = Modifier.padding(padding).padding(LocalBuzzDimens.space16)) {
                    if (counters?.maintenanceEnabled == true) {
                        Card(modifier = Modifier.fillMaxWidth().padding(bottom = LocalBuzzDimens.space12)) {
                            Text(
                                text = "Maintenance mode is ON",
                                modifier = Modifier.padding(LocalBuzzDimens.space16),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                    ) {
                        items(dashboardTiles(counters)) { tile ->
                            DashboardTile(tile = tile, onClick = tileDestination(tile.id, onOpenVerifications, onOpenReports, onOpenModeration, onOpenUsers))
                        }
                        item { DashboardLinkTile("Content", onOpenContent) }
                        item { DashboardLinkTile("Audit log", onOpenAuditLog) }
                        item { DashboardLinkTile("Metrics", onOpenMetrics) }
                        item { DashboardLinkTile("Configuration", onOpenConfig) }
                    }
                }
            }
        }
    }
}

private data class DashboardTileData(val id: String, val label: String, val count: Int)

private fun dashboardTiles(counters: com.localbuzz.app.domain.usecase.admin.AdminDashboardCounters?): List<DashboardTileData> = listOfNotNull(
    counters?.let { DashboardTileData("verifications", "Pending verifications", it.pendingVerificationCount) },
    counters?.let { DashboardTileData("reports", "Open reports", it.openReportCount) },
    counters?.let { DashboardTileData("moderation", "Moderation queue", it.moderationQueueCount) },
    counters?.let { DashboardTileData("users", "Suspended users", it.suspendedUserCount) },
)

private fun tileDestination(
    id: String,
    onOpenVerifications: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenModeration: () -> Unit,
    onOpenUsers: () -> Unit,
): () -> Unit = when (id) {
    "verifications" -> onOpenVerifications
    "reports" -> onOpenReports
    "moderation" -> onOpenModeration
    "users" -> onOpenUsers
    else -> ({})
}

@Composable
private fun DashboardTile(tile: DashboardTileData, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = tile.count.toString(), style = MaterialTheme.typography.headlineMedium)
            Text(text = tile.label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DashboardLinkTile(label: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
