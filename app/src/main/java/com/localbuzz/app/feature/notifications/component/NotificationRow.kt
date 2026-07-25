package com.localbuzz.app.feature.notifications.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.notifications.NotificationTypes
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.feature.notifications.format.NotificationTimeFormatter

/** Icon shown per notification `type` — a plain, allowlisted mapping (same
 * spirit as `NotificationChannels.notificationTypeToChannelId`, just for
 * iconography rather than routing). Unknown types fall back to the generic
 * bell icon. */
private fun iconForNotificationType(type: String): ImageVector = when (type) {
    NotificationTypes.EVENT_REMINDER, NotificationTypes.EVENT_UPDATED, NotificationTypes.EVENT_CANCELLED -> LocalBuzzIcons.Calendar
    NotificationTypes.SPECIAL_EXPIRING -> LocalBuzzIcons.Coupon
    NotificationTypes.WEEKEND_RECOMMENDATION -> LocalBuzzIcons.ExploreFilled
    NotificationTypes.BUZZ_REPLY, NotificationTypes.BUZZ_REACTION -> LocalBuzzIcons.BuzzFilled
    NotificationTypes.BUSINESS_VERIFICATION, NotificationTypes.BUSINESS_POST_EXPIRING -> LocalBuzzIcons.Business
    NotificationTypes.TRIP_REMINDER -> LocalBuzzIcons.TripsFilled
    NotificationTypes.DATA_EXPORT_READY, NotificationTypes.ACCOUNT_DELETION_UPDATE -> LocalBuzzIcons.AccountFilled
    else -> LocalBuzzIcons.Notification
}

@Composable
fun NotificationRow(
    notification: AppNotification,
    isRead: Boolean,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onDismiss: () -> Unit,
    onViewDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onOpen),
        color = if (isRead) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space12),
            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(LocalBuzzDimens.iconSizeLarge)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = iconForNotificationType(notification.type),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(LocalBuzzDimens.iconSizeMedium),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                Text(
                    text = notification.title,
                    style = if (isRead) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                notification.body?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = NotificationTimeFormatter.format(notification.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!isRead) {
                Icon(
                    imageVector = Icons.Filled.Circle,
                    contentDescription = "Unread",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(LocalBuzzDimens.space12),
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(imageVector = LocalBuzzIcons.OverflowMenu, contentDescription = "Notification actions")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("View details") },
                        onClick = {
                            menuExpanded = false
                            onViewDetails()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isRead) "Mark as unread" else "Mark as read") },
                        onClick = {
                            menuExpanded = false
                            if (isRead) onMarkUnread() else onMarkRead()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Dismiss") },
                        onClick = {
                            menuExpanded = false
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}
