package com.localbuzz.app.feature.trips.optimization.proposal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationChange
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationProposal
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationWarning

@Composable
fun GeminiOptimizeProposalScreenRoute(
    onNavigateBack: () -> Unit,
    onDone: (String) -> Unit,
    onUseBasicOptimization: (String) -> Unit,
    viewModel: GeminiOptimizeProposalViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GeminiOptimizeProposalScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onDone = { onDone(uiState.tripId) },
        onUseBasicOptimization = { onUseBasicOptimization(uiState.tripId) },
    )
}

@Composable
private fun GeminiOptimizeProposalScreen(
    uiState: GeminiOptimizeProposalUiState,
    onAction: (GeminiOptimizeProposalUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onDone: () -> Unit,
    onUseBasicOptimization: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(GeminiOptimizeProposalUiAction.TransientMessageShown)
        }
    }

    val title = if (uiState.proposal?.usedFallback == true) {
        stringResource(R.string.gemini_optimize_proposal_basic_title)
    } else {
        stringResource(R.string.gemini_optimize_proposal_title)
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = title, onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = stringResource(R.string.gemini_optimize_proposal_loading))
            uiState.error is DomainError.QuotaExceeded -> ErrorState(
                message = stringResource(R.string.gemini_optimize_proposal_quota_exceeded),
                onRetry = { onAction(GeminiOptimizeProposalUiAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.error != null -> ErrorState(
                message = stringResource(R.string.gemini_optimize_proposal_error_title),
                onRetry = { onAction(GeminiOptimizeProposalUiAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.proposal == null -> LoadingScreen(modifier = Modifier.padding(padding))
            else -> ProposalContent(
                uiState = uiState,
                proposal = uiState.proposal,
                onAction = onAction,
                onDone = onDone,
                onUseBasicOptimization = onUseBasicOptimization,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun ProposalContent(
    uiState: GeminiOptimizeProposalUiState,
    proposal: GeminiTripOptimizationProposal,
    onAction: (GeminiOptimizeProposalUiAction) -> Unit,
    onDone: () -> Unit,
    onUseBasicOptimization: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (proposal.usedFallback) {
            NoticeBanner(stringResource(R.string.gemini_optimize_proposal_fallback_notice))
        }
        if (uiState.isStale) {
            NoticeBanner(stringResource(R.string.gemini_optimize_proposal_stale))
        }

        when {
            uiState.didApply -> AppliedBanner(uiState.canUndo, uiState.isApplying, onAction, onDone)
            proposal.isEmpty -> EmptyState(
                title = stringResource(R.string.gemini_optimize_proposal_no_changes),
                description = proposal.summary,
                icon = LocalBuzzIcons.TripsOutlined,
                modifier = Modifier.padding(top = LocalBuzzDimens.space16),
            )
            else -> {
                Text(
                    text = proposal.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                )
                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (proposal.warnings.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.gemini_optimize_proposal_conflicts_remaining)) }
                        items(items = proposal.warnings, key = { "w_${it.hashCode()}" }) { warning -> WarningRow(warning) }
                    }
                    item { SectionHeader(stringResource(R.string.gemini_optimize_proposal_moved)) }
                    items(items = proposal.applicableChanges, key = { it.itemId }) { change ->
                        ChangeRow(
                            change = change,
                            title = uiState.itemsById[change.itemId]?.title ?: change.itemId,
                            selected = change.itemId in uiState.selectedChangeItemIds,
                            onToggle = { onAction(GeminiOptimizeProposalUiAction.ToggleChangeSelection(change.itemId)) },
                        )
                    }
                    if (proposal.alternatives.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.gemini_optimize_proposal_alternatives)) }
                        item {
                            Text(
                                text = stringResource(R.string.gemini_optimize_proposal_alternatives_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                            )
                        }
                        items(items = proposal.alternatives, key = { "a_${it.hashCode()}" }) { alt ->
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)) {
                                Column(modifier = Modifier.padding(LocalBuzzDimens.space12)) {
                                    Text(text = alt.title, style = MaterialTheme.typography.titleSmall)
                                    Text(text = alt.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (proposal.limitations.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.gemini_optimize_proposal_limitations)) }
                        items(items = proposal.limitations, key = { it }) { limitation ->
                            Text(
                                text = limitation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                            )
                        }
                    }
                }
                ActionRow(uiState, proposal, onAction, onUseBasicOptimization)
            }
        }
    }
}

@Composable
private fun ActionRow(
    uiState: GeminiOptimizeProposalUiState,
    proposal: GeminiTripOptimizationProposal,
    onAction: (GeminiOptimizeProposalUiAction) -> Unit,
    onUseBasicOptimization: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12)) {
            SecondaryButton(
                text = if (uiState.selectedChangeItemIds.size == proposal.applicableChanges.size) {
                    stringResource(R.string.gemini_optimize_proposal_cancel)
                } else {
                    stringResource(R.string.gemini_optimize_proposal_apply_all)
                },
                onClick = {
                    if (uiState.selectedChangeItemIds.size == proposal.applicableChanges.size) {
                        onAction(GeminiOptimizeProposalUiAction.DeselectAll)
                    } else {
                        onAction(GeminiOptimizeProposalUiAction.SelectAll)
                    }
                },
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = if (uiState.selectedChangeItemIds.size == proposal.applicableChanges.size) {
                    stringResource(R.string.gemini_optimize_proposal_apply_all)
                } else {
                    stringResource(R.string.gemini_optimize_proposal_apply_selected)
                },
                onClick = { onAction(GeminiOptimizeProposalUiAction.Apply) },
                enabled = uiState.selectedChangeItemIds.isNotEmpty(),
                isLoading = uiState.isApplying,
                modifier = Modifier.weight(1f),
            )
        }
        SecondaryButton(
            text = stringResource(R.string.gemini_optimize_proposal_use_basic),
            onClick = onUseBasicOptimization,
            modifier = Modifier.padding(top = LocalBuzzDimens.space8),
        )
    }
}

@Composable
private fun NoticeBanner(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(text = message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(LocalBuzzDimens.space12))
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
    )
}

@Composable
private fun WarningRow(warning: GeminiTripOptimizationWarning) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Filled.Warning, contentDescription = null, modifier = Modifier.padding(end = LocalBuzzDimens.space8))
        Text(text = warning.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ChangeRow(change: GeminiTripOptimizationChange, title: String, selected: Boolean, onToggle: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)) {
        Row(modifier = Modifier.padding(LocalBuzzDimens.space12), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            Icon(imageVector = Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.padding(end = LocalBuzzDimens.space8))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(text = change.rationale, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AppliedBanner(canUndo: Boolean, isApplying: Boolean, onAction: (GeminiOptimizeProposalUiAction) -> Unit, onDone: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Text(text = stringResource(R.string.gemini_optimize_proposal_applied), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12), modifier = Modifier.padding(top = LocalBuzzDimens.space8)) {
            if (canUndo) {
                SecondaryButton(text = stringResource(R.string.gemini_optimize_proposal_undo), onClick = { onAction(GeminiOptimizeProposalUiAction.Undo) }, fullWidth = false)
            }
            PrimaryButton(text = "Done", onClick = onDone, fullWidth = false, isLoading = isApplying)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiOptimizeProposalScreenPreview() {
    LocalBuzzTheme {
        GeminiOptimizeProposalScreen(
            uiState = GeminiOptimizeProposalUiState(tripId = "trip-1", isLoading = true),
            onAction = {},
            onNavigateBack = {},
            onDone = {},
            onUseBasicOptimization = {},
        )
    }
}
