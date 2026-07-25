package com.localbuzz.app.feature.buzz

import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.PublicProfile

/**
 * Top-level states the brief asks for (entitlement loading, subscription
 * required, channel loading, channel content, error) are genuinely
 * mutually exclusive, so they're sealed variants. The remaining ones the
 * brief lists — paging, sending, editing, replying, moderation pending,
 * offline, reconnecting — are NOT mutually exclusive with each other or
 * with "channel content" (a user can be mid-reply while offline while an
 * older page loads); modeling them as separate top-level states would
 * force picking one arbitrarily. They're immutable fields on
 * [BuzzUiState.Content] instead, the same shape `HomeUiState` uses for its
 * own orthogonal concerns (PROJECT_STATE.md's Chunk 5 notes).
 */
sealed interface BuzzUiState {
    data object EntitlementLoading : BuzzUiState

    data class SubscriptionRequired(
        val isRestoring: Boolean = false,
        val errorMessage: String? = null,
    ) : BuzzUiState

    data object ChannelLoading : BuzzUiState

    /** Honest empty state — no `buzzChannels` doc within radius. Never a fabricated channel (BUZZ.md §1). */
    data object NoChannelNearby : BuzzUiState

    data class ChannelError(val message: String) : BuzzUiState

    data class Content(
        val channel: BuzzChannel,
        val myUid: String?,
        val isModerator: Boolean,
        val messages: List<BuzzMessage>,
        /** Looked up on demand per unique `authorUid` seen in [messages] — never a message-doc field (BUZZ.md). */
        val authorProfiles: Map<String, PublicProfile>,
        val isGuidelinesBannerDismissed: Boolean,
        val connection: ConnectionState,
        val isLoadingOlderMessages: Boolean,
        val hasMoreOlderMessages: Boolean,
        val newMessageIndicatorVisible: Boolean,
        val composerText: String,
        val isSending: Boolean,
        val pendingImageUri: String?,
        val isUploadingImage: Boolean,
        val editingMessageId: String?,
        val replyTarget: BuzzMessage?,
        val slowModeRemainingSeconds: Int,
        val pendingModerationMessageIds: Set<String>,
        val lastRejection: BuzzRejectionNotice?,
    ) : BuzzUiState {
        val canSend: Boolean
            get() = !isSending &&
                slowModeRemainingSeconds <= 0 &&
                (composerText.isNotBlank() || pendingImageUri != null) &&
                composerText.length <= BuzzMessage.MAX_TEXT_LENGTH
    }
}

enum class ConnectionState { ONLINE, OFFLINE, RECONNECTING }

data class BuzzRejectionNotice(val messageId: String, val reason: String)

/** One-time UI effects — never re-delivered on recomposition/rotation (matches Home's established one-shot-effect pattern). */
sealed interface BuzzUiEffect {
    data object LaunchPhotoPicker : BuzzUiEffect
    data object CopiedToClipboard : BuzzUiEffect
    data class ShowSnackbar(val message: String) : BuzzUiEffect
    data class NavigateToReport(val channelId: String, val messageId: String) : BuzzUiEffect
    data class NavigateToThread(val channelId: String, val messageId: String) : BuzzUiEffect
    data object NavigateToSubscription : BuzzUiEffect
}

sealed interface BuzzUiAction {
    data object DismissGuidelines : BuzzUiAction
    data object RetryLoadChannel : BuzzUiAction
    data object RestoreAccess : BuzzUiAction
    data object OpenSubscription : BuzzUiAction

    data class ComposerTextChanged(val text: String) : BuzzUiAction
    data object AttachImageRequested : BuzzUiAction
    data class ImageSelected(val uri: String?) : BuzzUiAction
    data object ClearAttachedImage : BuzzUiAction
    data object SendMessage : BuzzUiAction

    data class ReplyToMessage(val message: BuzzMessage) : BuzzUiAction
    data object CancelReply : BuzzUiAction
    data class OpenThread(val messageId: String) : BuzzUiAction

    data class StartEdit(val message: BuzzMessage) : BuzzUiAction
    data object CancelEdit : BuzzUiAction
    data class ConfirmEdit(val newText: String) : BuzzUiAction

    data class DeleteMessage(val messageId: String) : BuzzUiAction
    data class CopyMessage(val text: String) : BuzzUiAction
    data class ReportMessage(val messageId: String) : BuzzUiAction
    data class BlockAuthor(val uid: String) : BuzzUiAction

    data class ToggleReaction(val messageId: String, val emoji: com.localbuzz.app.domain.model.BuzzReactionEmoji) : BuzzUiAction

    data object LoadOlderMessages : BuzzUiAction
    data object JumpToLatest : BuzzUiAction

    data class ModeratorHide(val messageId: String) : BuzzUiAction
    data class ModeratorRemove(val messageId: String) : BuzzUiAction
    data class ModeratorRestore(val messageId: String) : BuzzUiAction
    data class ModeratorEscalate(val messageId: String) : BuzzUiAction
    data class ModeratorRecommendSuspension(val messageId: String) : BuzzUiAction
}
