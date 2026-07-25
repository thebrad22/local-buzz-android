package com.localbuzz.app.feature.buzz.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.BuzzReactionSummary
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.model.PublicProfile
import kotlinx.coroutines.flow.Flow

private val APPROVED_REACTION_EMOJIS = BuzzReactionEmoji.entries

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BuzzMessageBubble(
    message: BuzzMessage,
    authorProfile: PublicProfile?,
    isOwnMessage: Boolean,
    isEditable: Boolean,
    isModerator: Boolean,
    isPendingModeration: Boolean,
    reactionsFlow: Flow<List<BuzzReactionSummary>>,
    myUid: String?,
    onReply: () -> Unit,
    onOpenThread: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopy: (String) -> Unit,
    onReport: () -> Unit,
    onBlockAuthor: () -> Unit,
    onToggleReaction: (BuzzReactionEmoji) -> Unit,
    onModeratorHide: () -> Unit,
    onModeratorRemove: () -> Unit,
    onModeratorRestore: () -> Unit,
    onModeratorEscalate: () -> Unit,
    onModeratorRecommendSuspension: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var reactionPickerExpanded by remember { mutableStateOf(false) }
    val reactions by reactionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val isDeleted = message.deletedAt != null
    val isHiddenOrRemoved = message.moderationStatus == ModerationStatus.HIDDEN || message.moderationStatus == ModerationStatus.REMOVED

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = { menuExpanded = true })
            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            AuthorAvatar(authorProfile)
            Text(
                text = authorProfile?.displayName ?: "LocalBuzz member",
                style = MaterialTheme.typography.labelLarge,
            )
            if (authorProfile?.supporterBadge == true) {
                Icon(
                    imageVector = LocalBuzzIcons.Verified,
                    contentDescription = "LocalBuzz Pro supporter",
                    modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall),
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "Message actions")
            }
            BuzzMessageMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                isOwnMessage = isOwnMessage,
                isEditable = isEditable,
                isDeleted = isDeleted,
                isModerator = isModerator,
                isHiddenOrRemoved = isHiddenOrRemoved,
                onReply = onReply,
                onEdit = onEdit,
                onDelete = onDelete,
                onCopy = { onCopy(message.text.orEmpty()) },
                onReport = onReport,
                onBlockAuthor = onBlockAuthor,
                onOpenThread = onOpenThread,
                onModeratorHide = onModeratorHide,
                onModeratorRemove = onModeratorRemove,
                onModeratorRestore = onModeratorRestore,
                onModeratorEscalate = onModeratorEscalate,
                onModeratorRecommendSuspension = onModeratorRecommendSuspension,
            )
        }

        if (message.replyToMessageId != null) {
            Text(
                text = "Replying in thread",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = LocalBuzzDimens.space32).clickable(onClick = onOpenThread),
            )
        }

        when {
            isDeleted -> Text(
                text = "Message deleted",
                style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.None),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = LocalBuzzDimens.space32),
            )
            isHiddenOrRemoved && !isOwnMessage -> Text(
                text = "This message was removed for violating community guidelines.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = LocalBuzzDimens.space32),
            )
            else -> Column(modifier = Modifier.padding(start = LocalBuzzDimens.space32)) {
                if (isHiddenOrRemoved && isOwnMessage) {
                    AssistChip(onClick = {}, label = { Text("Hidden by moderation") }, leadingIcon = {
                        Icon(imageVector = Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(LocalBuzzDimens.iconSizeSmall))
                    })
                }
                if (!message.text.isNullOrBlank()) {
                    Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                }
                if (message.imageUrl != null) {
                    Surface(shape = LocalBuzzShapes.medium, modifier = Modifier.padding(top = LocalBuzzDimens.space8)) {
                        SubcomposeAsyncImage(
                            model = message.imageUrl,
                            contentDescription = "Attached image",
                            modifier = Modifier.size(200.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                    Text(
                        text = formatTimestamp(message),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (message.editedAt != null) {
                        Text(
                            text = "· edited",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isPendingModeration) {
                        Text(
                            text = "· Reviewing…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
        }

        if (!isDeleted) {
            BuzzReactionBar(
                reactions = reactions,
                myUid = myUid,
                reactionPickerExpanded = reactionPickerExpanded,
                onOpenPicker = { reactionPickerExpanded = true },
                onDismissPicker = { reactionPickerExpanded = false },
                onToggleReaction = onToggleReaction,
                modifier = Modifier.padding(start = LocalBuzzDimens.space32, top = LocalBuzzDimens.space4),
            )
        }
    }
}

@Composable
private fun AuthorAvatar(profile: PublicProfile?) {
    val photoUrl = profile?.photoUrl
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (photoUrl.isNullOrBlank()) {
            Text(
                text = profile?.displayName?.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            SubcomposeAsyncImage(model = photoUrl, contentDescription = null, modifier = Modifier.size(28.dp).clip(CircleShape))
        }
    }
}

@Composable
private fun BuzzReactionBar(
    reactions: List<BuzzReactionSummary>,
    myUid: String?,
    reactionPickerExpanded: Boolean,
    onOpenPicker: () -> Unit,
    onDismissPicker: () -> Unit,
    onToggleReaction: (BuzzReactionEmoji) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
            items(reactions) { summary ->
                AssistChip(
                    onClick = { onToggleReaction(summary.emoji) },
                    label = { Text("${summary.emoji.emoji} ${summary.count}") },
                )
            }
            item {
                IconButton(onClick = onOpenPicker) {
                    Text(text = "+", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        DropdownMenu(expanded = reactionPickerExpanded, onDismissRequest = onDismissPicker) {
            APPROVED_REACTION_EMOJIS.forEach { emoji ->
                DropdownMenuItem(
                    text = { Text(emoji.emoji) },
                    onClick = { onToggleReaction(emoji); onDismissPicker() },
                )
            }
        }
    }
}

@Composable
private fun BuzzMessageMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isOwnMessage: Boolean,
    isEditable: Boolean,
    isDeleted: Boolean,
    isModerator: Boolean,
    isHiddenOrRemoved: Boolean,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onReport: () -> Unit,
    onBlockAuthor: () -> Unit,
    onOpenThread: () -> Unit,
    onModeratorHide: () -> Unit,
    onModeratorRemove: () -> Unit,
    onModeratorRestore: () -> Unit,
    onModeratorEscalate: () -> Unit,
    onModeratorRecommendSuspension: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        fun action(block: () -> Unit): () -> Unit = { block(); onDismiss() }

        if (!isDeleted) {
            DropdownMenuItem(text = { Text("Reply") }, leadingIcon = { Icon(Icons.Filled.Reply, null) }, onClick = action(onReply))
            DropdownMenuItem(text = { Text("View thread") }, onClick = action(onOpenThread))
            DropdownMenuItem(text = { Text("Copy") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = action(onCopy))
        }
        if (isOwnMessage && !isDeleted) {
            if (isEditable) {
                DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = action(onEdit))
            }
            DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = action(onDelete))
        }
        if (!isOwnMessage && !isDeleted) {
            DropdownMenuItem(text = { Text("Report") }, leadingIcon = { Icon(Icons.Filled.Flag, null) }, onClick = action(onReport))
            DropdownMenuItem(text = { Text("Block user") }, leadingIcon = { Icon(Icons.Filled.Block, null) }, onClick = action(onBlockAuthor))
        }
        if (isModerator && !isDeleted) {
            if (isHiddenOrRemoved) {
                DropdownMenuItem(text = { Text("Restore (moderator)") }, leadingIcon = { Icon(Icons.Filled.Restore, null) }, onClick = action(onModeratorRestore))
            } else {
                DropdownMenuItem(text = { Text("Hide (moderator)") }, leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) }, onClick = action(onModeratorHide))
                DropdownMenuItem(text = { Text("Remove (moderator)") }, leadingIcon = { Icon(Icons.Filled.Gavel, null) }, onClick = action(onModeratorRemove))
            }
            DropdownMenuItem(text = { Text("Escalate") }, onClick = action(onModeratorEscalate))
            DropdownMenuItem(text = { Text("Recommend suspension") }, onClick = action(onModeratorRecommendSuspension))
        }
    }
}

private fun formatTimestamp(message: BuzzMessage): String {
    val createdAt = message.createdAt ?: return ""
    val formatter = java.time.format.DateTimeFormatter.ofPattern("h:mm a").withZone(java.time.ZoneId.systemDefault())
    return formatter.format(createdAt)
}
