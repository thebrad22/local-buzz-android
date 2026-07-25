package com.localbuzz.app.feature.account.blockedusers

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun BlockedUsersRoute(
    onNavigateBack: () -> Unit,
    viewModel: BlockedUsersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BlockedUsersScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun BlockedUsersScreen(
    uiState: BlockedUsersUiState,
    onAction: (BlockedUsersUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(ZoneId.systemDefault())

    Scaffold(topBar = { LocalBuzzTopBar(title = "Blocked users", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.blockedUsers.isEmpty() -> EmptyState(
                title = "No blocked users",
                description = "Users you block won't be able to message you or see your Buzz activity.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(uiState.blockedUsers, key = { it.blockedUid }) { user ->
                    ListItem(
                        leadingContent = {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(40.dp)) {
                                if (user.photoUrl.isNullOrBlank()) {
                                    Icon(imageVector = Icons.Filled.Person, contentDescription = null)
                                } else {
                                    SubcomposeAsyncImage(
                                        model = user.photoUrl,
                                        contentDescription = null,
                                        modifier = Modifier.clip(CircleShape),
                                    )
                                }
                            }
                        },
                        headlineContent = { Text(user.displayName) },
                        supportingContent = {
                            val parts = buildList {
                                user.approximateAreaLabel?.let { add(it) }
                                user.blockedAt?.let { add("Blocked ${formatter.format(it)}") }
                            }
                            if (parts.isNotEmpty()) Text(parts.joinToString(" · "))
                        },
                        trailingContent = {
                            TextButton(onClick = { onAction(BlockedUsersUiAction.UnblockRequested(user.blockedUid)) }) {
                                Text("Unblock")
                            }
                        },
                    )
                }
            }
        }
    }

    if (uiState.pendingUnblockUid != null) {
        ConfirmationDialog(
            title = "Unblock this user?",
            text = "They'll be able to see your public activity and interact with you again.",
            confirmLabel = "Unblock",
            onConfirm = { onAction(BlockedUsersUiAction.UnblockConfirmed) },
            onDismiss = { onAction(BlockedUsersUiAction.UnblockDismissed) },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun BlockedUsersScreenPreview() {
    LocalBuzzTheme {
        BlockedUsersScreen(uiState = BlockedUsersUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
