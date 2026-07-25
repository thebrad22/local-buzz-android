package com.localbuzz.app.feature.buzz

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.feature.buzz.component.BuzzChannelHeader
import com.localbuzz.app.feature.buzz.component.BuzzComposer
import com.localbuzz.app.feature.buzz.component.BuzzMessageBubble
import kotlinx.coroutines.launch

@Composable
fun BuzzRoute(
    onNavigateToSubscription: () -> Unit,
    onOpenThread: (channelId: String, messageId: String) -> Unit,
    onOpenReport: (channelId: String, messageId: String) -> Unit,
    onOpenGuidelines: () -> Unit,
    viewModel: BuzzViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onAction(BuzzUiAction.ImageSelected(uri?.toString()))
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                BuzzUiEffect.NavigateToSubscription -> onNavigateToSubscription()
                is BuzzUiEffect.NavigateToThread -> onOpenThread(effect.channelId, effect.messageId)
                is BuzzUiEffect.NavigateToReport -> onOpenReport(effect.channelId, effect.messageId)
                is BuzzUiEffect.ShowSnackbar -> scope.launch { snackbarHostState.showSnackbar(effect.message) }
                BuzzUiEffect.CopiedToClipboard -> scope.launch { snackbarHostState.showSnackbar("Copied") }
                BuzzUiEffect.LaunchPhotoPicker ->
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
    }

    BuzzScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        snackbarHostState = snackbarHostState,
        reactionsFlow = viewModel::reactionsFlow,
        onCopyToClipboard = { text -> clipboardManager.setText(AnnotatedString(text)) },
        onOpenGuidelines = onOpenGuidelines,
    )
}

@Composable
private fun BuzzScreen(
    uiState: BuzzUiState,
    onAction: (BuzzUiAction) -> Unit,
    snackbarHostState: SnackbarHostState,
    reactionsFlow: (String) -> kotlinx.coroutines.flow.Flow<List<com.localbuzz.app.domain.model.BuzzReactionSummary>>?,
    onCopyToClipboard: (String) -> Unit,
    onOpenGuidelines: () -> Unit,
) {
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (uiState) {
                BuzzUiState.EntitlementLoading -> LoadingScreen(modifier = Modifier.fillMaxSize(), message = "Loading The Buzz…")
                is BuzzUiState.SubscriptionRequired -> BuzzSubscriptionGate(uiState, onAction)
                BuzzUiState.ChannelLoading -> LoadingScreen(modifier = Modifier.fillMaxSize(), message = "Finding your local channel…")
                BuzzUiState.NoChannelNearby -> EmptyState(
                    title = "No LocalBuzz channel near you yet",
                    description = "We haven't opened a Buzz channel in your area yet. Check back soon.",
                    icon = LocalBuzzIcons.BuzzOutlined,
                    modifier = Modifier.fillMaxSize(),
                )
                is BuzzUiState.ChannelError -> ErrorState(
                    message = uiState.message,
                    onRetry = { onAction(BuzzUiAction.RetryLoadChannel) },
                    modifier = Modifier.fillMaxSize(),
                )
                is BuzzUiState.Content -> BuzzChannelContent(uiState, onAction, reactionsFlow, onCopyToClipboard, onOpenGuidelines)
            }
        }
    }
}

@Composable
private fun BuzzSubscriptionGate(state: BuzzUiState.SubscriptionRequired, onAction: (BuzzUiAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space24),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Filled.WorkspacePremium,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(bottom = LocalBuzzDimens.space16),
        )
        AssistChip(onClick = {}, label = { Text("LocalBuzz Pro") })
        Text(
            text = "Join the conversation with LocalBuzz Pro",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = LocalBuzzDimens.space12, bottom = LocalBuzzDimens.space8),
        )
        Text(
            text = "The Buzz is real-time, local community chat — replies, reactions, and channel " +
                "access are part of LocalBuzz Pro.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier.padding(top = LocalBuzzDimens.space24),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            PrimaryButton(text = "View Pro Plans", onClick = { onAction(BuzzUiAction.OpenSubscription) })
            TextButton(onClick = { onAction(BuzzUiAction.RestoreAccess) }, enabled = !state.isRestoring) {
                if (state.isRestoring) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = LocalBuzzDimens.space8).size(LocalBuzzDimens.iconSizeSmall))
                }
                Text("Restore access")
            }
        }
        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = LocalBuzzDimens.space12),
            )
        }
    }
}

