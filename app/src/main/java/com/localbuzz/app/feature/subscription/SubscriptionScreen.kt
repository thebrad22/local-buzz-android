package com.localbuzz.app.feature.subscription

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

private val proBenefits = listOf(
    "The Buzz — post and join the conversation",
    "Ad-free experience",
    "Higher Gemini search limits",
    "Premium discovery filters",
    "Supporter badge on your profile",
)

@Composable
fun SubscriptionRoute(
    onNavigateBack: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.infoMessage) {
        uiState.infoMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(SubscriptionUiAction.InfoMessageShown)
        }
    }

    SubscriptionScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
    )
}

@Composable
private fun SubscriptionScreen(
    uiState: SubscriptionUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (SubscriptionUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "LocalBuzz Pro", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            Text(text = "Everything you need to be a local insider", style = MaterialTheme.typography.titleMedium)
            proBenefits.forEach { benefit ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = benefit,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = LocalBuzzDimens.space8),
                    )
                }
            }

            PackageCard(title = "Monthly", description = "Price shown here once RevenueCat is configured.")
            PackageCard(title = "Annual", description = "Price shown here once RevenueCat is configured.")

            PrimaryButton(
                text = "Subscribe",
                onClick = { onAction(SubscriptionUiAction.SubscribeMonthlyClicked) },
                enabled = false,
            )
            Text(
                text = "Billing setup will be added later. No purchase can be made in this build.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(
                text = "Restore purchases",
                onClick = { onAction(SubscriptionUiAction.RestorePurchasesClicked) },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16)) {
                TextButton(onClick = {}) { Text("Terms") }
                TextButton(onClick = {}) { Text("Privacy") }
            }
        }
    }
}

@Composable
private fun PackageCard(title: String, description: String) {
    Card(shape = LocalBuzzShapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SubscriptionScreenPreview() {
    LocalBuzzTheme {
        SubscriptionScreen(
            uiState = SubscriptionUiState(),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onNavigateBack = {},
        )
    }
}
