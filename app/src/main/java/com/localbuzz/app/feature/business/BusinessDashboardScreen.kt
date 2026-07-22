package com.localbuzz.app.feature.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/** Placeholder dashboard: profile-completeness card, Draft/Published/
 * Expired tabs, and quick actions all arrive with real business data in the
 * business management phase (APP_SPEC.md §4.5). */
@Composable
fun BusinessDashboardScreen(
    businessId: String,
    onNavigateBack: () -> Unit,
    onCreateEvent: () -> Unit,
    onCreateSpecial: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Business dashboard", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            Text(
                text = "Business ID: $businessId",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Profile completeness, verification status, and Draft/Published/Expired " +
                    "content tabs arrive in the business management phase.",
                style = MaterialTheme.typography.bodyMedium,
            )
            PrimaryButton(text = "Create event", onClick = onCreateEvent, fullWidth = false)
            SecondaryButton(text = "Create special", onClick = onCreateSpecial, fullWidth = false)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BusinessDashboardScreenPreview() {
    LocalBuzzTheme {
        BusinessDashboardScreen(
            businessId = "preview-business",
            onNavigateBack = {},
            onCreateEvent = {},
            onCreateSpecial = {},
        )
    }
}
