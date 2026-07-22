package com.localbuzz.app.feature.trips

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/** Placeholder entry point for the create-trip stepper (destination, dates,
 * interests, budget, pace, travel mode — APP_SPEC.md §4.4). Full stepper
 * arrives in the trip planner phase. */
@Composable
fun CreateTripScreen(
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Create trip", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Text(
            text = "The trip-creation stepper (destination, dates, interests, budget, pace, " +
                "travel mode) arrives in the trip planner phase.",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateTripScreenPreview() {
    LocalBuzzTheme {
        CreateTripScreen(onNavigateBack = {})
    }
}
