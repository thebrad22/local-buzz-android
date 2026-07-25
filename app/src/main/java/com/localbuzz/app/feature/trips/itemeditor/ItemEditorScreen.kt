package com.localbuzz.app.feature.trips.itemeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.TripItemType
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun ItemEditorRoute(
    onNavigateBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: ItemEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.didSave) { if (uiState.didSave) onSaved() }
    LaunchedEffect(uiState.didDelete) { if (uiState.didDelete) onDeleted() }
    ItemEditorScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemEditorScreen(
    uiState: ItemEditorUiState,
    onAction: (ItemEditorUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(topBar = { LocalBuzzTopBar(title = if (uiState.isEditMode) "Edit item" else "Add item", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading…")
            uiState.loadError -> ErrorState(message = "We couldn't load this item.", onRetry = onNavigateBack, modifier = Modifier.padding(padding))
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(LocalBuzzDimens.space16)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
            ) {
                if (!uiState.isEditMode) {
                    Column {
                        Text(text = "Type", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                            EDITABLE_ITEM_TYPES.forEach { type ->
                                FilterChip(
                                    selected = uiState.itemType == type,
                                    onClick = { onAction(ItemEditorUiAction.TypeChanged(type)) },
                                    label = { Text(type.value.replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                    }
                } else if (uiState.isFactLocked) {
                    Text(
                        text = "This item comes from a LocalBuzz event — only its schedule, fixed status, and notes can be edited here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LocalBuzzTextField(
                    value = uiState.title,
                    onValueChange = { onAction(ItemEditorUiAction.TitleChanged(it)) },
                    label = "Title",
                    errorText = uiState.fieldErrors["title"],
                    enabled = !uiState.isFactLocked,
                )

                Column {
                    Text(text = "Date", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDatePicker = true }) { Text(uiState.date?.toString() ?: "Choose a date") }
                        if (uiState.date != null) {
                            TextButton(onClick = { onAction(ItemEditorUiAction.DateCleared) }) { Text("Clear") }
                        }
                    }
                    uiState.fieldErrors["date"]?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                    LocalBuzzTextField(
                        value = uiState.startTime.orEmpty(),
                        onValueChange = { onAction(ItemEditorUiAction.StartTimeChanged(it)) },
                        label = "Start time",
                        placeholder = "HH:mm",
                        errorText = uiState.fieldErrors["startTime"],
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                    LocalBuzzTextField(
                        value = uiState.endTime.orEmpty(),
                        onValueChange = { onAction(ItemEditorUiAction.EndTimeChanged(it)) },
                        label = "End time",
                        placeholder = "HH:mm",
                        errorText = uiState.fieldErrors["endTime"],
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }

                LocalBuzzTextField(
                    value = uiState.venueName, onValueChange = { onAction(ItemEditorUiAction.VenueChanged(it)) },
                    label = "Venue", enabled = !uiState.isFactLocked,
                )
                LocalBuzzTextField(
                    value = uiState.addressLine1, onValueChange = { onAction(ItemEditorUiAction.AddressLine1Changed(it)) },
                    label = "Address", enabled = !uiState.isFactLocked,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                    LocalBuzzTextField(
                        value = uiState.city, onValueChange = { onAction(ItemEditorUiAction.CityChanged(it)) },
                        label = "City", enabled = !uiState.isFactLocked, modifier = Modifier.weight(1f),
                    )
                    LocalBuzzTextField(
                        value = uiState.state, onValueChange = { onAction(ItemEditorUiAction.StateChanged(it)) },
                        label = "State", enabled = !uiState.isFactLocked, modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                    LocalBuzzTextField(
                        value = uiState.latitude, onValueChange = { onAction(ItemEditorUiAction.LatitudeChanged(it)) },
                        label = "Latitude (optional)", keyboardType = KeyboardType.Number, enabled = !uiState.isFactLocked,
                        errorText = uiState.fieldErrors["coordinates"], modifier = Modifier.weight(1f),
                    )
                    LocalBuzzTextField(
                        value = uiState.longitude, onValueChange = { onAction(ItemEditorUiAction.LongitudeChanged(it)) },
                        label = "Longitude (optional)", keyboardType = KeyboardType.Number, enabled = !uiState.isFactLocked,
                        modifier = Modifier.weight(1f),
                    )
                }
                LocalBuzzTextField(
                    value = uiState.costLabel, onValueChange = { onAction(ItemEditorUiAction.CostLabelChanged(it)) },
                    label = "Cost (optional)", enabled = !uiState.isFactLocked,
                )
                LocalBuzzTextField(
                    value = uiState.notes, onValueChange = { onAction(ItemEditorUiAction.NotesChanged(it)) },
                    label = "Notes", singleLine = false, errorText = uiState.fieldErrors["notes"],
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(text = "Fixed", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Fixed items never move during Basic Optimization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = uiState.isFixed, onCheckedChange = { onAction(ItemEditorUiAction.IsFixedChanged(it)) })
                }

                if (uiState.saveError != null) {
                    Text(uiState.saveError, color = MaterialTheme.colorScheme.error)
                }
                PrimaryButton(text = "Save", onClick = { onAction(ItemEditorUiAction.Save) }, isLoading = uiState.isSaving)
                if (uiState.isEditMode) {
                    TextButton(onClick = { onAction(ItemEditorUiAction.RequestDelete) }) {
                        Text("Remove from trip", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = uiState.date?.let { it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() })
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onAction(ItemEditorUiAction.DateChanged(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())) }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (uiState.pendingDelete) {
        ConfirmationDialog(
            title = "Remove this item?",
            text = "This removes it from your itinerary.",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = { onAction(ItemEditorUiAction.ConfirmDelete) },
            onDismiss = { onAction(ItemEditorUiAction.DismissDelete) },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ItemEditorScreenPreview() {
    LocalBuzzTheme {
        ItemEditorScreen(uiState = ItemEditorUiState(isLoading = false, itemType = TripItemType.CUSTOM), onAction = {}, onNavigateBack = {})
    }
}
