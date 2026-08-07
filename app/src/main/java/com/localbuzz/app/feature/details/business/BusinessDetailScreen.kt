package com.localbuzz.app.feature.details.business

import androidx.compose.foundation.clickable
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
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.feature.details.component.DetailUnavailableState
import com.localbuzz.app.feature.details.component.EngagementActionBar
import com.localbuzz.app.feature.details.component.ReportContentSheet
import com.localbuzz.app.feature.details.component.VerificationBadge
import com.localbuzz.app.feature.details.component.VerificationExplanationDialog
import com.localbuzz.app.feature.details.debugDetailsOrNull
import com.localbuzz.app.feature.details.format.DetailShareTextBuilder
import com.localbuzz.app.feature.details.format.toWeeklyRows
import com.localbuzz.app.feature.details.isPermanentlyUnavailable
import com.localbuzz.app.feature.details.toDetailErrorMessage
import com.localbuzz.app.feature.home.component.UnclaimedBadge
import com.localbuzz.app.feature.home.format.BusinessOpenState
import com.localbuzz.app.feature.home.format.DistanceFormatter
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessDetailScreen(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    /** Non-null only when [com.localbuzz.app.domain.model.Business.status] is
     * [BusinessStatus.UNCLAIMED] — walks the user into
     * `RegisterBusinessScreen(prefillBusinessId = business.id)`
     * (`BUSINESS_DISCOVERY.md`). Defaults to a no-op, same documented gap as
     * `HomeScreen.kt`'s own `onClaimBusiness` (`BusinessManagementGraph`
     * isn't wired into `MainScreen.kt`'s root `NavHost` yet). */
    onClaimBusiness: (businessId: String) -> Unit = {},
    viewModel: BusinessDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(BusinessDetailAction.TransientMessageShown)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LocalBuzzTopBar(
                title = uiState.business?.name ?: "Business",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.business != null) {
                        IconButton(onClick = {
                            viewModel.onAction(BusinessDetailAction.Share)
                            ExternalIntents.launchShare(context, DetailShareTextBuilder.forBusiness(uiState.business!!))
                        }) { Icon(LocalBuzzIcons.Share, contentDescription = "Share") }
                        IconButton(onClick = { viewModel.onAction(BusinessDetailAction.ToggleSave) }) {
                            Icon(
                                imageVector = if (uiState.isSaved) LocalBuzzIcons.Saved else LocalBuzzIcons.Unsaved,
                                contentDescription = if (uiState.isSaved) "Unsave" else "Save",
                            )
                        }
                        IconButton(onClick = { viewModel.onAction(BusinessDetailAction.OpenReportSheet) }) {
                            Icon(LocalBuzzIcons.Report, contentDescription = "Report")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            uiState.isLoading && uiState.business == null -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.business == null && uiState.error != null -> {
                val error = uiState.error!!
                if (error.isPermanentlyUnavailable()) {
                    DetailUnavailableState(
                        title = "This business is unavailable",
                        description = "It may have closed or been suspended.",
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    ErrorState(
                        message = error.toDetailErrorMessage(),
                        onRetry = { viewModel.onAction(BusinessDetailAction.Retry) },
                        debugDetails = error.debugDetailsOrNull(),
                        modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
                    )
                }
            }
            else -> {
                val business = uiState.business!!
                val zone = remember(business.timezone) { business.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault() }
                LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBuzzDimens.space24)) {
                    item {
                        AsyncImageCard(
                            contentDescription = "${business.name} cover photo",
                            imageUrl = business.coverImageUrl,
                            height = LocalBuzzDimens.heroImageHeight,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (uiState.isShowingCachedData) {
                        item { OfflineBanner(message = "Showing saved information", modifier = Modifier.fillMaxWidth()) }
                    }

                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                            Text(text = business.name, style = MaterialTheme.typography.headlineSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                Text(text = business.category, style = MaterialTheme.typography.bodyMedium)
                                VerificationBadge(
                                    label = verificationLabel(business.verificationStatus),
                                    isVerified = business.verificationStatus == BusinessVerificationStatus.VERIFIED,
                                    onClick = { viewModel.onAction(BusinessDetailAction.ShowVerificationExplanation) },
                                )
                                if (business.status == BusinessStatus.UNCLAIMED) UnclaimedBadge()
                            }
                            if (business.status == BusinessStatus.UNCLAIMED) {
                                Text(
                                    text = "This business hasn't been claimed by its owner yet. Are you the owner?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                SecondaryButton(
                                    text = "Claim this business",
                                    onClick = { onClaimBusiness(business.id) },
                                    fullWidth = false,
                                )
                            }
                            Text(
                                text = uiState.openStatusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (uiState.openState == BusinessOpenState.OPEN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            uiState.distanceMiles?.let { Text(text = "${DistanceFormatter.format(it)} away", style = MaterialTheme.typography.bodySmall) }
                            if (!business.description.isNullOrBlank()) {
                                Text(text = business.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            business.address?.let { address ->
                                Text(
                                    text = listOfNotNull(address.line1, address.city, address.state).joinToString(", "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                        ) {
                            val safePhone = business.phone
                            if (!safePhone.isNullOrBlank()) {
                                IconButton(onClick = { viewModel.onAction(BusinessDetailAction.Call); ExternalIntents.launchCall(context, safePhone) }) {
                                    Icon(LocalBuzzIcons.Call, contentDescription = "Call")
                                }
                            }
                            val safeWebsite = SafeUrl.sanitize(business.websiteUrl)
                            if (safeWebsite != null) {
                                IconButton(onClick = { viewModel.onAction(BusinessDetailAction.OpenWebsite); ExternalIntents.launchWebsite(context, safeWebsite) }) {
                                    Icon(LocalBuzzIcons.Website, contentDescription = "Website")
                                }
                            }
                            if (business.geo != null || business.address != null) {
                                IconButton(onClick = {
                                    viewModel.onAction(BusinessDetailAction.OpenDirections)
                                    ExternalIntents.launchDirections(context, business.geo, business.address, business.name)
                                }) { Icon(LocalBuzzIcons.Directions, contentDescription = "Directions") }
                            }
                            listOfNotNull(
                                business.socialLinks.facebook, business.socialLinks.instagram, business.socialLinks.x,
                                business.socialLinks.tiktok, business.socialLinks.youtube, business.socialLinks.linkedin,
                            ).forEach { url ->
                                val safeSocial = SafeUrl.sanitize(url)
                                if (safeSocial != null) {
                                    IconButton(onClick = { viewModel.onAction(BusinessDetailAction.OpenSocial(safeSocial)); ExternalIntents.launchWebsite(context, safeSocial) }) {
                                        Icon(LocalBuzzIcons.Website, contentDescription = "Social link")
                                    }
                                }
                            }
                        }
                    }

                    if (business.hours != null) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16)) {
                                Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                                    Text(text = "Hours", style = MaterialTheme.typography.titleSmall)
                                    business.hours.toWeeklyRows(java.time.Instant.now().atZone(zone).dayOfWeek).forEach { row ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                text = row.dayLabel,
                                                style = if (row.isToday) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                                            )
                                            val hoursText = if (row.dayHours.closed || row.dayHours.intervals.isEmpty()) {
                                                "Closed"
                                            } else {
                                                row.dayHours.intervals.joinToString(", ") { "${it.opensAt}–${it.closesAt}" }
                                            }
                                            Text(text = hoursText, style = if (row.isToday) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        EngagementActionBar(
                            isSaved = uiState.isSaved,
                            onToggleSave = { viewModel.onAction(BusinessDetailAction.ToggleSave) },
                            onShare = { viewModel.onAction(BusinessDetailAction.Share); ExternalIntents.launchShare(context, DetailShareTextBuilder.forBusiness(business)) },
                            onDirections = if (business.geo != null || business.address != null) {
                                { viewModel.onAction(BusinessDetailAction.OpenDirections); ExternalIntents.launchDirections(context, business.geo, business.address, business.name) }
                            } else {
                                null
                            },
                            onReport = { viewModel.onAction(BusinessDetailAction.OpenReportSheet) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    item { Text(text = "Active Events", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(LocalBuzzDimens.space16)) }
                    if (uiState.activeEvents.isEmpty() && !uiState.isContentLoading) {
                        item {
                            Text(
                                text = "No active events right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
                            )
                        }
                    } else {
                        items(uiState.activeEvents, key = { "event_${it.id}" }) { event ->
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { viewModel.onAction(BusinessDetailAction.OpenEvent(event.id)); onOpenEvent(event.id) }
                                    .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                            )
                        }
                    }

                    item { Text(text = "Active Specials", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(LocalBuzzDimens.space16)) }
                    if (uiState.activeSpecials.isEmpty() && !uiState.isContentLoading) {
                        item {
                            Text(
                                text = "No active specials right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
                            )
                        }
                    } else {
                        items(uiState.activeSpecials, key = { "special_${it.id}" }) { special ->
                            Text(
                                text = special.title,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { viewModel.onAction(BusinessDetailAction.OpenSpecial(special.id)); onOpenSpecial(special.id) }
                                    .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showVerificationExplanation && uiState.business != null) {
        VerificationExplanationDialog(
            title = verificationLabel(uiState.business!!.verificationStatus),
            explanation = verificationExplanation(uiState.business!!.verificationStatus),
            onDismiss = { viewModel.onAction(BusinessDetailAction.DismissVerificationExplanation) },
        )
    }

    val reportSheet = uiState.reportSheet
    if (reportSheet != null) {
        ModalBottomSheet(onDismissRequest = { viewModel.onAction(BusinessDetailAction.DismissReportSheet) }, sheetState = rememberModalBottomSheetState()) {
            ReportContentSheet(
                state = reportSheet,
                onReasonSelected = { viewModel.onAction(BusinessDetailAction.ReportReasonSelected(it)) },
                onDetailsChanged = { viewModel.onAction(BusinessDetailAction.ReportDetailsChanged(it)) },
                onSubmit = { viewModel.onAction(BusinessDetailAction.SubmitReport) },
            )
        }
    }
}

private fun verificationLabel(status: BusinessVerificationStatus): String = when (status) {
    BusinessVerificationStatus.VERIFIED -> "Verified business"
    BusinessVerificationStatus.PENDING -> "Pending verification"
    BusinessVerificationStatus.UNVERIFIED, BusinessVerificationStatus.REJECTED, BusinessVerificationStatus.SUSPENDED, BusinessVerificationStatus.UNKNOWN -> "Unverified business"
}

private fun verificationExplanation(status: BusinessVerificationStatus): String = when (status) {
    BusinessVerificationStatus.VERIFIED -> "Ownership confirmed by LocalBuzz."
    BusinessVerificationStatus.PENDING -> "The owner has submitted verification information."
    else -> "Ownership has not yet been confirmed."
}
