package com.localbuzz.app.feature.account.subscription

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.billing.revenuecat.RenewalState
import com.localbuzz.app.core.billing.revenuecat.SubscriptionStore
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AccountSubscriptionRoute(
    onNavigateBack: () -> Unit,
    onUpgrade: () -> Unit,
    viewModel: AccountSubscriptionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountSubscriptionScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack, onUpgrade = onUpgrade)
}

@Composable
private fun AccountSubscriptionScreen(
    uiState: AccountSubscriptionUiState,
    onAction: (AccountSubscriptionUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onUpgrade: () -> Unit,
) {
    val context = LocalContext.current
    val formatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(ZoneId.systemDefault()) }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Subscription", onNavigateBack = onNavigateBack) }) { padding ->
        if (uiState.planState == AccountPlanState.LOADING) {
            LoadingScreen(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16)) {
            Text(
                text = when (uiState.planState) {
                    AccountPlanState.PRO -> "LocalBuzz Pro"
                    AccountPlanState.BILLING_ISSUE -> "LocalBuzz Pro — billing issue"
                    AccountPlanState.EXPIRED -> "Subscription expired"
                    AccountPlanState.NOT_CONFIGURED -> "Billing not configured"
                    AccountPlanState.ERROR -> "Couldn't load subscription status"
                    else -> "Free plan"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            if (uiState.planState == AccountPlanState.BILLING_ISSUE) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(
                    text = "There's a problem with your payment method. Update it to keep Pro access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            if (uiState.productId != null) {
                InfoRow("Product", uiState.productId)
            }
            if (uiState.store != SubscriptionStore.UNKNOWN) {
                InfoRow("Purchase source", uiState.store.toDisplayLabel())
            }
            if (uiState.expiresAt != null) {
                InfoRow(
                    if (uiState.renewalState == RenewalState.WILL_RENEW) "Renews" else "Expires",
                    formatter.format(uiState.expiresAt),
                )
            }
            if (uiState.lastSyncedAt != null) {
                InfoRow("Last synced", formatter.format(uiState.lastSyncedAt) + if (uiState.isFromCache) " (cached)" else "")
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            HorizontalDivider()
            Spacer(Modifier.height(LocalBuzzDimens.space16))

            if (uiState.planState == AccountPlanState.PRO || uiState.planState == AccountPlanState.BILLING_ISSUE) {
                val manageUrl = uiState.manageSubscriptionUrl
                PrimaryButton(
                    text = "Manage subscription",
                    onClick = { manageUrl?.let { ExternalIntents.launchWebsite(context, it) } },
                    enabled = manageUrl != null,
                )
                Spacer(Modifier.height(LocalBuzzDimens.space8))
            } else {
                PrimaryButton(text = "Upgrade to Pro", onClick = onUpgrade)
                Spacer(Modifier.height(LocalBuzzDimens.space8))
            }

            SecondaryButton(
                text = if (uiState.isRestoring) "Restoring…" else "Restore / sync purchases",
                enabled = !uiState.isRestoring,
                onClick = { onAction(AccountSubscriptionUiAction.RestorePurchasesClicked) },
            )
            if (uiState.restoreMessage != null) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(text = uiState.restoreMessage, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = LocalBuzzDimens.space4)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun SubscriptionStore.toDisplayLabel(): String = when (this) {
    SubscriptionStore.PLAY_STORE -> "Google Play"
    SubscriptionStore.APP_STORE -> "App Store"
    SubscriptionStore.STRIPE -> "Stripe"
    SubscriptionStore.RC_BILLING -> "Web billing"
    SubscriptionStore.PROMOTIONAL -> "Promotional"
    SubscriptionStore.UNKNOWN -> "Unknown"
}

@Preview(showBackground = true)
@Composable
private fun AccountSubscriptionScreenPreview() {
    LocalBuzzTheme {
        AccountSubscriptionScreen(
            uiState = AccountSubscriptionUiState(planState = AccountPlanState.FREE),
            onAction = {},
            onNavigateBack = {},
            onUpgrade = {},
        )
    }
}
