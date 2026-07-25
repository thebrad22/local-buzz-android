package com.localbuzz.app.feature.details.special

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.common.SafeUrl
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.feature.details.component.DetailBannerTone
import com.localbuzz.app.feature.details.component.DetailStatusBanner
import com.localbuzz.app.feature.details.component.DetailUnavailableState
import com.localbuzz.app.feature.details.component.EngagementActionBar
import com.localbuzz.app.feature.details.component.LocationInformationCard
import com.localbuzz.app.feature.details.component.OrganizerBusinessCard
import com.localbuzz.app.feature.details.component.ReportContentSheet
import com.localbuzz.app.feature.details.debugDetailsOrNull
import com.localbuzz.app.feature.details.format.DetailShareTextBuilder
import com.localbuzz.app.feature.details.format.SpecialExpirationFormatter
import com.localbuzz.app.feature.details.isPermanentlyUnavailable
import com.localbuzz.app.feature.details.model.SimilarContentState
import com.localbuzz.app.feature.details.toDetailErrorMessage
import com.localbuzz.app.feature.home.format.DistanceFormatter
import com.localbuzz.app.feature.home.format.SpecialPriceFormatter
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialDetailScreen(
    onNavigateBack: () -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    viewModel: SpecialDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val zone = remember(uiState.special?.timezone) {
        uiState.special?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    }
    val now = Instant.now()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.couponCopiedMessage) {
        uiState.couponCopiedMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(SpecialDetailAction.CouponCopiedMessageShown)
        }
    }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(SpecialDetailAction.TransientMessageShown)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LocalBuzzTopBar(
                title = uiState.special?.title ?: "Special",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.special != null) {
                        IconButton(onClick = {
                            viewModel.onAction(SpecialDetailAction.Share)
                            ExternalIntents.launchShare(context, DetailShareTextBuilder.forSpecial(uiState.special!!, uiState.business?.name, zone, now))
                        }) { Icon(LocalBuzzIcons.Share, contentDescription = "Share") }
                        IconButton(onClick = { viewModel.onAction(SpecialDetailAction.ToggleSave) }) {
                            Icon(
                                imageVector = if (uiState.isSaved) LocalBuzzIcons.Saved else LocalBuzzIcons.Unsaved,
                                contentDescription = if (uiState.isSaved) "Unsave" else "Save",
                            )
                        }
                        IconButton(onClick = { viewModel.onAction(SpecialDetailAction.OpenReportSheet) }) {
                            Icon(LocalBuzzIcons.Report, contentDescription = "Report")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            uiState.isLoading && uiState.special == null -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.special == null && uiState.error != null -> {
                val error = uiState.error!!
                if (error.isPermanentlyUnavailable()) {
                    DetailUnavailableState(modifier = Modifier.padding(padding))
                } else {
                    ErrorState(
                        message = error.toDetailErrorMessage(),
                        onRetry = { viewModel.onAction(SpecialDetailAction.Retry) },
                        debugDetails = error.debugDetailsOrNull(),
                        modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
                    )
                }
            }
            else -> {
                val special = uiState.special!!
                val availability = uiState.availability(now)
                val priceDisplay = SpecialPriceFormatter.format(special.originalPrice, special.offerPrice, special.currency)
                LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBuzzDimens.space24)) {
                    item {
                        AsyncImageCard(
                            contentDescription = special.title,
                            imageUrl = special.imageUrl,
                            height = LocalBuzzDimens.heroImageHeight,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (uiState.isShowingCachedData) {
                        item { OfflineBanner(message = "Showing saved information", modifier = Modifier.fillMaxWidth()) }
                    }
                    statusBannerText(availability)?.let { text ->
                        item { DetailStatusBanner(text = text, tone = DetailBannerTone.WARNING, modifier = Modifier.fillMaxWidth()) }
                    }

                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                            Text(text = special.title, style = MaterialTheme.typography.headlineSmall)
                            if (!uiState.business?.name.isNullOrBlank()) {
                                Text(text = uiState.business!!.name, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (special.sponsored) Text(text = "Sponsored", style = MaterialTheme.typography.bodySmall)
                            if (priceDisplay.hasPriceInfo) {
                                Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                    priceDisplay.originalPriceText?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
                                    priceDisplay.offerPriceText?.let { Text(text = it, style = MaterialTheme.typography.titleMedium) }
                                    priceDisplay.discountLabel?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
                                }
                            }
                            if (availability != SpecialAvailability.EXPIRED) {
                                Text(text = SpecialExpirationFormatter.format(special.expiresAt, now, zone), style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                if (special.inStore) Text(text = "In-store", style = MaterialTheme.typography.bodySmall)
                                if (special.online) Text(text = "Online", style = MaterialTheme.typography.bodySmall)
                            }
                            if (special.quantityCap != null) {
                                Text(text = "Limit ${special.quantityCap} per customer", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (!special.couponCode.isNullOrBlank() || !special.redemptionInstructions.isNullOrBlank() || !special.terms.isNullOrBlank()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16)) {
                                Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                    Text(text = "How to redeem", style = MaterialTheme.typography.titleSmall)
                                    if (!special.redemptionInstructions.isNullOrBlank()) {
                                        Text(text = special.redemptionInstructions, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (!special.couponCode.isNullOrBlank()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                            Text(text = special.couponCode, style = MaterialTheme.typography.titleMedium)
                                            IconButton(onClick = {
                                                viewModel.onAction(SpecialDetailAction.CopyCoupon)
                                                ExternalIntents.copyToClipboard(context, "Coupon code", special.couponCode)
                                            }) {
                                                Icon(LocalBuzzIcons.Copy, contentDescription = "Copy code")
                                            }
                                        }
                                    }
                                    if (!special.terms.isNullOrBlank()) {
                                        Text(text = special.terms, style = MaterialTheme.typography.bodySmall)
                                    }
                                    val safeOfferUrl = SafeUrl.sanitize(special.redemptionUrl)
                                    if (availability == SpecialAvailability.ACTIVE && safeOfferUrl != null) {
                                        PrimaryButton(
                                            text = "Open Offer",
                                            fullWidth = false,
                                            icon = LocalBuzzIcons.Coupon,
                                            onClick = { viewModel.onAction(SpecialDetailAction.OpenOffer); ExternalIntents.launchWebsite(context, safeOfferUrl) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        LocationInformationCard(
                            venueName = uiState.business?.name,
                            addressLine = special.address?.let { listOfNotNull(it.line1, it.city, it.state).joinToString(", ") },
                            distanceText = uiState.distanceMiles?.let { "${DistanceFormatter.format(it)} away" },
                            onDirections = if (special.geo != null || special.address != null) {
                                { viewModel.onAction(SpecialDetailAction.OpenDirections); ExternalIntents.launchDirections(context, special.geo, special.address, special.title) }
                            } else {
                                null
                            },
                            onCopyAddress = special.address?.let { address ->
                                { ExternalIntents.copyToClipboard(context, "Address", listOfNotNull(address.line1, address.city, address.state).joinToString(", ")) }
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    item {
                        OrganizerBusinessCard(
                            businessName = uiState.business?.name,
                            businessLogoUrl = uiState.business?.logoUrl,
                            businessCategory = uiState.business?.category,
                            isBusinessVerified = uiState.business?.verificationStatus == BusinessVerificationStatus.VERIFIED,
                            onViewBusiness = { viewModel.onAction(SpecialDetailAction.OpenBusiness); onOpenBusiness(special.businessId) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    item {
                        EngagementActionBar(
                            isSaved = uiState.isSaved,
                            onToggleSave = { viewModel.onAction(SpecialDetailAction.ToggleSave) },
                            onShare = {
                                viewModel.onAction(SpecialDetailAction.Share)
                                ExternalIntents.launchShare(context, DetailShareTextBuilder.forSpecial(special, uiState.business?.name, zone, now))
                            },
                            onDirections = if (special.geo != null || special.address != null) {
                                { viewModel.onAction(SpecialDetailAction.OpenDirections); ExternalIntents.launchDirections(context, special.geo, special.address, special.title) }
                            } else {
                                null
                            },
                            onReport = { viewModel.onAction(SpecialDetailAction.OpenReportSheet) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    val similar = uiState.similarSpecials
                    if (similar is SimilarContentState.Content) {
                        item { Text(text = "Similar Specials", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(LocalBuzzDimens.space16)) }
                        items(similar.items, key = { it.item.id }) { match ->
                            SecondaryButton(
                                text = match.item.title,
                                fullWidth = false,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                                onClick = { viewModel.onAction(SpecialDetailAction.OpenSimilarSpecial(match.item.id)); onOpenSpecial(match.item.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    val reportSheet = uiState.reportSheet
    if (reportSheet != null) {
        ModalBottomSheet(onDismissRequest = { viewModel.onAction(SpecialDetailAction.DismissReportSheet) }, sheetState = rememberModalBottomSheetState()) {
            ReportContentSheet(
                state = reportSheet,
                onReasonSelected = { viewModel.onAction(SpecialDetailAction.ReportReasonSelected(it)) },
                onDetailsChanged = { viewModel.onAction(SpecialDetailAction.ReportDetailsChanged(it)) },
                onSubmit = { viewModel.onAction(SpecialDetailAction.SubmitReport) },
            )
        }
    }
}

private fun statusBannerText(availability: SpecialAvailability): String? = when (availability) {
    SpecialAvailability.EXPIRED -> "This offer has expired"
    SpecialAvailability.UNPUBLISHED -> "This offer is no longer available"
    SpecialAvailability.STARTS_SOON -> "This offer hasn't started yet"
    SpecialAvailability.ACTIVE -> null
}
