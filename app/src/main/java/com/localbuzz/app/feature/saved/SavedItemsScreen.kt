package com.localbuzz.app.feature.saved

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.feature.details.format.SpecialExpirationFormatter
import com.localbuzz.app.feature.home.format.DistanceFormatter
import java.time.Instant
import java.time.ZoneId

@Composable
fun SavedItemsScreen(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    viewModel: SavedViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(SavedUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { LocalBuzzTopBar(title = "Saved items", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = SavedTab.entries.indexOf(uiState.selectedTab)) {
                SavedTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { viewModel.onAction(SavedUiAction.SelectTab(tab)) },
                        text = { Text(tab.label()) },
                    )
                }
            }

            when {
                uiState.isLoading -> LoadingScreen()
                uiState.errorMessage != null && currentList(uiState).isEmpty() -> ErrorState(
                    message = uiState.errorMessage!!,
                    onRetry = { viewModel.onAction(SavedUiAction.Retry) },
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                )
                currentList(uiState).isEmpty() -> EmptyState(
                    title = "Nothing saved yet",
                    description = "Bookmark ${uiState.selectedTab.label().lowercase()} to find them here.",
                    icon = LocalBuzzIcons.EmptyInbox,
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                )
                else -> Column {
                    SortRow(uiState = uiState, onAction = viewModel::onAction)
                    LazyColumn(
                        contentPadding = PaddingValues(LocalBuzzDimens.space16),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                    ) {
                        items(currentList(uiState), key = { it.savedItem.id }) { entry ->
                            SavedEntryRow(
                                entry = entry,
                                isUnsavePending = entry.savedItem.id in uiState.pendingUnsaveIds,
                                onOpen = {
                                    when (entry) {
                                        is SavedEntry.EventEntry -> onOpenEvent(entry.event.id)
                                        is SavedEntry.SpecialEntry -> onOpenSpecial(entry.special.id)
                                        is SavedEntry.BusinessEntry -> onOpenBusiness(entry.business.id)
                                        is SavedEntry.Unavailable -> Unit
                                    }
                                },
                                onUnsave = { viewModel.onAction(SavedUiAction.Unsave(entry)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun currentList(uiState: SavedUiState): List<SavedEntry> = when (uiState.selectedTab) {
    SavedTab.EVENTS -> uiState.events
    SavedTab.SPECIALS -> uiState.specials
    SavedTab.BUSINESSES -> uiState.businesses
}

private fun SavedTab.label(): String = when (this) {
    SavedTab.EVENTS -> "Events"
    SavedTab.SPECIALS -> "Specials"
    SavedTab.BUSINESSES -> "Businesses"
}

@Composable
private fun SortRow(uiState: SavedUiState, onAction: (SavedUiAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = when (uiState.selectedTab) {
        SavedTab.EVENTS -> uiState.eventSort.label
        SavedTab.SPECIALS -> uiState.specialSort.label
        SavedTab.BUSINESSES -> uiState.businessSort.label
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = { expanded = true }) { Text("Sort: $currentLabel") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when (uiState.selectedTab) {
                SavedTab.EVENTS -> EventSortOption.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { expanded = false; onAction(SavedUiAction.ChangeEventSort(option)) })
                }
                SavedTab.SPECIALS -> SpecialSortOption.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { expanded = false; onAction(SavedUiAction.ChangeSpecialSort(option)) })
                }
                SavedTab.BUSINESSES -> BusinessSortOption.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { expanded = false; onAction(SavedUiAction.ChangeBusinessSort(option)) })
                }
            }
        }
    }
}

@Composable
private fun SavedEntryRow(entry: SavedEntry, isUnsavePending: Boolean, onOpen: () -> Unit, onUnsave: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(enabled = entry !is SavedEntry.Unavailable, onClick = onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                when (entry) {
                    is SavedEntry.EventEntry -> {
                        Text(text = entry.event.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = entry.event.startAt.atZone(zoneOrDefault(entry.event.timezone)).toLocalDate().toString(),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (entry.event.status.name == "CANCELLED") Text(text = "Cancelled", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (entry.event.status.name == "EXPIRED") Text(text = "Ended", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        entry.distanceMiles?.let { Text(text = "${DistanceFormatter.format(it)} away", style = MaterialTheme.typography.bodySmall) }
                    }
                    is SavedEntry.SpecialEntry -> {
                        Text(text = entry.special.title, style = MaterialTheme.typography.titleSmall)
                        entry.businessName?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                        val now = Instant.now()
                        val zone = zoneOrDefault(entry.special.timezone)
                        Text(
                            text = if (entry.special.expiresAt.isAfter(now)) SpecialExpirationFormatter.format(entry.special.expiresAt, now, zone) else "Expired",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        entry.distanceMiles?.let { Text(text = "${DistanceFormatter.format(it)} away", style = MaterialTheme.typography.bodySmall) }
                    }
                    is SavedEntry.BusinessEntry -> {
                        Text(text = entry.business.name, style = MaterialTheme.typography.titleSmall)
                        Text(text = entry.business.category, style = MaterialTheme.typography.bodySmall)
                        entry.distanceMiles?.let { Text(text = "${DistanceFormatter.format(it)} away", style = MaterialTheme.typography.bodySmall) }
                    }
                    is SavedEntry.Unavailable -> {
                        Text(text = "This item is no longer available", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            IconButton(onClick = onUnsave, enabled = !isUnsavePending) {
                Icon(imageVector = LocalBuzzIcons.Saved, contentDescription = "Remove from saved")
            }
        }
    }
}

private fun zoneOrDefault(timezone: String?): ZoneId = timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
