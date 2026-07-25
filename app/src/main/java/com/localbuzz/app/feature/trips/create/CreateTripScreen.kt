package com.localbuzz.app.feature.trips.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun CreateTripRoute(
    onNavigateBack: () -> Unit,
    onTripCreated: (String) -> Unit,
    viewModel: CreateTripViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.createdTripId) {
        uiState.createdTripId?.let(onTripCreated)
    }
    CreateTripScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateTripScreen(
    uiState: CreateTripUiState,
    onAction: (CreateTripUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val onBack = { if (uiState.canGoBack) onAction(CreateTripUiAction.PreviousStep) else onNavigateBack() }
    val onContinue = { if (uiState.step == CreateTripStep.REVIEW) onAction(CreateTripUiAction.Submit) else onAction(CreateTripUiAction.NextStep) }

    when (uiState.step) {
        CreateTripStep.BASICS -> TripStepScaffold(
            step = uiState.step, title = "Where are you headed?", subtitle = "Give your trip a name and destination.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { BasicsStep(uiState, onAction) }

        CreateTripStep.DATES -> TripStepScaffold(
            step = uiState.step, title = "When's your trip?", subtitle = "Choose your start and end dates.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { DatesStep(uiState, onAction) }

        CreateTripStep.INTERESTS -> TripStepScaffold(
            step = uiState.step, title = "What are you interested in?", subtitle = "Optional — helps us suggest events later.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { InterestsStep(uiState, onAction) }

        CreateTripStep.BUDGET -> TripStepScaffold(
            step = uiState.step, title = "Who's traveling, and your budget?", subtitle = "Optional — helps tailor recommendations.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { BudgetStep(uiState, onAction) }

        CreateTripStep.PACE -> TripStepScaffold(
            step = uiState.step, title = "What pace works for you?", subtitle = "You can change this any time.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { PaceStep(uiState, onAction) }

        CreateTripStep.TRANSPORT -> TripStepScaffold(
            step = uiState.step, title = "How will you get around?", subtitle = "Used for Basic Optimization and distance estimates.",
            onBack = onBack, onContinue = onContinue, continueEnabled = true,
        ) { TransportStep(uiState, onAction) }

        CreateTripStep.REVIEW -> TripStepScaffold(
            step = uiState.step, title = "Review your trip", subtitle = "Looks good? Create it to start planning.",
            onBack = onBack, onContinue = onContinue, continueEnabled = !uiState.isSubmitting,
            continueLabel = "Create trip", isContinueLoading = uiState.isSubmitting,
        ) { ReviewStep(uiState, onAction) }
    }
}

@Composable
private fun BasicsStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16)) {
        LocalBuzzTextField(
            value = uiState.name,
            onValueChange = { onAction(CreateTripUiAction.NameChanged(it)) },
            label = "Trip name",
            placeholder = "Weekend in Denver",
            errorText = uiState.fieldErrors["name"],
        )
        LocalBuzzTextField(
            value = uiState.destinationQuery,
            onValueChange = { onAction(CreateTripUiAction.DestinationQueryChanged(it)) },
            label = "Destination",
            placeholder = "City, state, or country",
            errorText = uiState.fieldErrors["destination"],
            trailingIcon = com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons.Distance,
            onTrailingIconClick = { onAction(CreateTripUiAction.SearchDestination) },
        )
        if (uiState.isSearchingDestination) {
            Text("Searching…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (uiState.destinationResults.isNotEmpty()) {
            LazyColumn {
                items(uiState.destinationResults) { result ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = LocalBuzzDimens.space4),
                        onClick = { onAction(CreateTripUiAction.DestinationSelected(result)) },
                    ) {
                        Text(text = result.label, modifier = Modifier.padding(LocalBuzzDimens.space12))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16)) {
        Column {
            Text(text = "Start date", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { showStartPicker = true }) {
                Text(uiState.startDate?.toString() ?: "Choose a date")
            }
        }
        Column {
            Text(text = "End date", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { showEndPicker = true }) {
                Text(uiState.endDate?.toString() ?: "Choose a date")
            }
        }
        uiState.fieldErrors["endDate"]?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        uiState.fieldErrors["startDate"]?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = uiState.startDate?.toEpochMillis())
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onAction(CreateTripUiAction.StartDateChanged(it.toLocalDate())) }
                    showStartPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    if (showEndPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = uiState.endDate?.toEpochMillis())
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onAction(CreateTripUiAction.EndDateChanged(it.toLocalDate())) }
                    showEndPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

private fun LocalDate.toEpochMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun InterestsStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    Column {
        FilterChipRow(
            options = InterestCategory.entries.map { FilterChipOption(it.id, it.displayName) },
            selectedIds = uiState.selectedInterests,
            onToggle = { onAction(CreateTripUiAction.InterestToggled(it.id)) },
            modifier = Modifier.padding(horizontal = 0.dp),
        )
        uiState.fieldErrors["interests"]?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = LocalBuzzDimens.space8))
        }
    }
}

