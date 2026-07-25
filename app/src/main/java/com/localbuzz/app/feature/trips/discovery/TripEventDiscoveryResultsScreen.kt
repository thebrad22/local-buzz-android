package com.localbuzz.app.feature.trips.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.feature.trips.discovery.component.DiscoveredEventCard

@Composable
fun TripEventDiscoveryResultsScreen(
    uiState: TripEventDiscoveryUiState,
    onAction: (TripEventDiscoveryUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenDetail: (String) -> Unit,
    isAlreadySaved: (DiscoveredEventCandidate) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(TripEventDiscoveryUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            LocalBuzzTopBar(
                title = "Events near you",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onOpenFilters) {
                        Icon(imageVector = Icons.Filled.Tune, contentDescription = "Filters")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isSearching -> SearchLoadingContent(uiState.searchPhase, modifier = Modifier.padding(padding))
            uiState.searchError != null -> ErrorState(
                message = errorMessageFor(uiState.searchError),
                onRetry = { onAction(TripEventDiscoveryUiAction.Search) },
                modifier = Modifier.padding(padding),
            )
            uiState.resultStatus == EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED -> EmptyState(
                title = "Search not available yet",
                description = uiState.resultMessage ?: "External event search isn't set up yet. For now, you can add LocalBuzz's own events, or add items manually.",
                icon = LocalBuzzIcons.TripsOutlined,
                modifier = Modifier.padding(padding),
            )
            uiState.quota?.remaining == 0 && uiState.candidates.isEmpty() -> EmptyState(
                title = "Daily search limit reached",
                description = "You've used all ${uiState.quota.limit} of today's event searches. Try again after ${uiState.quota.resetDate}.",
                icon = LocalBuzzIcons.TripsOutlined,
                modifier = Modifier.padding(padding),
            )
            uiState.hasSearched && uiState.candidates.isEmpty() -> EmptyState(
                title = "No events found",
                description = uiState.resultMessage ?: "No events were found for this search. Try widening your filters or search radius.",
                icon = LocalBuzzIcons.TripsOutlined,
                modifier = Modifier.padding(padding),
            )
            else -> Column(modifier = Modifier
                .fillMaxSize()
                .padding(padding)) {
                if (uiState.resultStatus == EventDiscoveryResultStatus.PARTIAL && uiState.resultMessage != null) {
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
                        DiscoveredEventCard(
                            candidate = candidate,
                            alreadySaved = isAlreadySaved(candidate),
                            isSaving = uiState.savingCandidateId == candidate.candidateId,
                            onVerifyDetails = { onOpenDetail(candidate.candidateId) },
                            onSave = { onAction(TripEventDiscoveryUiAction.SaveCandidate(candidate)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchLoadingContent(phase: EventDiscoverySearchPhase?, modifier: Modifier = Modifier) {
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

private fun phaseLabel(phase: EventDiscoverySearchPhase?): String = when (phase) {
    EventDiscoverySearchPhase.CHECKING_CACHE -> "Checking cached results…"
    EventDiscoverySearchPhase.SEARCHING_SOURCES -> "Searching trusted sources…"
    EventDiscoverySearchPhase.STRUCTURING_DETAILS -> "Structuring event details…"
    EventDiscoverySearchPhase.VALIDATING_RESULTS -> "Validating results…"
    null -> "Searching…"
}

private fun errorMessageFor(error: DomainError): String = when (error) {
    DomainError.QuotaExceeded -> "You've reached today's event-search limit. Try again tomorrow."
    DomainError.Offline -> "You're offline — check your connection and try again."
    DomainError.Network -> "The search timed out. Try again."
    DomainError.BackendUnavailable -> "External event search isn't set up yet."
    DomainError.NotFound -> "This trip could no longer be found."
    DomainError.PermissionDenied -> "You don't have access to search events for this trip."
    else -> "We couldn't search for events right now."
}

@Preview(showBackground = true)
@Composable
private fun TripEventDiscoveryResultsScreenPreview() {
    LocalBuzzTheme {
        TripEventDiscoveryResultsScreen(
            uiState = TripEventDiscoveryUiState(isLoadingTrip = false, hasSearched = true, resultStatus = EventDiscoveryResultStatus.EMPTY),
            onAction = {},
            onNavigateBack = {},
            onOpenFilters = {},
            onOpenDetail = {},
            isAlreadySaved = { false },
        )
    }
}
