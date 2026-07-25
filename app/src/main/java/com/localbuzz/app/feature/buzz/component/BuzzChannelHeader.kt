package com.localbuzz.app.feature.buzz.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.feature.buzz.ConnectionState

/** Channel name, approximate location, guidelines entry, slow-mode + connection state (APP_SPEC.md §4.3). */
@Composable
fun BuzzChannelHeader(
    channel: BuzzChannel,
    connection: ConnectionState,
    onOpenGuidelines: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            ConnectionDot(connection)
            Text(
                text = channel.locationLabel ?: listOfNotNull(channel.city, channel.state).joinToString(", ").ifBlank { channel.name },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (channel.slowModeSeconds > 0) {
                Icon(
                    imageVector = LocalBuzzIcons.BrandMark,
                    contentDescription = "Slow mode: 1 message per ${channel.slowModeSeconds}s",
                    modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall),
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        IconButton(onClick = onOpenGuidelines) {
            Icon(imageVector = Icons.Filled.HelpOutline, contentDescription = "Community guidelines")
        }
    }
}

@Composable
private fun ConnectionDot(connection: ConnectionState) {
    val (color, description) = when (connection) {
        ConnectionState.ONLINE -> MaterialTheme.colorScheme.primary to "Connected"
        ConnectionState.OFFLINE -> MaterialTheme.colorScheme.error to "Offline"
        ConnectionState.RECONNECTING -> MaterialTheme.colorScheme.tertiary to "Reconnecting"
    }
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = description },
    )
}