@Composable
private fun BudgetStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space20)) {
        Column {
            Text(text = "Traveler type", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            SingleChoiceRow(TravelerType.entries, uiState.travelerType, { it.label }) { onAction(CreateTripUiAction.TravelerTypeChanged(it)) }
        }
        Column {
            Text(text = "Budget", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            SingleChoiceRow(BudgetLevel.entries, uiState.budget, { it.label }) { onAction(CreateTripUiAction.BudgetChanged(it)) }
        }
    }
}

@Composable
private fun PaceStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    val options = listOf(
        TripPace.RELAXED to "Relaxed — a few things per day",
        TripPace.BALANCED to "Balanced — a full but comfortable day",
        TripPace.PACKED to "Packed — see as much as possible",
    )
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12)) {
        options.forEach { (pace, label) ->
            Card(onClick = { onAction(CreateTripUiAction.PaceChanged(pace)) }, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
                    Text(
                        text = label,
                        fontWeight = if (uiState.pace == pace) FontWeight.Bold else FontWeight.Normal,
                        color = if (uiState.pace == pace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    val options = listOf(
        TransportMode.WALKING to "Walking",
        TransportMode.DRIVING to "Driving",
        TransportMode.TRANSIT to "Transit",
        TransportMode.MIXED to "Mixed",
    )
    SingleChoiceRow(options.map { it.first }, uiState.transportMode, { mode -> options.first { it.first == mode }.second }) {
        onAction(CreateTripUiAction.TransportModeChanged(it))
    }
}

@Composable
private fun ReviewStep(uiState: CreateTripUiState, onAction: (CreateTripUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        ReviewRow("Name", uiState.name)
        ReviewRow("Destination", uiState.selectedDestination?.label ?: uiState.destinationQuery)
        ReviewRow("Dates", "${uiState.startDate} – ${uiState.endDate}")
        ReviewRow("Interests", uiState.selectedInterests.mapNotNull { id -> InterestCategory.fromId(id)?.displayName }.joinToString().ifBlank { "None selected" })
        ReviewRow("Traveler type", uiState.travelerType?.label ?: "Not set")
        ReviewRow("Budget", uiState.budget?.label ?: "Not set")
        ReviewRow("Pace", uiState.pace.name.lowercase().replaceFirstChar { it.uppercase() })
        ReviewRow("Transportation", uiState.transportMode.name.lowercase().replaceFirstChar { it.uppercase() })
        if (uiState.submitError != null) {
            Text(uiState.submitError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = LocalBuzzDimens.space4)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun <T> SingleChoiceRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                modifier = Modifier.wrapContentWidth(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateTripScreenPreview() {
    LocalBuzzTheme {
        CreateTripScreen(uiState = CreateTripUiState(), onAction = {}, onNavigateBack = {})
    }
}
