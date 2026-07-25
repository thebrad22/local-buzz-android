package com.localbuzz.app.feature.admin.moderation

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
import com.localbuzz.app.domain.usecase.admin.ModerationQueueItem

@Composable
fun ModerationQueueRoute(
    onNavigateBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    viewModel: ModerationQueueViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorMessage = uiState.errorMessage
    Scaffold(topBar = { LocalBuzzTopBar(title = "Moderation queue", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            uiState.items.isEmpty() -> Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space24),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { Text("Nothing pending in the moderation queue.") }
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(LocalBuzzDimens.space16),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
            ) {
                items(uiState.items, key = { it.id }) { item ->
                    ModerationRow(item = item, onClick = { onOpenItem(item.id) })
                }
            }
        }
    }
}

@Composable
private fun ModerationRow(item: ModerationQueueItem, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = "${item.entityType.value} · ${item.reason}", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Flagged by ${item.flaggedBy} · ${item.status.value}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
