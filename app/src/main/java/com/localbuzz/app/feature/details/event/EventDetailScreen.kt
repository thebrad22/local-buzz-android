package com.localbuzz.app.feature.details.event

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.feature.details.component.DetailBannerTone
import com.localbuzz.app.feature.details.component.DetailStatusBanner
import com.localbuzz.app.feature.details.component.DetailUnavailableState
import com.localbuzz.app.feature.details.component.EngagementActionBar
import com.localbuzz.app.feature.details.component.LocationInformationCard
import com.localbuzz.app.feature.details.component.OrganizerBusinessCard
import com.localbuzz.app.feature.details.component.ReportContentSheet
import com.localbuzz.app.feature.details.component.SourceInformationCard
import com.localbuzz.app.feature.details.component.VerificationBadge
import com.localbuzz.app.feature.details.debugDetailsOrNull
import com.localbuzz.app.feature.details.format.DetailShareTextBuilder
import com.localbuzz.app.feature.details.format.EventTimeFormatter
import com.localbuzz.app.feature.details.isPermanentlyUnavailable
import com.localbuzz.app.feature.details.model.SimilarContentState
import com.localbuzz.app.feature.details.toDetailErrorMessage
import com.localbuzz.app.feature.home.component.toDisplayLabel
import com.localbuzz.app.feature.home.format.DistanceFormatter
import com.localbuzz.app.feature.home.format.EventCostFormatter
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    onNavigateBack: () -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenEvent: (String) -> Unit,
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val zone = remember(uiState.event?.timezone) {
        uiState.event?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(EventDetailAction.TransientMessageShown)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LocalBuzzTopBar(
                title = uiState.event?.title ?: "Event",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.event != null) {
                        IconButton(onClick = {
                            viewModel.onAction(EventDetailAction.Share)
                            ExternalIntents.launchShare(context, DetailShareTextBuilder.forEvent(uiState.event!!, zone))
                        }) {
                            Icon(LocalBuzzIcons.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = { viewModel.onAction(EventDetailAction.ToggleSave) }) {
                            Icon(
                                imageVector = if (uiState.isSaved) LocalBuzzIcons.Saved else LocalBuzzIcons.Unsaved,
                                contentDescription = if (uiState.isSaved) "Unsave" else "Save",
                            )
                        }
                        IconButton(onClick = { viewModel.onAction(EventDetailAction.OpenReportSheet) }) {
                            Icon(LocalBuzzIcons.Report, contentDescription = "Report")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            uiState.isLoading && uiState.event == null -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.event == null && uiState.error != null -> {
                val error = uiState.error!!
                if (error.isPermanentlyUnavailable()) {
                    DetailUnavailableState(modifier = Modifier.padding(padding))
                } else {
                    ErrorState(
                        message = error.toDetailErrorMessage(),
                        onRetry = { viewModel.onAction(EventDetailAction.Retry) },
                        debugDetails = error.debugDetailsOrNull(),
                        modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
                    )
                }
            }
            else -> {
                val event = uiState.event!!
                LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBuzzDimens.space24)) {
                    item {
                        AsyncImageCard(
                            contentDescription = event.title,
                            imageUrl = event.imageUrl,
                            height = LocalBuzzDimens.heroImageHeight,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (uiState.isShowingCachedData) {
                        item { OfflineBanner(message = "Showing saved information", modifier = Modifier.fillMaxWidth()) }
                    }
                    statusBannerText(uiState)?.let { text ->
                        item { DetailStatusBanner(text = text, tone = DetailBannerTone.WARNING, modifier = Modifier.fillMaxWidth()) }
                    }

                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
                            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                        ) {
                            Text(text = event.title, style = MaterialTheme.typography.headlineSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                                Text(text = event.category.toDisplayLabel(), style = MaterialTheme.typography.bodyMedium)
                                if (isEventVerified(event.verificationStatus)) {
                                    VerificationBadge(label = verificationLabel(event.verificationStatus))
                                }
                                if (event.sponsored) Text(text = "Sponsored", style = MaterialTheme.typography.bodySmall)
                            }
                            if (event.familyFriendly == true) {
                                Text(text = "Family-friendly", style = MaterialTheme.typography.bodySmall)
                            }
                            if (!event.ageRestriction.isNullOrBlank()) {
                                Text(text = "Age restriction: ${event.ageRestriction}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (event.capacity != null) {
                                Text(text = "Capacity: ${event.capacity}", style = MaterialTheme.typography.bodySmall)
                            }

                            val timeDisplay = EventTimeFormatter.format(event.startAt, event.endAt, event.timezone)
                            Text(text = timeDisplay.startDateText, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = buildString {
                                    append(timeDisplay.startTimeText)
                                    if (timeDisplay.endTimeText != null) append(" – ${timeDisplay.endTimeText}")
                                    append(" ${timeDisplay.timezoneLabel}")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (timeDisplay.endDateText != null) {
                                Text(text = "Ends ${timeDisplay.endDateText}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (timeDisplay.viewerZoneNote != null) {
                                Text(
                                    text = timeDisplay.viewerZoneNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!event.recurrence.isNullOrBlank()) {
                                Text(text = event.recurrence, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    item {
                        LocationInformationCard(
                            venueName = event.venueName,
                            addressLine = event.address?.let { listOfNotNull(it.line1, it.city, it.state).joinToString(", ") },
                            distanceText = uiState.distanceMiles?.let { "${DistanceFormatter.format(it)} away" },
                            onDirections = if (event.geo != null || event.address != null) {
                                {
                                    viewModel.onAction(EventDetailAction.OpenDirections)
                                    ExternalIntents.launchDirections(context, event.geo, event.address, event.title)
                                }
                            } else {
                                null
                            },
                            onCopyAddress = event.address?.let { address ->
                                { ExternalIntents.copyToClipboard(context, "Address", listOfNotNull(address.line1, address.city, address.state).joinToString(", ")) }
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
                            Text(text = "Cost", style = MaterialTheme.typography.titleSmall)
                            Text(text = EventCostFormatter.format(event.cost), style = MaterialTheme.typography.bodyMedium)
                            val safeTicketUrl = SafeUrl.sanitize(event.ticketUrl)
                            if (uiState.availability != EventAvailability.CANCELLED && safeTicketUrl != null) {
                                PrimaryButton(
                                    text = "Get Tickets",
                                    icon = LocalBuzzIcons.Ticket,
                                    fullWidth = false,
                                    onClick = {
                                        viewModel.onAction(EventDetailAction.OpenTicket)
                                        ExternalIntents.launchWebsite(context, safeTicketUrl)
                                    },
                                )
                            } else if (event.sourceType != SourceType.BUSINESS && event.sourceType != SourceType.ADMIN) {
                                Text(
                                    text = "Verify price with organizer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (!event.description.isNullOrBlank()) {
                        item {
                            var expanded by rememberSaveable { mutableStateOf(false) }
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16)) {
                                Text(
                                    text = event.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                                )
                                TextButton(onClick = { expanded = !expanded }) {
                                    Text(if (expanded) "Show less" else "Show more")
                                }
                            }
                        }
                    }

                    item {
                        OrganizerBusinessCard(
                            businessName = uiState.business?.name,
                            businessLogoUrl = uiState.business?.logoUrl,
                            businessCategory = uiState.business?.category,
                            isBusinessVerified = uiState.business?.verificationStatus == BusinessVerificationStatus.VERIFIED,
                            organizerNameFallback = event.organizerName,
                            onViewBusiness = event.businessId?.let {
                                { viewModel.onAction(EventDetailAction.OpenBusiness); onOpenBusiness(it) }
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    if (event.sourceType == SourceType.EXTERNAL || event.sourceType == SourceType.USER_SUBMITTED) {
                        item {
                            val safeSourceUrl = SafeUrl.sanitize(event.sourceUrl)
                            SourceInformationCard(
                                verificationLabel = verificationLabel(event.verificationStatus),
                                sourceName = event.sourceName,
                                retrievedAt = event.sourceRetrievedAt,
                                zone = zone,
                                onOpenSource = safeSourceUrl?.let {
                                    { viewModel.onAction(EventDetailAction.OpenSource); ExternalIntents.launchWebsite(context, it) }
                                },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                            )
                        }
                    }

                    item {
                        EngagementActionBar(
                            isSaved = uiState.isSaved,
                            onToggleSave = { viewModel.onAction(EventDetailAction.ToggleSave) },
                            onShare = {
                                viewModel.onAction(EventDetailAction.Share)
                                ExternalIntents.launchShare(context, DetailShareTextBuilder.forEvent(event, zone))
                            },
                            onDirections = if (event.geo != null || event.address != null) {
                                { viewModel.onAction(EventDetailAction.OpenDirections); ExternalIntents.launchDirections(context, event.geo, event.address, event.title) }
                            } else {
                                null
                            },
                            onReport = { viewModel.onAction(EventDetailAction.OpenReportSheet) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16),
                        )
                    }

                    item {
                        SecondaryButton(
                            text = "Add to Calendar",
                            icon = LocalBuzzIcons.Calendar,
                            fullWidth = false,
                            modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16),
                            onClick = {
                                viewModel.onAction(EventDetailAction.AddToCalendar)
                                ExternalIntents.launchAddToCalendar(context, event, zone)
                            },
                        )
                    }

                    val similar = uiState.similarEvents
                    if (similar is SimilarContentState.Content) {
                        item {
                            Text(
                                text = "Similar Events",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(LocalBuzzDimens.space16),
                            )
                        }
                        items(similar.items, key = { it.item.id }) { match ->
                            SecondaryButton(
                                text = match.item.title,
                                fullWidth = false,
                                modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                                onClick = { viewModel.onAction(EventDetailAction.OpenSimilarEvent(match.item.id)); onOpenEvent(match.item.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    val reportSheet = uiState.reportSheet
    if (reportSheet != null) {
        ModalBottomSheet(onDismissRequest = { viewModel.onAction(EventDetailAction.DismissReportSheet) }, sheetState = rememberModalBottomSheetState()) {
            ReportContentSheet(
                state = reportSheet,
                onReasonSelected = { viewModel.onAction(EventDetailAction.ReportReasonSelected(it)) },
                onDetailsChanged = { viewModel.onAction(EventDetailAction.ReportDetailsChanged(it)) },
                onSubmit = { viewModel.onAction(EventDetailAction.SubmitReport) },
            )
        }
    }
}

private fun statusBannerText(uiState: EventDetailUiState): String? = when (uiState.availability) {
    EventAvailability.CANCELLED -> "This event has been cancelled"
    EventAvailability.EXPIRED -> "This event has ended"
    EventAvailability.UNPUBLISHED -> "This listing is no longer public"
    EventAvailability.ACTIVE -> if (uiState.event?.verificationStatus == EventVerificationStatus.SOURCE_BACKED) {
        "Source-backed listing — information may have changed"
    } else {
        null
    }
}

private fun isEventVerified(status: EventVerificationStatus): Boolean =
    status == EventVerificationStatus.BUSINESS_VERIFIED || status == EventVerificationStatus.ADMIN_VERIFIED

private fun verificationLabel(status: EventVerificationStatus): String = when (status) {
    EventVerificationStatus.BUSINESS_VERIFIED -> "Verified by business"
    EventVerificationStatus.ADMIN_VERIFIED -> "Verified by LocalBuzz"
    EventVerificationStatus.SOURCE_BACKED -> "Information from source"
    EventVerificationStatus.UNVERIFIED, EventVerificationStatus.REJECTED, EventVerificationStatus.UNKNOWN -> "Not yet verified"
}
