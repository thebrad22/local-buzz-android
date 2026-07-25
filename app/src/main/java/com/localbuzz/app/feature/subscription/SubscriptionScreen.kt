package com.localbuzz.app.feature.subscription

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.billing.revenuecat.RenewalState
import com.localbuzz.app.core.billing.revenuecat.SubscriptionStore
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

private data class ProBenefit(val textRes: Int)

private val proBenefits = listOf(
    ProBenefit(R.string.subscription_benefit_buzz),
    ProBenefit(R.string.subscription_benefit_ad_free),
    ProBenefit(R.string.subscription_benefit_gemini_discovery),
    ProBenefit(R.string.subscription_benefit_gemini_optimization),
    ProBenefit(R.string.subscription_benefit_explore_filters),
    ProBenefit(R.string.subscription_benefit_supporter_badge),
)

@Composable
fun SubscriptionRoute(
    onNavigateBack: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(uiState.infoMessage) {
        uiState.infoMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(SubscriptionUiAction.InfoMessageShown)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateBackOnConfirmedPurchase.collect { onNavigateBack() }
    }

    SubscriptionScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onSubscribeClicked = {
            val activity = context as? Activity ?: return@SubscriptionScreen
            viewModel.onAction(SubscriptionUiAction.SubscribeClicked(activity))
        },
    )
}

@Composable
private fun SubscriptionScreen(
    uiState: SubscriptionUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (SubscriptionUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onSubscribeClicked: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = { LocalBuzzTopBar(title = stringResource(R.string.subscription_title), onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            uiState.offlineInfo?.let { offline ->
                OfflineBanner(
                    message = stringResource(
                        R.string.subscription_offline_message,
                        offline.lastUpdatedAt?.toString() ?: "—",
                    ),
                )
            }

            when (val screenState = uiState.screenState) {
                PaywallScreenState.Loading ->
                    LoadingScreen(message = stringResource(R.string.subscription_loading_message))

                PaywallScreenState.NotConfigured -> NotConfiguredContent()

                is PaywallScreenState.OfferingsUnavailable ->
                    ErrorState(
                        message = screenState.message.ifBlank { stringResource(R.string.subscription_offerings_error_title) },
                        onRetry = { onAction(SubscriptionUiAction.RetryClicked) },
                    )

                is PaywallScreenState.NeedsSubscription -> PaywallContent(
                    packages = screenState.packages,
                    selectedPackageId = uiState.selectedPackageId,
                    isPurchaseInFlight = uiState.isPurchaseInFlight,
                    isRestoreInFlight = uiState.isRestoreInFlight,
                    onAction = onAction,
                    onSubscribeClicked = onSubscribeClicked,
                )

                is PaywallScreenState.CurrentSubscriber -> SubscriberContent(
                    detail = screenState.detail,
                    titleRes = R.string.subscription_current_subscriber_title,
                    isBillingIssue = false,
                    onManageSubscriptionClicked = {
                        onAction(SubscriptionUiAction.ManageSubscriptionClicked)
                        screenState.detail.manageSubscriptionUrl?.let(uriHandler::openUri)
                    },
                )

                is PaywallScreenState.BillingIssue -> SubscriberContent(
                    detail = screenState.detail,
                    titleRes = R.string.subscription_billing_issue_title,
                    isBillingIssue = true,
                    onManageSubscriptionClicked = {
                        onAction(SubscriptionUiAction.ManageSubscriptionClicked)
                        screenState.detail.manageSubscriptionUrl?.let(uriHandler::openUri)
                    },
                )
            }
        }
    }
}

@Composable
private fun NotConfiguredContent() {
    Column(
        modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = LocalBuzzIcons.Error, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = stringResource(R.string.subscription_not_configured_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = LocalBuzzDimens.space12),
        )
        Text(
            text = stringResource(R.string.subscription_not_configured_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = LocalBuzzDimens.space8),
        )
    }
}

