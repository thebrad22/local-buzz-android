package com.localbuzz.app.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.usecase.explore.ExploreDateFilter
import com.localbuzz.app.domain.usecase.explore.ExploreFilters
import com.localbuzz.app.domain.usecase.explore.ExplorePriceFilter
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import java.time.LocalDate

@Composable
fun ExploreFiltersRoute(
    onNavigateBack: () -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreFiltersScreen(
        appliedFilters = uiState.filters,
        onApply = { viewModel.onAction(ExploreUiAction.FiltersApplied(it)) },
        onNavigateBack = onNavigateBack,
    )
}

@Composable
private fun ExploreFiltersScreen(
    appliedFilters: ExploreFilters,
    onApply: (ExploreFilters) -> Unit,
    onNavigateBack: () -> Unit,
) {
    var draft by remember(appliedFilters) { mutableStateOf(appliedFilters) }
    var customStartText by remember { mutableStateOf((draft.dateFilter as? ExploreDateFilter.CustomRange)?.startDate?.toString() ?: "") }
    var customEndText by remember { mutableStateOf((draft.dateFilter as? ExploreDateFilter.CustomRange)?.endDate?.toString() ?: "") }
    var customRadiusText by remember { mutableStateOf(draft.radiusMiles.toString()) }
    var customMinPriceText by remember { mutableStateOf((draft.priceFilter as? ExplorePriceFilter.CustomRange)?.minPrice?.toString() ?: "") }
    var customMaxPriceText by remember { mutableStateOf((draft.priceFilter as? ExplorePriceFilter.CustomRange)?.maxPrice?.toString() ?: "") }

    val validationError = validate(draft, customStartText, customEndText, customMinPriceText, customMaxPriceText)

    Scaffold(
        topBar = { LocalBuzzTopBar(title = stringResource(R.string.explore_filters_title), onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space20),
        ) {
            FilterSection(title = stringResource(R.string.explore_filters_show_me)) {
                FilterChipRow(
                    options = ExploreResultType.entries.map { FilterChipOption(id = it.name, label = it.label) },
                    selectedIds = draft.resultTypes.map { it.name }.toSet(),
                    onToggle = { option ->
                        val type = ExploreResultType.entries.first { it.name == option.id }
                        val updated = if (type in draft.resultTypes) draft.resultTypes - type else draft.resultTypes + type
                        if (updated.isNotEmpty()) draft = draft.copy(resultTypes = updated)
                    },
                )
            }

            FilterSection(title = stringResource(R.string.explore_filters_date)) {
                DateFilterOptions(
                    selected = draft.dateFilter,
                    onSelect = { draft = draft.copy(dateFilter = it) },
                    customStartText = customStartText,
                    onCustomStartChanged = { customStartText = it },
                    customEndText = customEndText,
                    onCustomEndChanged = { customEndText = it },
                )
            }

            FilterSection(title = stringResource(R.string.explore_filters_distance)) {
                DistanceFilterOptions(
                    radiusMiles = draft.radiusMiles,
                    customText = customRadiusText,
                    onPresetSelected = { draft = draft.copy(radiusMiles = it) },
                    onCustomChanged = { text ->
                        customRadiusText = text
                        text.toIntOrNull()?.let { draft = draft.copy(radiusMiles = it.coerceIn(ExploreFilters.MIN_RADIUS_MILES, ExploreFilters.MAX_RADIUS_MILES)) }
                    },
                )
            }

            if (draft.pricingApplies) {
                FilterSection(title = stringResource(R.string.explore_filters_price)) {
                    PriceFilterOptions(
                        selected = draft.priceFilter,
                        onSelect = { draft = draft.copy(priceFilter = it) },
                        minText = customMinPriceText,
                        onMinChanged = { customMinPriceText = it },
                        maxText = customMaxPriceText,
                        onMaxChanged = { customMaxPriceText = it },
                    )
                }
            }

            FilterSection(title = stringResource(R.string.explore_filters_more)) {
                if (draft.eventsIncluded) {
                    SwitchRow(
                        label = stringResource(R.string.explore_filters_family_friendly),
                        checked = draft.familyFriendlyOnly,
                        onCheckedChange = { draft = draft.copy(familyFriendlyOnly = it) },
                    )
                }
                if (draft.eventsIncluded || draft.businessesIncluded) {
                    SwitchRow(
                        label = stringResource(R.string.explore_filters_verified_only),
                        checked = draft.verifiedOnly,
                        onCheckedChange = { draft = draft.copy(verifiedOnly = it) },
                    )
                }
                if (draft.eventsIncluded) {
                    SwitchRow(
                        label = stringResource(R.string.explore_filters_include_source_backed),
                        checked = draft.includeSourceBacked,
                        onCheckedChange = { draft = draft.copy(includeSourceBacked = it) },
                    )
                }
                if (draft.businessesIncluded) {
                    SwitchRow(
                        label = stringResource(R.string.explore_filters_open_now),
                        checked = draft.openNowOnly,
                        onCheckedChange = { draft = draft.copy(openNowOnly = it) },
                    )
                }
            }

            if (validationError != null) {
                Text(text = validationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12)) {
                SecondaryButton(
                    text = stringResource(R.string.explore_filters_clear_all),
                    onClick = {
                        draft = ExploreFilters()
                        customStartText = ""
                        customEndText = ""
                        customRadiusText = ExploreFilters.DEFAULT_RADIUS_MILES.toString()
                        customMinPriceText = ""
                        customMaxPriceText = ""
                    },
                    modifier = Modifier.weight(1f),
                    fullWidth = false,
                )
                PrimaryButton(
                    text = stringResource(R.string.explore_filters_apply),
                    onClick = {
                        val resolved = resolveCustomValues(draft, customStartText, customEndText, customMinPriceText, customMaxPriceText)
                        onApply(resolved)
                        onNavigateBack()
                    },
                    enabled = validationError == null,
                    modifier = Modifier.weight(1f),
                    fullWidth = false,
                )
            }
        }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        content()
        HorizontalDivider()
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DateFilterOptions(
    selected: ExploreDateFilter,
    onSelect: (ExploreDateFilter) -> Unit,
    customStartText: String,
    onCustomStartChanged: (String) -> Unit,
    customEndText: String,
    onCustomEndChanged: (String) -> Unit,
) {
    Column {
        DateOptionRow(stringResource(R.string.explore_filters_date_any), selected is ExploreDateFilter.Any) { onSelect(ExploreDateFilter.Any) }
        DateOptionRow(stringResource(R.string.explore_filters_date_today), selected is ExploreDateFilter.Today) { onSelect(ExploreDateFilter.Today) }
        DateOptionRow(stringResource(R.string.explore_filters_date_tomorrow), selected is ExploreDateFilter.Tomorrow) { onSelect(ExploreDateFilter.Tomorrow) }
        DateOptionRow(stringResource(R.string.explore_filters_date_weekend), selected is ExploreDateFilter.Weekend) { onSelect(ExploreDateFilter.Weekend) }
        DateOptionRow(stringResource(R.string.explore_filters_date_custom), selected is ExploreDateFilter.CustomRange) {
            val today = LocalDate.now()
            onSelect(ExploreDateFilter.CustomRange(today, today.plusDays(7)))
        }
        if (selected is ExploreDateFilter.CustomRange) {
            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                LocalBuzzTextField(
                    value = customStartText,
                    onValueChange = onCustomStartChanged,
                    label = "Start (yyyy-mm-dd)",
                    modifier = Modifier.weight(1f),
                )
                LocalBuzzTextField(
                    value = customEndText,
                    onValueChange = onCustomEndChanged,
                    label = "End (yyyy-mm-dd)",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DateOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DistanceFilterOptions(radiusMiles: Int, customText: String, onPresetSelected: (Int) -> Unit, onCustomChanged: (String) -> Unit) {
    val isPreset = radiusMiles in ExploreFilters.PRESET_RADII_MILES
    Column {
        FilterChipRow(
            options = ExploreFilters.PRESET_RADII_MILES.map { FilterChipOption(id = it.toString(), label = "$it miles") },
            selectedIds = if (isPreset) setOf(radiusMiles.toString()) else emptySet(),
            onToggle = { option -> onPresetSelected(option.id.toInt()) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = !isPreset, onClick = { onCustomChanged(radiusMiles.toString()) })
            Text(text = stringResource(R.string.explore_filters_distance_custom), style = MaterialTheme.typography.bodyLarge)
        }
        if (!isPreset) {
            LocalBuzzTextField(
                value = customText,
                onValueChange = onCustomChanged,
                label = "Radius (miles)",
                keyboardType = KeyboardType.Number,
            )
        }
    }
}

@Composable
private fun PriceFilterOptions(
    selected: ExplorePriceFilter,
    onSelect: (ExplorePriceFilter) -> Unit,
    minText: String,
    onMinChanged: (String) -> Unit,
    maxText: String,
    onMaxChanged: (String) -> Unit,
) {
    Column {
        DateOptionRow(stringResource(R.string.explore_filters_price_any), selected is ExplorePriceFilter.Any) { onSelect(ExplorePriceFilter.Any) }
        DateOptionRow(stringResource(R.string.explore_filters_price_free), selected is ExplorePriceFilter.Free) { onSelect(ExplorePriceFilter.Free) }
        DateOptionRow(stringResource(R.string.explore_filters_price_under_25), selected is ExplorePriceFilter.Under25) { onSelect(ExplorePriceFilter.Under25) }
        DateOptionRow(stringResource(R.string.explore_filters_price_under_50), selected is ExplorePriceFilter.Under50) { onSelect(ExplorePriceFilter.Under50) }
        DateOptionRow(stringResource(R.string.explore_filters_price_custom), selected is ExplorePriceFilter.CustomRange) { onSelect(ExplorePriceFilter.CustomRange(null, null)) }
        if (selected is ExplorePriceFilter.CustomRange) {
            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                LocalBuzzTextField(
                    value = minText,
                    onValueChange = onMinChanged,
                    label = "Min \$",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                LocalBuzzTextField(
                    value = maxText,
                    onValueChange = onMaxChanged,
                    label = "Max \$",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun validate(
    draft: ExploreFilters,
    customStartText: String,
    customEndText: String,
    customMinPriceText: String,
    customMaxPriceText: String,
): String? {
    if (draft.dateFilter is ExploreDateFilter.CustomRange) {
        val start = customStartText.toLocalDateOrNull()
        val end = customEndText.toLocalDateOrNull()
        if (start == null || end == null) return "Enter valid start and end dates (yyyy-mm-dd)."
        if (end.isBefore(start)) return "End date must be on or after the start date."
    }
    if (draft.priceFilter is ExplorePriceFilter.CustomRange) {
        val min = customMinPriceText.isValidOptionalDouble()
        val max = customMaxPriceText.isValidOptionalDouble()
        if (min == false || max == false) return "Enter a valid price."
        val minValue = customMinPriceText.toDoubleOrNull()
        val maxValue = customMaxPriceText.toDoubleOrNull()
        if (minValue != null && minValue < 0) return "Minimum price can't be negative."
        if (minValue != null && maxValue != null && maxValue < minValue) return "Maximum price must be at least the minimum."
    }
    return null
}

private fun resolveCustomValues(
    draft: ExploreFilters,
    customStartText: String,
    customEndText: String,
    customMinPriceText: String,
    customMaxPriceText: String,
): ExploreFilters {
    var resolved = draft
    if (draft.dateFilter is ExploreDateFilter.CustomRange) {
        val start = customStartText.toLocalDateOrNull()
        val end = customEndText.toLocalDateOrNull()
        if (start != null && end != null) resolved = resolved.copy(dateFilter = ExploreDateFilter.CustomRange(start, end))
    }
    if (draft.priceFilter is ExplorePriceFilter.CustomRange) {
        resolved = resolved.copy(
            priceFilter = ExplorePriceFilter.CustomRange(customMinPriceText.toDoubleOrNull(), customMaxPriceText.toDoubleOrNull()),
        )
    }
    return resolved
}

private fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(trim()) }.getOrNull()

/** `null` means blank (a valid "no bound"); `false` means non-blank but
 * unparsable (a real validation error); `true` means it parses fine. */
private fun String.isValidOptionalDouble(): Boolean? {
    if (trim().isEmpty()) return null
    return toDoubleOrNull() != null
}

@Preview
@Composable
private fun ExploreFiltersScreenPreview() {
    LocalBuzzTheme {
        ExploreFiltersScreen(appliedFilters = ExploreFilters(), onApply = {}, onNavigateBack = {})
    }
}
