package com.localbuzz.app.feature.admin.verification

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.localbuzz.app.domain.model.BusinessVerificationRequest

@Composable
fun VerificationQueueRoute(
    onNavigateBack: () -> Unit,
    onOpenRequest: (String) -> Unit,
    viewModel: VerificationQueueViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorMessage = uiState.errorMessage
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Business verifications", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            uiState.requests.isEmpty() -> Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space24),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { Text("No pending verification requests.") }
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(LocalBuzzDimens.space16),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
            ) {
                items(uiState.requests, key = { it.id }) { request ->
                    VerificationRequestRow(request = request, onClick = { onOpenRequest(request.id) })
                }
            }
        }
    }
}

@Composable
private fun VerificationRequestRow(request: BusinessVerificationRequest, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = "Business ${request.businessId}", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Requested by ${request.requesterUid} · ${request.method.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