@Composable
private fun BuzzChannelContent(
    state: BuzzUiState.Content,
    onAction: (BuzzUiAction) -> Unit,
    reactionsFlow: (String) -> kotlinx.coroutines.flow.Flow<List<com.localbuzz.app.domain.model.BuzzReactionSummary>>?,
    onCopyToClipboard: (String) -> Unit,
    onOpenGuidelines: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState, state.hasMoreOlderMessages) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex }
            .collect { index -> if (index <= 2) onAction(BuzzUiAction.LoadOlderMessages) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BuzzChannelHeader(
            channel = state.channel,
            connection = state.connection,
            onOpenGuidelines = onOpenGuidelines,
        )

        if (!state.isGuidelinesBannerDismissed) {
            Card(shape = LocalBuzzShapes.medium, modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16)) {
                Row(
                    modifier = Modifier.padding(LocalBuzzDimens.space12),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Be kind and keep it local. Read the full community guidelines before posting.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onAction(BuzzUiAction.DismissGuidelines) }) { Text("Got it") }
                }
            }
        }

        when (state.connection) {
            ConnectionState.OFFLINE -> OfflineBanner(message = "You're offline — messages will send when reconnected", modifier = Modifier.fillMaxWidth())
            ConnectionState.RECONNECTING -> OfflineBanner(message = "Reconnecting…", modifier = Modifier.fillMaxWidth())
            ConnectionState.ONLINE -> Unit
        }

        if (state.messages.isEmpty()) {
            EmptyState(
                title = "The conversation starts here",
                description = "Be the first to say hello in your local Buzz channel.",
                icon = LocalBuzzIcons.BuzzOutlined,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.isLoadingOlderMessages) {
                    item { CircularProgressIndicator(modifier = Modifier.padding(LocalBuzzDimens.space16)) }
                }
                items(state.messages, key = { it.id }) { message ->
                    BuzzMessageBubble(
                        message = message,
                        authorProfile = state.authorProfiles[message.authorUid],
                        isOwnMessage = message.authorUid == state.myUid,
                        isEditable = isWithinEditWindow(message),
                        isModerator = state.isModerator,
                        isPendingModeration = message.id in state.pendingModerationMessageIds,
                        reactionsFlow = reactionsFlow(message.id) ?: kotlinx.coroutines.flow.flowOf(emptyList()),
                        myUid = state.myUid,
                        onReply = { onAction(BuzzUiAction.ReplyToMessage(message)) },
                        onOpenThread = { onAction(BuzzUiAction.OpenThread(message.id)) },
                        onEdit = { onAction(BuzzUiAction.StartEdit(message)) },
                        onDelete = { onAction(BuzzUiAction.DeleteMessage(message.id)) },
                        onCopy = { text -> onCopyToClipboard(text); onAction(BuzzUiAction.CopyMessage(text)) },
                        onReport = { onAction(BuzzUiAction.ReportMessage(message.id)) },
                        onBlockAuthor = { onAction(BuzzUiAction.BlockAuthor(message.authorUid)) },
                        onToggleReaction = { emoji -> onAction(BuzzUiAction.ToggleReaction(message.id, emoji)) },
                        onModeratorHide = { onAction(BuzzUiAction.ModeratorHide(message.id)) },
                        onModeratorRemove = { onAction(BuzzUiAction.ModeratorRemove(message.id)) },
                        onModeratorRestore = { onAction(BuzzUiAction.ModeratorRestore(message.id)) },
                        onModeratorEscalate = { onAction(BuzzUiAction.ModeratorEscalate(message.id)) },
                        onModeratorRecommendSuspension = { onAction(BuzzUiAction.ModeratorRecommendSuspension(message.id)) },
                    )
                }
            }
        }

        if (state.replyTarget != null) {
            BuzzReplyPreview(state.replyTarget, onCancel = { onAction(BuzzUiAction.CancelReply) })
        }

        BuzzComposer(
            text = state.composerText,
            onTextChanged = { onAction(BuzzUiAction.ComposerTextChanged(it)) },
            pendingImageUri = state.pendingImageUri,
            isUploadingImage = state.isUploadingImage,
            onAttachImage = { onAction(BuzzUiAction.AttachImageRequested) },
            onClearImage = { onAction(BuzzUiAction.ClearAttachedImage) },
            isSending = state.isSending,
            canSend = state.canSend,
            slowModeRemainingSeconds = state.slowModeRemainingSeconds,
            isEditing = state.editingMessageId != null,
            onCancelEdit = { onAction(BuzzUiAction.CancelEdit) },
            onSend = { onAction(BuzzUiAction.SendMessage) },
        )
    }
}

@Composable
private fun BuzzReplyPreview(message: BuzzMessage, onCancel: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            text = "Replying to: ${message.text?.take(60).orEmpty()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

private fun isWithinEditWindow(message: BuzzMessage): Boolean {
    val createdAt = message.createdAt ?: return false
    return java.time.Duration.between(createdAt, java.time.Instant.now()).toMinutes() < BuzzMessage.EDIT_WINDOW_MINUTES
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun BuzzSubscriptionGatePreview() {
    LocalBuzzTheme {
        BuzzSubscriptionGate(state = BuzzUiState.SubscriptionRequired(), onAction = {})
    }
}