@Composable
private fun PaywallContent(
    packages: List<PaywallPackageUi>,
    selectedPackageId: String?,
    isPurchaseInFlight: Boolean,
    isRestoreInFlight: Boolean,
    onAction: (SubscriptionUiAction) -> Unit,
    onSubscribeClicked: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(LocalBuzzDimens.space16),
        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
    ) {
        Text(text = stringResource(R.string.subscription_headline), style = MaterialTheme.typography.titleMedium)
        proBenefits.forEach { benefit ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = stringResource(benefit.textRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = LocalBuzzDimens.space8),
                )
            }
        }

        if (packages.isEmpty()) {
            Text(
                text = stringResource(R.string.subscription_offerings_error_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        packages.forEach { pkg ->
            PackageCard(
                pkg = pkg,
                selected = pkg.packageId == selectedPackageId,
                onSelected = { onAction(SubscriptionUiAction.PackageSelected(pkg.packageId)) },
            )
        }

        PrimaryButton(
            text = stringResource(R.string.subscription_subscribe_action),
            onClick = onSubscribeClicked,
            enabled = selectedPackageId != null && !isPurchaseInFlight,
            isLoading = isPurchaseInFlight,
        )
        Text(
            text = stringResource(R.string.subscription_recurring_disclosure),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SecondaryButton(
            text = stringResource(R.string.subscription_restore_action),
            onClick = { onAction(SubscriptionUiAction.RestorePurchasesClicked) },
            enabled = !isRestoreInFlight,
        )

        LegalLinksRow()
    }
}

@Composable
private fun PackageCard(pkg: PaywallPackageUi, selected: Boolean, onSelected: () -> Unit) {
    Card(
        shape = LocalBuzzShapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelected),
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelected)
            Column(modifier = Modifier.padding(start = LocalBuzzDimens.space8)) {
                Text(
                    text = if (pkg.isAnnual) "Annual" else "Monthly",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(text = pkg.priceFormatted, style = MaterialTheme.typography.bodyMedium)
                pkg.introOfferText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriberContent(
    detail: SubscriberDetailUi,
    titleRes: Int,
    isBillingIssue: Boolean,
    onManageSubscriptionClicked: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
    ) {
        Icon(
            imageVector = if (isBillingIssue) LocalBuzzIcons.Error else LocalBuzzIcons.Verified,
            contentDescription = null,
            tint = if (isBillingIssue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
        Text(text = stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
        if (isBillingIssue) {
            Text(
                text = stringResource(R.string.subscription_billing_issue_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        detail.expiresAt?.let {
            val renewalLabel = when (detail.renewalState) {
                RenewalState.WILL_RENEW -> "Renews"
                RenewalState.WILL_NOT_RENEW -> "Expires"
                RenewalState.UNKNOWN -> "Valid until"
            }
            Text(text = "$renewalLabel $it", style = MaterialTheme.typography.bodyMedium)
        }
        if (detail.manageSubscriptionUrl != null) {
            PrimaryButton(text = stringResource(R.string.subscription_manage_action), onClick = onManageSubscriptionClicked)
        } else if (detail.store == SubscriptionStore.PROMOTIONAL) {
            Text(
                text = "This is a promotional Pro grant — nothing to manage here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LegalLinksRow()
    }
}

@Composable
private fun LegalLinksRow() {
    val uriHandler = LocalUriHandler.current
    Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16)) {
        TextButton(onClick = { uriHandler.openUri("https://localbuzz.app/terms") }) {
            Text(stringResource(R.string.subscription_terms_action))
        }
        TextButton(onClick = { uriHandler.openUri("https://localbuzz.app/privacy") }) {
            Text(stringResource(R.string.subscription_privacy_action))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SubscriptionScreenNeedsSubscriptionPreview() {
    LocalBuzzTheme {
        SubscriptionScreen(
            uiState = SubscriptionUiState(
                screenState = PaywallScreenState.NeedsSubscription(
                    packages = listOf(
                        PaywallPackageUi("monthly", "localbuzz_pro_monthly", "Monthly", "$4.99/mo", null, false),
                        PaywallPackageUi("annual", "localbuzz_pro_yearly", "Annual", "$39.99/yr", "7 days free", true),
                    ),
                ),
                selectedPackageId = "annual",
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onNavigateBack = {},
            onSubscribeClicked = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SubscriptionScreenNotConfiguredPreview() {
    LocalBuzzTheme {
        SubscriptionScreen(
            uiState = SubscriptionUiState(screenState = PaywallScreenState.NotConfigured),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onNavigateBack = {},
            onSubscribeClicked = {},
        )
    }
}
