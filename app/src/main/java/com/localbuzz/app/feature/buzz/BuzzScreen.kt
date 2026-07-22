package com.localbuzz.app.feature.buzz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzShapes
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun BuzzRoute(
    onNavigateToSubscription: () -> Unit,
    viewModel: BuzzViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BuzzScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateToSubscription = onNavigateToSubscription)
}

@Composable
private fun BuzzScreen(
    uiState: BuzzUiState,
    onAction: (BuzzUiAction) -> Unit,
    onNavigateToSubscription: () -> Unit,
) {
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = uiState.channelName,
                actions = {
                    if (uiState.isProActive) {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = "Pro supporter",
                            modifier = Modifier.padding(end = LocalBuzzDimens.space16),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            if (!uiState.isGuidelinesBannerDismissed) {
                Card(shape = LocalBuzzShapes.medium) {
                    Row(
                        modifier = Modifier.padding(LocalBuzzDimens.space12),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Be kind and keep it local. Read the full community guidelines " +
                                "before posting.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(
                            onClick = { onAction(BuzzUiAction.DismissGuidelines) },
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }

            EmptyState(
                title = "The conversation starts here",
                description = "Real-time Buzz messaging connects to Firestore in a later chunk. " +
                    "This is a preview of the channel layout only.",
                icon = LocalBuzzIcons.BuzzOutlined,
                modifier = Modifier.weight(1f),
            )

            if (uiState.isProActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    LocalBuzzTextField(
                        value = "",
                        onValueChange = {},
                        label = "Message",
                        modifier = Modifier.weight(1f),
                        enabled = false,
                    )
                    IconButton(onClick = {}, enabled = false) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                    }
                }
            } else {
                Card(shape = LocalBuzzShapes.medium) {
                    Column(
                        modifier = Modifier.padding(LocalBuzzDimens.space16),
                        verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                    ) {
                        AssistChip(onClick = {}, label = { Text("LocalBuzz Pro") })
                        Text(
                            text = "Join the conversation with LocalBuzz Pro",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Posting in Buzz is a Pro feature. You can still read channel " +
                                "activity for free once it goes live.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PrimaryButton(
                            text = "See LocalBuzz Pro",
                            onClick = onNavigateToSubscription,
                            fullWidth = false,
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BuzzScreenPreview() {
    LocalBuzzTheme {
        BuzzScreen(uiState = BuzzUiState(), onAction = {}, onNavigateToSubscription = {})
    }
}
