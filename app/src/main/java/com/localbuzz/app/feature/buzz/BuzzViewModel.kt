package com.localbuzz.app.feature.buzz

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.data.datasource.buzz.BuzzModeratorStatusDataSource
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.model.summarize
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.usecase.buzz.ObserveVisibleBuzzMessagesUseCase
import com.localbuzz.app.domain.usecase.buzz.ResolveNearestBuzzChannelUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class BuzzViewModel @Inject constructor(
    private val entitlementRepository: EntitlementRepository,
    private val buzzRepository: BuzzRepository,
    private val blockRepository: BlockRepository,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val resolveNearestBuzzChannelUseCase: ResolveNearestBuzzChannelUseCase,
    private val observeVisibleBuzzMessagesUseCase: ObserveVisibleBuzzMessagesUseCase,
    private val moderatorStatusDataSource: BuzzModeratorStatusDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow<BuzzUiState>(BuzzUiState.EntitlementLoading)
    val uiState: StateFlow<BuzzUiState> = _uiState.asStateFlow()

    private val _effects = Channel<BuzzUiEffect>(Channel.BUFFERED)
    val effects: Flow<BuzzUiEffect> = _effects.receiveAsFlow()

    private var messagesJob: Job? = null
    private var slowModeTickerJob: Job? = null
    private var channelLoadStarted = false

    init {
        viewModelScope.launch {
            entitlementRepository.entitlementStatus.collect { status ->
                if (status.isProActive) {
                    if (!channelLoadStarted) {
                        channelLoadStarted = true
                        loadChannel()
                    }
                } else {
                    channelLoadStarted = false
                    messagesJob?.cancel()
                    slowModeTickerJob?.cancel()
                    _uiState.value = BuzzUiState.SubscriptionRequired()
                }
            }
        }
    }

    fun onAction(action: BuzzUiAction) {
        when (action) {
            BuzzUiAction.DismissGuidelines -> updateContent { it.copy(isGuidelinesBannerDismissed = true) }
            BuzzUiAction.RetryLoadChannel -> loadChannel()
            BuzzUiAction.RestoreAccess -> restoreAccess()
            BuzzUiAction.OpenSubscription -> emitEffect(BuzzUiEffect.NavigateToSubscription)

            is BuzzUiAction.ComposerTextChanged ->
                updateContent { it.copy(composerText = action.text.take(BuzzMessage.MAX_TEXT_LENGTH)) }
            BuzzUiAction.AttachImageRequested -> emitEffect(BuzzUiEffect.LaunchPhotoPicker)
            is BuzzUiAction.ImageSelected -> updateContent { it.copy(pendingImageUri = action.uri) }
            BuzzUiAction.ClearAttachedImage -> updateContent { it.copy(pendingImageUri = null) }
            BuzzUiAction.SendMessage -> sendOrEdit()

            is BuzzUiAction.ReplyToMessage -> updateContent { it.copy(replyTarget = action.message, editingMessageId = null) }
            BuzzUiAction.CancelReply -> updateContent { it.copy(replyTarget = null) }
            is BuzzUiAction.OpenThread -> (_uiState.value as? BuzzUiState.Content)?.channel?.id?.let { channelId ->
                emitEffect(BuzzUiEffect.NavigateToThread(channelId, action.messageId))
            }

            is BuzzUiAction.StartEdit ->
                updateContent { it.copy(editingMessageId = action.message.id, composerText = action.message.text.orEmpty(), replyTarget = null) }
            BuzzUiAction.CancelEdit -> updateContent { it.copy(editingMessageId = null, composerText = "") }
            is BuzzUiAction.ConfirmEdit -> {
                updateContent { it.copy(composerText = action.newText) }
                sendOrEdit()
            }

            is BuzzUiAction.DeleteMessage -> deleteMessage(action.messageId)
            is BuzzUiAction.CopyMessage -> emitEffect(BuzzUiEffect.CopiedToClipboard)
            is BuzzUiAction.ReportMessage -> (_uiState.value as? BuzzUiState.Content)?.channel?.id?.let { channelId ->
                emitEffect(BuzzUiEffect.NavigateToReport(channelId, action.messageId))
            }
            is BuzzUiAction.BlockAuthor -> blockAuthor(action.uid)

            is BuzzUiAction.ToggleReaction -> toggleReaction(action.messageId, action.emoji)

            BuzzUiAction.LoadOlderMessages -> loadOlderMessages()
            BuzzUiAction.JumpToLatest -> updateContent { it.copy(newMessageIndicatorVisible = false) }

            is BuzzUiAction.ModeratorHide -> setModerationStatus(action.messageId, ModerationStatus.HIDDEN)
            is BuzzUiAction.ModeratorRemove -> setModerationStatus(action.messageId, ModerationStatus.REMOVED)
            is BuzzUiAction.ModeratorRestore -> setModerationStatus(action.messageId, ModerationStatus.APPROVED)
            is BuzzUiAction.ModeratorEscalate -> addModerationLabel(action.messageId, "escalated")
            is BuzzUiAction.ModeratorRecommendSuspension -> addModerationLabel(action.messageId, "suspend_recommended")
        }
    }

    private fun restoreAccess() {
        viewModelScope.launch {
            updateSubscriptionRequired { it.copy(isRestoring = true, errorMessage = null) }
            entitlementRepository.refresh()
            val stillNotPro = !entitlementRepository.entitlementStatus.first().isProActive
            if (stillNotPro) {
                updateSubscriptionRequired {
                    it.copy(isRestoring = false, errorMessage = "No active LocalBuzz Pro subscription found for this account.")
                }
            }
            // If Pro is now active, the entitlementStatus collector in init{} transitions us out of this state.
        }
    }

    private fun loadChannel() {
        _uiState.value = BuzzUiState.ChannelLoading
        viewModelScope.launch {
            val uid = authRepository.currentUser()?.uid
            if (uid == null) {
                _uiState.value = BuzzUiState.ChannelError("Sign in to join The Buzz.")
                return@launch
            }
            val homeGeo = (userRepository.getPrivateProfile(uid) as? DomainResult.Success)?.value?.homeGeo
            if (homeGeo == null) {
                _uiState.value = BuzzUiState.NoChannelNearby
                return@launch
            }
            when (val result = resolveNearestBuzzChannelUseCase(homeGeo)) {
                is DomainResult.Success -> startObservingChannel(result.value.id, result.value, uid)
                is DomainResult.Failure -> _uiState.value = when (result.error) {
                    DomainError.NotFound -> BuzzUiState.NoChannelNearby
                    else -> BuzzUiState.ChannelError(errorMessage(result.error))
                }
            }
        }
    }

    private fun startObservingChannel(channelId: String, channel: com.localbuzz.app.domain.model.BuzzChannel, uid: String) {
        _uiState.value = BuzzUiState.Content(
            channel = channel,
            myUid = uid,
            isModerator = false,
            messages = emptyList(),
            authorProfiles = emptyMap(),
            isGuidelinesBannerDismissed = false,
            connection = ConnectionState.ONLINE,
            isLoadingOlderMessages = false,
            hasMoreOlderMessages = true,
            newMessageIndicatorVisible = false,
            composerText = "",
            isSending = false,
            pendingImageUri = null,
            isUploadingImage = false,
            editingMessageId = null,
            replyTarget = null,
            slowModeRemainingSeconds = 0,
            pendingModerationMessageIds = emptySet(),
            lastRejection = null,
        )

        viewModelScope.launch {
            val isModerator = moderatorStatusDataSource.isModerator()
            updateContent { it.copy(isModerator = isModerator) }
        }

        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            observeVisibleBuzzMessagesUseCase(channelId, uid).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        updateContent { current ->
                            current.copy(
                                messages = result.value.messages,
                                connection = if (result.value.isFromCache) ConnectionState.OFFLINE else ConnectionState.ONLINE,
                            )
                        }
                        restartSlowModeTicker()
                        loadMissingAuthorProfiles(result.value.messages.map { it.authorUid }.distinct())
                    }
                    is DomainResult.Failure -> if (result.error == DomainError.Offline) {
                        updateContent { it.copy(connection = ConnectionState.OFFLINE) }
                    }
                    // Otherwise: keep the last-known message list rather than blanking the screen on a transient error.
                }
            }
        }
    }

    /** One-shot lookups against the already-public `publicProfiles/{uid}` collection (Buzz messages never
     * carry a denormalized author snapshot) — only for uids not already cached, never re-fetched. */
    private fun loadMissingAuthorProfiles(authorUids: List<String>) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val missing = authorUids.filterNot { it in content.authorProfiles }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            missing.forEach { uid ->
                val result = publicProfileRepository.getPublicProfile(uid)
                if (result is DomainResult.Success) {
                    updateContent { it.copy(authorProfiles = it.authorProfiles + (uid to result.value)) }
                }
            }
        }
    }

    private fun restartSlowModeTicker() {
        slowModeTickerJob?.cancel()
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val uid = content.myUid
        if (content.isModerator || content.channel.slowModeSeconds <= 0 || uid == null) {
            updateContent { it.copy(slowModeRemainingSeconds = 0) }
            return
        }
        // Client-computed only — see BUZZ.md §3 for why server enforcement needs a rule change out of this chunk's ownership.
        val lastOwnMessageAt = content.messages.lastOrNull { it.authorUid == uid && it.deletedAt == null }?.createdAt
        if (lastOwnMessageAt == null) {
            updateContent { it.copy(slowModeRemainingSeconds = 0) }
            return
        }
        slowModeTickerJob = viewModelScope.launch {
            while (isActive) {
                val elapsedSeconds = Duration.between(lastOwnMessageAt, Instant.now()).seconds
                val remaining = (content.channel.slowModeSeconds - elapsedSeconds).coerceAtLeast(0)
                updateContent { it.copy(slowModeRemainingSeconds = remaining.toInt()) }
                if (remaining <= 0) break
                delay(1_000)
            }
        }
    }

    private fun sendOrEdit() {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val uid = content.myUid ?: return
        val editingId = content.editingMessageId

        if (editingId != null) {
            if (content.composerText.isBlank()) return
            viewModelScope.launch {
                updateContent { it.copy(isSending = true) }
                when (buzzRepository.editMessage(content.channel.id, editingId, content.composerText.trim())) {
                    is DomainResult.Success -> updateContent { it.copy(isSending = false, editingMessageId = null, composerText = "") }
                    is DomainResult.Failure -> {
                        updateContent { it.copy(isSending = false) }
                        emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't save your edit. Try again."))
                    }
                }
            }
            return
        }

        if (!content.canSend) return
        viewModelScope.launch {
            updateContent { it.copy(isSending = true, isUploadingImage = it.pendingImageUri != null) }
            val result = buzzRepository.sendMessageWithOptionalImage(
                channelId = content.channel.id,
                authorUid = uid,
                text = content.composerText.trim().ifBlank { null },
                localImageUri = content.pendingImageUri?.toUri(),
                replyToMessageId = content.replyTarget?.id,
            )
            when (result) {
                is DomainResult.Success -> {
                    val messageId = result.value
                    updateContent {
                        it.copy(
                            isSending = false,
                            isUploadingImage = false,
                            composerText = "",
                            pendingImageUri = null,
                            replyTarget = null,
                            pendingModerationMessageIds = it.pendingModerationMessageIds + messageId,
                        )
                    }
                    requestModerationCheck(content.channel.id, messageId)
                }
                is DomainResult.Failure -> {
                    updateContent { it.copy(isSending = false, isUploadingImage = false) }
                    emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't send your message. Try again."))
                }
            }
        }
    }

    private fun requestModerationCheck(channelId: String, messageId: String) {
        viewModelScope.launch {
            val result = buzzRepository.requestModerationCheck(channelId, messageId)
            updateContent { it.copy(pendingModerationMessageIds = it.pendingModerationMessageIds - messageId) }
            if (result is DomainResult.Success && result.value.status == ModerationStatus.HIDDEN) {
                val reason = result.value.rejectionReason ?: "This message was hidden by automated moderation."
                updateContent { it.copy(lastRejection = BuzzRejectionNotice(messageId, reason)) }
                emitEffect(BuzzUiEffect.ShowSnackbar(reason))
            }
            // Failure (e.g. BackendUnavailable — expected in this environment, see BUZZ.md §4) is silently
            // non-fatal: the message stays visible/approved, matching every other unconfigured-backend call
            // site in this codebase (EngagementRepositoryImpl's doc comment).
        }
    }

    private fun deleteMessage(messageId: String) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        viewModelScope.launch {
            when (buzzRepository.softDeleteMessage(content.channel.id, messageId)) {
                is DomainResult.Success -> Unit
                is DomainResult.Failure -> emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't delete that message. Try again."))
            }
        }
    }

    private fun blockAuthor(uid: String) {
        val myUid = (_uiState.value as? BuzzUiState.Content)?.myUid ?: return
        viewModelScope.launch {
            when (blockRepository.blockUser(myUid, uid)) {
                is DomainResult.Success -> emitEffect(BuzzUiEffect.ShowSnackbar("Blocked. You won't see their messages anymore."))
                is DomainResult.Failure -> emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't block that user. Try again."))
            }
        }
    }

    private fun toggleReaction(messageId: String, emoji: BuzzReactionEmoji) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val uid = content.myUid ?: return
        viewModelScope.launch {
            // Whether this removes or overwrites the caller's existing reaction is decided by the UI layer,
            // which already observes this message's live reactions (BuzzScreen's per-item reactionsFlow).
            val result = buzzRepository.setReaction(content.channel.id, messageId, uid, emoji)
            // Not yet permitted by firestore.rules (BUZZ.md §2) — expected to fail today; surfaced quietly,
            // not as an alarming error, since this is a known pending-integration limitation.
            if (result is DomainResult.Failure && result.error != DomainError.PermissionDenied) {
                emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't react to that message right now."))
            }
        }
    }

    fun removeReaction(messageId: String) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val uid = content.myUid ?: return
        viewModelScope.launch { buzzRepository.removeReaction(content.channel.id, messageId, uid) }
    }

    fun reactionsFlow(messageId: String) = (_uiState.value as? BuzzUiState.Content)?.let { content ->
        buzzRepository.observeReactions(content.channel.id, messageId)
            .map { result -> (result as? DomainResult.Success)?.value.orEmpty().summarize(content.myUid) }
    }

    private fun loadOlderMessages() {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        val oldest = content.messages.firstOrNull()?.createdAt ?: return
        if (content.isLoadingOlderMessages || !content.hasMoreOlderMessages) return
        viewModelScope.launch {
            updateContent { it.copy(isLoadingOlderMessages = true) }
            when (val result = buzzRepository.getOlderMessages(content.channel.id, oldest)) {
                is DomainResult.Success -> updateContent {
                    it.copy(
                        isLoadingOlderMessages = false,
                        hasMoreOlderMessages = result.value.isNotEmpty(),
                        messages = result.value + it.messages,
                    )
                }
                is DomainResult.Failure -> updateContent { it.copy(isLoadingOlderMessages = false) }
            }
        }
    }

    private fun setModerationStatus(messageId: String, status: ModerationStatus) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        if (!content.isModerator) return
        viewModelScope.launch {
            when (buzzRepository.setModerationStatus(content.channel.id, messageId, status)) {
                is DomainResult.Success -> Unit
                is DomainResult.Failure -> emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't update that message."))
            }
        }
    }

    private fun addModerationLabel(messageId: String, label: String) {
        val content = _uiState.value as? BuzzUiState.Content ?: return
        if (!content.isModerator) return
        viewModelScope.launch {
            when (buzzRepository.addModerationLabel(content.channel.id, messageId, label)) {
                is DomainResult.Success -> emitEffect(BuzzUiEffect.ShowSnackbar("Flagged for admin review."))
                is DomainResult.Failure -> emitEffect(BuzzUiEffect.ShowSnackbar("Couldn't flag that message."))
            }
        }
    }

    private fun emitEffect(effect: BuzzUiEffect) {
        _effects.trySend(effect)
    }

    private inline fun updateContent(transform: (BuzzUiState.Content) -> BuzzUiState.Content) {
        val current = _uiState.value
        if (current is BuzzUiState.Content) _uiState.value = transform(current)
    }

    private inline fun updateSubscriptionRequired(transform: (BuzzUiState.SubscriptionRequired) -> BuzzUiState.SubscriptionRequired) {
        val current = _uiState.value
        if (current is BuzzUiState.SubscriptionRequired) _uiState.value = transform(current)
    }

    private fun errorMessage(error: DomainError): String = when (error) {
        DomainError.Offline -> "You're offline. Connect to load The Buzz."
        DomainError.BackendUnavailable -> "The Buzz isn't available right now."
        else -> "Couldn't load The Buzz. Try again."
    }
}
