package com.localbuzz.app.feature.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.notifications.NotificationDestination
import com.localbuzz.app.core.notifications.resolveNotificationDestination
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.feature.notifications.component.NotificationRow

/**
 * Notification Center — the list view reached from [NotificationsRoute].
 * Row taps resolve their deep link via [resolveNotificationDestination] (the
 * same allowlisted resolver `core.firebase.NotificationRouter`'s future real
 * implementation should call — see `INTEGRATION_REQUIREMENTS.md`) and
 * dispatch to whichever `onOpenX` callback matches; an
 * [NotificationDestination.Unresolvable]/[NotificationDestination.AccountArea]
 * result still marks the notification read but simply doesn't navigate
 * anywhere further for `AccountArea` today (no dedicated screen exists yet
 * in this chunk's ownership for the two notification types that resolve to
 * it — see `INTEGRATION_REQUIREMENTS.md`).
 */
@Composable
fun NotificationCenterScreen(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzThread: (channelId: String, messageId: String) -> Unit,
    onOpenTrip: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (String) -> Unit,
    viewModel: NotificationCenterViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(NotificationCenterUiAction.TransientMessageShown)
        }
    }

    fun open(notification: AppNotification) {
        viewModel.onAction(NotificationCenterUiAction.Open(notification))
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LocalBuzzTopBar(
                title = "Notifications",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(imageVector = LocalBuzzIcons.OverflowMenu, contentDescription = "Notification settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                uiState.isLoading -> LoadingScreen()
                uiState.errorMessage != null && uiState.entries.isEmpty() -> ErrorState(
                    message = uiState.errorMessage!!,
                    onRetry = { viewModel.onAction(NotificationCenterUiAction.Retry) },
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                )
                uiState.entries.isEmpty() -> EmptyState(
                    title = "No notifications yet",
                    description = "We'll let you know when something local happens.",
                    icon = LocalBuzzIcons.EmptyInbox,
                    modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                )
                else -> {
                    if (uiState.hasUnread) {
                        TextButton(
                            onClick = { viewModel.onAction(NotificationCenterUiAction.MarkAllRead) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Mark all as read", modifier = Modifier.padding(vertical = LocalBuzzDimens.space4))
                        }
                        HorizontalDivider()
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = LocalBuzzDimens.space8),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4),
                    ) {
                        items(uiState.entries, key = { it.notification.id }) { entry ->
                            NotificationRow(
                                notification = entry.notification,
                                isRead = entry.isRead,
                                onOpen = { open(entry.notification) },
                                onMarkRead = { viewModel.onAction(NotificationCenterUiAction.MarkRead(entry.notification.id)) },
                                onMarkUnread = { viewModel.onAction(NotificationCenterUiAction.MarkUnread(entry.notification.id)) },
                                onDismiss = { viewModel.onAction(NotificationCenterUiAction.Dismiss(entry.notification.id)) },
                                onViewDetails = { onOpenDetail(entry.notification.id) },
                            )
                        }
                        if (uiState.canLoadMore) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    TextButton(
                                        onClick = { viewModel.onAction(NotificationCenterUiAction.LoadMore) },
                                        enabled = !uiState.isLoadingMore,
                                    ) {
                                        Text(if (uiState.isLoadingMore) "Loading…" else "Load more")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
