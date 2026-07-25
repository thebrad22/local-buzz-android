package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Diversity3
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.localbuzz.app.domain.model.InterestCategory

private fun InterestCategory.icon(): ImageVector = when (this) {
    InterestCategory.FOOD_AND_DRINK -> Icons.Filled.Restaurant
    InterestCategory.LIVE_MUSIC -> Icons.Filled.MusicNote
    InterestCategory.NIGHTLIFE -> Icons.Filled.Nightlife
    InterestCategory.SPORTS -> Icons.Filled.SportsBasketball
    InterestCategory.FAMILY -> Icons.Filled.FamilyRestroom
    InterestCategory.OUTDOORS -> Icons.AutoMirrored.Filled.DirectionsWalk
    InterestCategory.ARTS_CULTURE -> Icons.Filled.Palette
    InterestCategory.SHOPPING -> Icons.Filled.Storefront
    InterestCategory.COMMUNITY -> Icons.Filled.Diversity3
    InterestCategory.FESTIVALS -> Icons.Filled.Celebration
    InterestCategory.WELLNESS -> Icons.Filled.SelfImprovement
    InterestCategory.TRAVEL -> Icons.Filled.FlightTakeoff
}

@Composable
fun InterestsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.INTERESTS,
        title = "What are you into?",
        subtitle = "Pick a few to personalize Home. Skip if you'd rather see everything.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Column {
            Row {
                TextButton(onClick = { onAction(OnboardingUiAction.SelectAllInterests) }) { Text("Select all") }
                TextButton(onClick = { onAction(OnboardingUiAction.ClearInterests) }) { Text("Clear") }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = InterestCategory.entries, key = { it.id }) { category ->
                    val isSelected = uiState.selectedInterestIds.contains(category.id)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onAction(OnboardingUiAction.InterestToggled(category.id)) },
                        label = { Text(category.displayName) },
                        leadingIcon = { Icon(imageVector = category.icon(), contentDescription = null) },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
        }
    }
}
