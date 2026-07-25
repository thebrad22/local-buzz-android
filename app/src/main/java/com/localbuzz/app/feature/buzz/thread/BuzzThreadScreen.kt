package com.localbuzz.app.feature.buzz.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.BuzzMessage

@Composable
fun BuzzThreadRoute(onNavigateBack: () -> Unit, viewModel: BuzzThreadViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BuzzThreadScreen(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onReplyTextChanged = viewModel::onReplyTextChanged,
        onSend = viewModel::sendReply,
        onRetry = viewModel::retry,
    )
}

@Composable
private fun BuzzThreadScreen(
    uiState: BuzzThreadUiState,
    onNavigateBack: () -> Unit,
    onReplyTextChanged: (String) -> Unit,
    onSend: () -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(topBar = { LocalBuzzTopBar(title = "Thread", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading thread…")
            uiState.errorMessage != null -> ErrorState(message = uiState.errorMessage, onRetry = onRetry, modifier = Modifier.padding(padding))
            uiState.rootMessage == null -> EmptyState(title = "Message not found", description = "This message may have been deleted.", modifier = Modifier.padding(padding))
            else -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                ThreadRootMessage(uiState.rootMessage)
                Divider()
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (uiState.replies.isEmpty()) {
                        item {
                            Text(
                                text = "No replies yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(LocalBuzzDimens.space16),
                            )
                        }
                    }
                    items(uiState.replies, key = { it.id }) { reply -> ThreadReplyRow(reply, isOwn = reply.authorUid == uiState.myUid) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LocalBuzzTextField(
                        value = uiState.replyText,
                        onValueChange = onReplyTextChanged,
                        label = "Reply",
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isSending,
                    )
                    IconButton(onClick = onSend, enabled = uiState.canSend) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply")
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadRootMessage(message: BuzzMessage) {
    Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Text(
            text = if (message.deletedAt != null) "Message deleted" else message.text.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun ThreadReplyRow(message: BuzzMessage, isOwn: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
    ) {
        Spacer(Modifier.width(if (isOwn) LocalBuzzDimens.space32 else LocalBuzzDimens.space4))
        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            Text(
                text = if (message.deletedAt != null) "Message deleted" else message.text.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.moderationStatus.value == "hidden" || message.moderationStatus.value == "removed") {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
