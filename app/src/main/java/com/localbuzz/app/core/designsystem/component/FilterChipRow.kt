package com.localbuzz.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

data class FilterChipOption(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
)

/** Horizontally scrolling row of filter chips (category chips on Home,
 * quick filters on Explore). */
@Composable
fun FilterChipRow(
    options: List<FilterChipOption>,
    selectedIds: Set<String>,
    onToggle: (FilterChipOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        contentPadding = PaddingValues(horizontal = LocalBuzzDimens.space16),
    ) {
        items(items = options, key = { it.id }) { option ->
            val selected = selectedIds.contains(option.id)
            FilterChip(
                selected = selected,
                onClick = { onToggle(option) },
                enabled = option.enabled,
                label = { Text(option.label) },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FilterChipRowPreview() {
    LocalBuzzTheme {
        FilterChipRow(
            options = listOf(
                FilterChipOption("food", "Food & Drink"),
                FilterChipOption("music", "Live Music"),
                FilterChipOption("nightlife", "Nightlife", enabled = false),
            ),
            selectedIds = setOf("music"),
            onToggle = {},
        )
    }
}
