package com.localbuzz.app.feature.trips.optimize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.usecase.trips.TripOptimizationChange
import com.localbuzz.app.domain.usecase.trips.TripOptimizationWarning

@Composable
fun OptimizeRoute(
    onNavigateBack: () -> Unit,
    viewModel: OptimizeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    OptimizeScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun OptimizeScreen(
    uiState: OptimizeUiState,
    onAction: (OptimizeUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(OptimizeUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Basic Optimization", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = "Analyzing your itinerary…")
            uiState.error != null -> ErrorState(message = "We couldn't prepare a proposal.", onRetry = { onAction(OptimizeUiAction.Retry) }, modifier = Modifier.padding(padding))
            uiState.proposal == null -> LoadingScreen(modifier = Modifier.padding(padding))
            else -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                InputsSummaryCard(uiState)
                if (uiState.didApply) {
                    AppliedBanner(uiState.canUndo, uiState.isApplying, onAction)
                } else if (uiState.proposal.isEmpty) {
                    EmptyState(
                        title = "No changes proposed",
                        description = uiState.proposal.summary,
                        icon = LocalBuzzIcons.TripsOutlined,
                        modifier = Modifier.padding(top = LocalBuzzDimens.space16),
                    )
                } else {
                    Text(
                        text = uiState.proposal.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                    )
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        if (uiState.proposal.warnings.isNotEmpty()) {
                            items(items = uiState.proposal.warnings, key = { it.hashCode() }) { warning -> WarningRow(warning) }
                        }
                        items(items = uiState.proposal.changes, key = { it.itemId }) { change -> ChangeRow(change, uiState.itemsById[change.itemId]?.title ?: change.itemId) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
                        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                    ) {
                        SecondaryButton(text = "Discard", onClick = onNavigateBack, modifier = Modifier.weight(1f))
                        PrimaryButton(text = "Accept", onClick = { onAction(OptimizeUiAction.Accept) }, isLoading = uiState.isApplying, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun InputsSummaryCard(uiState: OptimizeUiState) {
    val trip = uiState.trip ?: return
    Card(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
            Text(text = "Pace: ${trip.pace.name.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.bodyMedium)
            Text(text = "Transportation: ${trip.transportMode.name.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "Fixed items keep their place; only flexible items may be reordered.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WarningRow(warning: TripOptimizationWarning) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = warning.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ChangeRow(change: TripOptimizationChange, title: String) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)) {
        Row(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(imageVector = Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.padding(end = LocalBuzzDimens.space8))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(text = change.rationale, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AppliedBanner(canUndo: Boolean, isApplying: Boolean, onAction: (OptimizeUiAction) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Text(text = "Applied — your itinerary has been reordered.", style = MaterialTheme.typography.titleMedium)
        if (canUndo) {
            SecondaryButton(text = "Undo", onClick = { onAction(OptimizeUiAction.Undo) }, fullWidth = false, modifier = Modifier.padding(top = LocalBuzzDimens.space8))
        }
        if (isApplying) {
            Text(text = "Working…", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OptimizeScreenPreview() {
    LocalBuzzTheme {
        OptimizeScreen(uiState = OptimizeUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
