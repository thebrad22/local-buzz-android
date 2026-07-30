package com.localbuzz.app.feature.business.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryResultStatus
import com.localbuzz.app.feature.business.discovery.component.DiscoveredBusinessCard

@Composable
fun BusinessDiscoveryResultsScreen(
    uiState: BusinessDiscoveryUiState,
    onAction: (BusinessDiscoveryUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onClaim: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(BusinessDiscoveryUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Businesses near you", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isSearching -> SearchLoadingContent(uiState.searchPhase, modifier = Modifier.padding(padding))
            uiState.searchError != null -> ErrorState(
                message = errorMessageFor(uiState.searchError),
                onRetry = { onAction(BusinessDiscoveryUiAction.Search) },
                modifier = Modifier.padding(padding),
            )
            uiState.resultStatus == BusinessDiscoveryResultStatus.SERVICE_NOT_CONFIGURED -> EmptyState(
                title = "Search not available yet",
                description = uiState.resultMessage ?: "External business search isn't set up yet.",
                icon = LocalBuzzIcons.Business,
                modifier = Modifier.padding(padding),
            )
            uiState.quota?.remaining == 0 && uiState.candidates.isEmpty() -> EmptyState(
                title = "Daily search limit reached",
                description = "You've used all ${uiState.quota.limit} of today's business searches. Try again after ${uiState.quota.resetDate}.",
                icon = LocalBuzzIcons.Business,
                modifier = Modifier.padding(padding),
            )
            uiState.hasSearched && uiState.candidates.isEmpty() -> EmptyState(
                title = "No businesses found",
                description = uiState.resultMessage ?: "No unregistered businesses were found for this search. Try a wider radius.",
                icon = LocalBuzzIcons.Business,
                modifier = Modifier.padding(padding),
            )
            else -> Column(modifier = Modifier
                .fillMaxSize()
                .padding(padding)) {
                if (uiState.resultStatus == BusinessDiscoveryResultStatus.PARTIAL && uiState.resultMessage != null) {
                    Text(
                        text = uiState.resultMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(LocalBuzzDimens.space16),
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    items(items = uiState.candidates, key = { it.candidateId }) { candidate ->
                        DiscoveredBusinessCard(
                            candidate = candidate,
                            onViewDetails = { onOpenDetail(candidate.candidateId) },
                            onClaim = { onClaim(candidate.candidateId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchLoadingContent(phase: BusinessDiscoverySearchPhase?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Text(
            text = phaseLabel(phase),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = LocalBuzzDimens.space16),
        )
    }
}

private fun phaseLabel(phase: BusinessDiscoverySearchPhase?): String = when (phase) {
    BusinessDiscoverySearchPhase.CHECKING_CACHE -> "Checking cached results…"
    BusinessDiscoverySearchPhase.SEARCHING_SOURCES -> "Searching trusted sources…"
    BusinessDiscoverySearchPhase.STRUCTURING_DETAILS -> "Structuring business details…"
    BusinessDiscoverySearchPhase.VALIDATING_RESULTS -> "Validating results…"
    null -> "Searching…"
}

private fun errorMessageFor(error: DomainError): String = when (error) {
    DomainError.QuotaExceeded -> "You've reached today's business-search limit. Try again tomorrow."
    DomainError.Offline -> "You're offline — check your connection and try again."
    DomainError.Network -> "The search timed out. Try again."
    DomainError.BackendUnavailable -> "External business search isn't set up yet."
    else -> "We couldn't search for businesses right now."
}

@Preview(showBackground = true)
@Composable
private fun BusinessDiscoveryResultsScreenPreview() {
    LocalBuzzTheme {
        BusinessDiscoveryResultsScreen(
            uiState = BusinessDiscoveryUiState(hasSearched = true, resultStatus = BusinessDiscoveryResultStatus.EMPTY),
            onAction = {},
            onNavigateBack = {},
            onOpenDetail = {},
            onClaim = {},
        )
    }
}
