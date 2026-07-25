package com.localbuzz.app.feature.trips.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.model.TripStatus
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun EditTripRoute(
    onNavigateBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: EditTripViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.didSave) { if (uiState.didSave) onSaved() }
    LaunchedEffect(uiState.didDelete) { if (uiState.didDelete) onDeleted() }
    EditTripScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTripScreen(
    uiState: EditTripUiState,
    onAction: (EditTripUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Edit trip", onNavigateBack = onNavigateBack) }) { padding ->
        if (uiState.isLoading) {
            LoadingScreen(modifier = Modifier.padding(padding), message = "Loading…")
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            LocalBuzzTextField(
                value = uiState.name,
                onValueChange = { onAction(EditTripUiAction.NameChanged(it)) },
                label = "Trip name",
                errorText = uiState.fieldErrors["name"],
            )
            Column {
                Text(text = "Start date", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { showStartPicker = true }) { Text(uiState.startDate?.toString() ?: "Choose a date") }
            }
            Column {
                Text(text = "End date", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { showEndPicker = true }) { Text(uiState.endDate?.toString() ?: "Choose a date") }
                uiState.fieldErrors["endDate"]?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            Column {
                Text(text = "Interests", style = MaterialTheme.typography.titleSmall)
                FilterChipRow(
                    options = InterestCategory.entries.map { FilterChipOption(it.id, it.displayName) },
                    selectedIds = uiState.interests,
                    onToggle = { onAction(EditTripUiAction.InterestToggled(it.id)) },
                )
            }
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "Archive this trip", style = MaterialTheme.typography.titleSmall)
                Switch(checked = uiState.status == TripStatus.ARCHIVED, onCheckedChange = { onAction(EditTripUiAction.ArchiveToggled) })
            }
            if (uiState.saveError != null) {
                Text(uiState.saveError, color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(text = "Save changes", onClick = { onAction(EditTripUiAction.Save) }, isLoading = uiState.isSaving)
            TextButton(onClick = { onAction(EditTripUiAction.RequestDelete) }) {
                Text("Delete trip", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = uiState.startDate?.let { it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() })
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onAction(EditTripUiAction.StartDateChanged(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }
                    showStartPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    if (showEndPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = uiState.endDate?.let { it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() })
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onAction(EditTripUiAction.EndDateChanged(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }
                    showEndPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (uiState.pendingDelete) {
        ConfirmationDialog(
            title = "Delete this trip?",
            text = "This permanently deletes the trip and its entire itinerary. This can't be undone.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onAction(EditTripUiAction.ConfirmDelete) },
            onDismiss = { onAction(EditTripUiAction.DismissDelete) },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EditTripScreenPreview() {
    LocalBuzzTheme {
        EditTripScreen(uiState = EditTripUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
