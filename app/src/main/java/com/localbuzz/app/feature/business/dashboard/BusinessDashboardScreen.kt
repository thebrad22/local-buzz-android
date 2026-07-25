package com.localbuzz.app.feature.business.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.usecase.business.ContentLifecycle

@Composable
fun BusinessDashboardScreen(
    onNavigateBack: () -> Unit,
    onEditBusiness: (String) -> Unit,
    onVerification: (String) -> Unit,
    onAnalytics: (String) -> Unit,
    onCreateEvent: (String) -> Unit,
    onEditEvent: (String, String) -> Unit,
    onCreateSpecial: (String) -> Unit,
    onEditSpecial: (String, String) -> Unit,
    onOpenPublishedEvent: (String) -> Unit,
    onOpenPublishedSpecial: (String) -> Unit,
    onOpenPublicBusiness: (String) -> Unit,
    viewModel: BusinessDashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { LocalBuzzTopBar(title = uiState.business?.name ?: "Dashboard", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(
                message = "We couldn't load this business.",
                onRetry = { viewModel.onAction(BusinessDashboardAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.business != null -> DashboardContent(
                uiState = uiState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                onAction = viewModel::onAction,
                onEditBusiness = { onEditBusiness(viewModel.businessId) },
                onVerification = { onVerification(viewModel.businessId) },
                onAnalytics = { onAnalytics(viewModel.businessId) },
                onCreateEvent = { onCreateEvent(viewModel.businessId) },
                onEditEvent = { eventId -> onEditEvent(viewModel.businessId, eventId) },
                onCreateSpecial = { onCreateSpecial(viewModel.businessId) },
                onEditSpecial = { specialId -> onEditSpecial(viewModel.businessId, specialId) },
                onOpenPublishedEvent = onOpenPublishedEvent,
                onOpenPublishedSpecial = onOpenPublishedSpecial,
                onOpenPublicBusiness = { onOpenPublicBusiness(viewModel.businessId) },
            )
        }
    }
}

@Composable
private fun DashboardContent(
    uiState: BusinessDashboardUiState,
    modifier: Modifier,
    onAction: (BusinessDashboardAction) -> Unit,
    onEditBusiness: () -> Unit,
    onVerification: () -> Unit,
    onAnalytics: () -> Unit,
    onCreateEvent: () -> Unit,
    onEditEvent: (String) -> Unit,
    onCreateSpecial: () -> Unit,
    onEditSpecial: (String) -> Unit,
    onOpenPublishedEvent: (String) -> Unit,
    onOpenPublishedSpecial: (String) -> Unit,
    onOpenPublicBusiness: () -> Unit,
) {
    val business = uiState.business ?: return
    Column(modifier = modifier) {
        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = business.name, style = MaterialTheme.typography.headlineSmall)
                Text(text = business.category, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(text = verificationBannerText(business.verificationStatus), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(text = "Profile ${uiState.profileCompleteness}% complete", style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { uiState.profileCompleteness / 100f }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(text = "Edit business", onClick = onEditBusiness, fullWidth = false)
                    SecondaryButton(text = "Verification", onClick = onVerification, fullWidth = false)
                    SecondaryButton(text = "Analytics", onClick = onAnalytics, fullWidth = false)
                    if (business.status == com.localbuzz.app.domain.model.BusinessStatus.ACTIVE) {
                        SecondaryButton(text = "View public page", onClick = onOpenPublicBusiness, fullWidth = false)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(text = "Create event", onClick = onCreateEvent, fullWidth = false)
                    PrimaryButton(text = "Create special", onClick = onCreateSpecial, fullWidth = false)
                }
            }
        }

        val tabs = ContentTab.entries.toList()
        TabRow(selectedTabIndex = tabs.indexOf(uiState.selectedTab)) {
            tabs.forEach { tab ->
                Tab(
                    selected = uiState.selectedTab == tab,
                    onClick = { onAction(BusinessDashboardAction.SelectTab(tab)) },
                    text = { Text(tabLabel(tab)) },
                )
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.events, key = { "event_${it.id}" }) { event ->
                EventRow(event = event, onAction = onAction, onEdit = { onEditEvent(event.id) }, onViewListing = { onOpenPublishedEvent(event.id) })
            }
            items(uiState.specials, key = { "special_${it.id}" }) { special ->
                SpecialRow(special = special, onAction = onAction, onEdit = { onEditSpecial(special.id) }, onViewListing = { onOpenPublishedSpecial(special.id) })
            }
        }
    }
}

@Composable
private fun EventRow(event: Event, onAction: (BusinessDashboardAction) -> Unit, onEdit: () -> Unit, onViewListing: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = event.title, style = MaterialTheme.typography.titleSmall)
            Text(text = event.status.value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(text = "Edit", onClick = onEdit, fullWidth = false)
                if (event.status == EventStatus.PUBLISHED) {
                    SecondaryButton(text = "View listing", onClick = onViewListing, fullWidth = false)
                }
                if (ContentLifecycle.canPublishEvent(event.status)) {
                    SecondaryButton(text = "Publish", onClick = { onAction(BusinessDashboardAction.PublishEvent(event.id)) }, fullWidth = false)
                }
                if (ContentLifecycle.canUnpublishEvent(event.status)) {
                    SecondaryButton(text = "Unpublish", onClick = { onAction(BusinessDashboardAction.UnpublishEvent(event.id)) }, fullWidth = false)
                }
                if (ContentLifecycle.canDuplicateEvent(event.status)) {
                    SecondaryButton(text = "Duplicate", onClick = { onAction(BusinessDashboardAction.DuplicateEvent(event)) }, fullWidth = false)
                }
                if (ContentLifecycle.canDeleteEvent(event.status)) {
                    SecondaryButton(text = "Delete", onClick = { onAction(BusinessDashboardAction.DeleteEvent(event.id)) }, fullWidth = false)
                }
            }
        }
    }
}

