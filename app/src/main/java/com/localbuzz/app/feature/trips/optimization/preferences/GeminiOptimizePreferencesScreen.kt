package com.localbuzz.app.feature.trips.optimization.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.usecase.trips.optimization.BudgetSensitivity
import com.localbuzz.app.domain.usecase.trips.optimization.DayEdgePreference
import com.localbuzz.app.domain.usecase.trips.optimization.MealSpacingPreference
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences
import com.localbuzz.app.feature.trips.optimization.GeminiOptimizeProposalRoute

@Composable
fun GeminiOptimizePreferencesScreenRoute(
    onNavigateBack: () -> Unit,
    onGenerate: (GeminiOptimizeProposalRoute) -> Unit,
    onUseBasicOptimization: (String) -> Unit,
    viewModel: GeminiOptimizePreferencesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GeminiOptimizePreferencesScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onGenerate = { onGenerate(viewModel.buildProposalRoute()) },
        onUseBasicOptimization = { onUseBasicOptimization(uiState.tripId) },
    )
}

@Composable
private fun GeminiOptimizePreferencesScreen(
    uiState: GeminiOptimizePreferencesUiState,
    onAction: (GeminiOptimizePreferencesUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onGenerate: () -> Unit,
    onUseBasicOptimization: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = stringResource(R.string.gemini_optimize_preferences_title), onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(
                message = stringResource(R.string.gemini_optimize_proposal_error_title),
                onRetry = { onAction(GeminiOptimizePreferencesUiAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = LocalBuzzDimens.space24),
            ) {
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_pace)) {
                    FilterChipRow(
                        options = TripPace.entries.filter { it != TripPace.UNKNOWN }.map { FilterChipOption(it.value, it.value.replaceFirstChar { c -> c.uppercase() }) },
                        selectedIds = setOf(uiState.preferences.pace.value),
                        onToggle = { option -> onAction(GeminiOptimizePreferencesUiAction.SetPace(TripPace.fromValue(option.id))) },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_transport_mode)) {
                    FilterChipRow(
                        options = TransportMode.entries.filter { it != TransportMode.UNKNOWN }.map { FilterChipOption(it.value, it.value.replaceFirstChar { c -> c.uppercase() }) },
                        selectedIds = setOf(uiState.preferences.transportMode.value),
                        onToggle = { option -> onAction(GeminiOptimizePreferencesUiAction.SetTransportMode(TransportMode.fromValue(option.id))) },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_max_activities)) {
                    MaxActivitiesStepper(
                        value = uiState.preferences.maximumActivitiesPerDay,
                        onChange = { onAction(GeminiOptimizePreferencesUiAction.SetMaxActivitiesPerDay(it)) },
                    )
                }
                SwitchRow(
                    label = stringResource(R.string.gemini_optimize_preferences_minimize_travel),
                    checked = uiState.preferences.minimizeTravel,
                    onCheckedChange = { onAction(GeminiOptimizePreferencesUiAction.SetMinimizeTravel(it)) },
                )
                Text(
                    text = stringResource(R.string.gemini_optimize_preferences_preserve_fixed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                )
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_interests)) {
                    FilterChipRow(
                        options = InterestCategory.entries.map { FilterChipOption(it.id, it.displayName) },
                        selectedIds = uiState.preferences.prioritizeInterests.toSet(),
                        onToggle = { option -> onAction(GeminiOptimizePreferencesUiAction.ToggleInterest(option.id)) },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_budget)) {
                    FilterChipRow(
                        options = listOf(
                            FilterChipOption(BudgetSensitivity.NOT_SENSITIVE.value, stringResource(R.string.gemini_optimize_budget_not_sensitive)),
                            FilterChipOption(BudgetSensitivity.BUDGET_CONSCIOUS.value, stringResource(R.string.gemini_optimize_budget_conscious)),
                            FilterChipOption(BudgetSensitivity.SPLURGE_OK.value, stringResource(R.string.gemini_optimize_budget_splurge)),
                        ),
                        selectedIds = setOfNotNull(uiState.preferences.budgetSensitivity?.value),
                        onToggle = { option ->
                            val newValue = BudgetSensitivity.entries.firstOrNull { it.value == option.id }
                            val toggledOff = uiState.preferences.budgetSensitivity == newValue
                            onAction(GeminiOptimizePreferencesUiAction.SetBudgetSensitivity(if (toggledOff) null else newValue))
                        },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_start_day)) {
                    DayEdgeChipRow(
                        selected = uiState.preferences.startDayPreference,
                        onSelect = { onAction(GeminiOptimizePreferencesUiAction.SetStartDayPreference(it)) },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_end_day)) {
                    DayEdgeChipRow(
                        selected = uiState.preferences.endDayPreference,
                        onSelect = { onAction(GeminiOptimizePreferencesUiAction.SetEndDayPreference(it)) },
                    )
                }
                PreferencesSection(title = stringResource(R.string.gemini_optimize_preferences_meal_spacing)) {
                    FilterChipRow(
                        options = listOf(
                            FilterChipOption(MealSpacingPreference.FREQUENT_BREAKS.value, stringResource(R.string.gemini_optimize_meal_spacing_frequent)),
                            FilterChipOption(MealSpacingPreference.STANDARD.value, stringResource(R.string.gemini_optimize_meal_spacing_standard)),
                            FilterChipOption(MealSpacingPreference.MINIMAL_BREAKS.value, stringResource(R.string.gemini_optimize_meal_spacing_minimal)),
                        ),
                        selectedIds = setOf(uiState.preferences.mealSpacingPreference.value),
                        onToggle = { option -> onAction(GeminiOptimizePreferencesUiAction.SetMealSpacingPreference(MealSpacingPreference.fromValue(option.id))) },
                    )
                }
                OutlinedTextField(
                    value = uiState.preferences.additionalSafeConstraints.orEmpty(),
                    onValueChange = { onAction(GeminiOptimizePreferencesUiAction.SetAdditionalConstraints(it)) },
                    label = { Text(stringResource(R.string.gemini_optimize_preferences_notes_label)) },
                    supportingText = {
                        Text("${uiState.preferences.additionalSafeConstraints.orEmpty().length}/${TripOptimizationPreferences.MAX_ADDITIONAL_CONSTRAINTS_LENGTH}")
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    PrimaryButton(text = stringResource(R.string.gemini_optimize_preferences_generate), onClick = onGenerate)
                    SecondaryButton(text = stringResource(R.string.gemini_optimize_preferences_use_basic), onClick = onUseBasicOptimization)
                }
            }
        }
    }
}

