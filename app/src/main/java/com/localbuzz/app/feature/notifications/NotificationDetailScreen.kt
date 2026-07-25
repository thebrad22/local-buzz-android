package com.localbuzz.app.feature.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.notifications.NotificationDestination
import com.localbuzz.app.core.notifications.resolveNotificationDestination
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.feature.notifications.format.NotificationTimeFormatter

/**
 * A single notification's expanded view — title/body/image/time — reached
 * from [NotificationDetailRoute]. Marks the notification read on load (via
 * [NotificationDetailViewModel]) and offers an "Open" action that resolves
 * the same [resolveNotificationDestination] allowlist [NotificationCenterScreen]
 * uses, so the two share exactly one deep-link resolution path.
 */
@Composable
fun NotificationDetailScreen(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzThread: (channelId: String, messageId: String) -> Unit,
    onOpenTrip: (String) -> Unit,
    viewModel: NotificationDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    fun open(notification: AppNotification) {
        when (val destination = resolveNotificationDestination(notification.type, notification.data)) {
            is NotificationDestination.Event -> onOpenEvent(destination.eventId)
            is NotificationDestination.Special -> onOpenSpecial(destination.specialId)
            is NotificationDestination.Business -> onOpenBusiness(destination.businessId)
            is NotificationDestination.BuzzThread -> onOpenBuzzThread(destination.channelId, destination.messageId)
            is NotificationDestination.Trip -> onOpenTrip(destination.tripId)
            NotificationDestination.AccountArea, NotificationDestination.Unresolvable -> Unit
        }
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Notification", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.fillMaxSize().padding(padding))
            uiState.notification == null -> ErrorState(
                message = uiState.errorMessage ?: "This notification is no longer available.",
                onRetry = { viewModel.onAction(NotificationDetailUiAction.Retry) },
                modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
            )
            else -> {
                val notification = uiState.notification!!
                val destination = resolveNotificationDestination(notification.type, notification.data)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    if (!notification.imageUrl.isNullOrBlank()) {
                        AsyncImageCard(contentDescription = notification.title, imageUrl = notification.imageUrl)
                    }
                    Text(text = notification.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = NotificationTimeFormatter.format(notification.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    notification.body?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (destination !is NotificationDestination.Unresolvable && destination !is NotificationDestination.AccountArea) {
                        PrimaryButton(
                            text = "Open",
                            onClick = { open(notification) },
                        )
                    }
                }
            }
        }
    }
}