@Composable
private fun SpecialRow(special: Special, onAction: (BusinessDashboardAction) -> Unit, onEdit: () -> Unit, onViewListing: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = special.title, style = MaterialTheme.typography.titleSmall)
            Text(text = special.status.value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(text = "Edit", onClick = onEdit, fullWidth = false)
                if (special.status == SpecialStatus.PUBLISHED) {
                    SecondaryButton(text = "View listing", onClick = onViewListing, fullWidth = false)
                }
                if (ContentLifecycle.canPublishSpecial(special.status)) {
                    SecondaryButton(text = "Publish", onClick = { onAction(BusinessDashboardAction.PublishSpecial(special.id)) }, fullWidth = false)
                }
                if (ContentLifecycle.canUnpublishSpecial(special.status)) {
                    SecondaryButton(text = "Unpublish", onClick = { onAction(BusinessDashboardAction.UnpublishSpecial(special.id)) }, fullWidth = false)
                }
                if (ContentLifecycle.canDuplicateSpecial(special.status)) {
                    SecondaryButton(text = "Duplicate", onClick = { onAction(BusinessDashboardAction.DuplicateSpecial(special)) }, fullWidth = false)
                }
                if (ContentLifecycle.canDeleteSpecial(special.status)) {
                    SecondaryButton(text = "Delete", onClick = { onAction(BusinessDashboardAction.DeleteSpecial(special.id)) }, fullWidth = false)
                }
            }
        }
    }
}

private fun tabLabel(tab: ContentTab): String = when (tab) {
    ContentTab.DRAFT -> "Draft"
    ContentTab.PUBLISHED -> "Published"
    ContentTab.EXPIRED -> "Expired"
}

private fun verificationBannerText(status: com.localbuzz.app.domain.model.BusinessVerificationStatus): String = when (status) {
    com.localbuzz.app.domain.model.BusinessVerificationStatus.UNVERIFIED -> "Unverified — submit verification to build trust with customers."
    com.localbuzz.app.domain.model.BusinessVerificationStatus.PENDING -> "Verification pending review."
    com.localbuzz.app.domain.model.BusinessVerificationStatus.VERIFIED -> "Verified business."
    com.localbuzz.app.domain.model.BusinessVerificationStatus.REJECTED -> "Verification rejected — review and resubmit."
    com.localbuzz.app.domain.model.BusinessVerificationStatus.SUSPENDED -> "This business is suspended."
    com.localbuzz.app.domain.model.BusinessVerificationStatus.UNKNOWN -> "Verification status unknown."
}