@Composable
private fun PreferencesSection(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(vertical = LocalBuzzDimens.space8)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
        )
        content()
    }
}

@Composable
private fun DayEdgeChipRow(selected: DayEdgePreference, onSelect: (DayEdgePreference) -> Unit) {
    FilterChipRow(
        options = listOf(
            FilterChipOption(DayEdgePreference.EARLY_START.value, stringResource(R.string.gemini_optimize_day_edge_early_start)),
            FilterChipOption(DayEdgePreference.STANDARD.value, stringResource(R.string.gemini_optimize_day_edge_standard)),
            FilterChipOption(DayEdgePreference.LATE_START.value, stringResource(R.string.gemini_optimize_day_edge_late_start)),
        ),
        selectedIds = setOf(selected.value),
        onToggle = { option -> onSelect(DayEdgePreference.fromValue(option.id)) },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MaxActivitiesStepper(value: Int?, onChange: (Int?) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryButton(
                text = "−",
                fullWidth = false,
                onClick = {
                    val next = (value ?: (TripOptimizationPreferences.MAX_ACTIVITIES_PER_DAY + 1)) - 1
                    onChange(next.takeIf { it >= TripOptimizationPreferences.MIN_ACTIVITIES_PER_DAY })
                },
            )
            Text(
                text = value?.toString() ?: stringResource(R.string.gemini_optimize_preferences_max_activities_none),
                style = MaterialTheme.typography.bodyLarge,
            )
            SecondaryButton(
                text = "+",
                fullWidth = false,
                onClick = {
                    val next = (value ?: (TripOptimizationPreferences.MIN_ACTIVITIES_PER_DAY - 1)) + 1
                    onChange(next.coerceAtMost(TripOptimizationPreferences.MAX_ACTIVITIES_PER_DAY))
                },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiOptimizePreferencesScreenPreview() {
    LocalBuzzTheme {
        GeminiOptimizePreferencesScreen(
            uiState = GeminiOptimizePreferencesUiState(tripId = "trip-1", isLoading = false),
            onAction = {},
            onNavigateBack = {},
            onGenerate = {},
            onUseBasicOptimization = {},
        )
    }
}
