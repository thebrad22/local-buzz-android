package com.localbuzz.app.feature.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

private data class AccountRow(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun AccountRoute(
    onNavigateToSavedItems: () -> Unit,
    onNavigateToMyTrips: () -> Unit,
    onNavigateToMyBusinesses: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToPlaceholder: (Int, Int) -> Unit,
    onNavigateToDebugInfo: () -> Unit,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateToSavedItems = onNavigateToSavedItems,
        onNavigateToMyTrips = onNavigateToMyTrips,
        onNavigateToMyBusinesses = onNavigateToMyBusinesses,
        onNavigateToSubscription = onNavigateToSubscription,
        onNavigateToNotifications = {
            onNavigateToPlaceholder(R.string.account_notifications_title, R.string.account_notifications_message)
        },
        onNavigateToPrivacy = {
            onNavigateToPlaceholder(R.string.account_privacy_title, R.string.account_privacy_message)
        },
        onNavigateToHelp = {
            onNavigateToPlaceholder(R.string.account_help_title, R.string.account_help_message)
        },
        onNavigateToDebugInfo = onNavigateToDebugInfo,
    )
}

@Composable
private fun AccountScreen(
    uiState: AccountUiState,
    onAction: (AccountUiAction) -> Unit,
    onNavigateToSavedItems: () -> Unit,
    onNavigateToMyTrips: () -> Unit,
    onNavigateToMyBusinesses: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onNavigateToHelp: () -> Unit,
    onNavigateToDebugInfo: () -> Unit,
) {
    val rows = buildList {
        add(AccountRow("Saved items", Icons.Filled.Bookmark, onNavigateToSavedItems))
        add(AccountRow("My trips", Icons.Filled.Luggage, onNavigateToMyTrips))
        add(AccountRow("My businesses", Icons.Filled.Storefront, onNavigateToMyBusinesses))
        add(AccountRow("Subscription", Icons.Filled.WorkspacePremium, onNavigateToSubscription))
        add(AccountRow("Notifications", Icons.Filled.Notifications, onNavigateToNotifications))
        add(AccountRow("Privacy and security", Icons.Filled.PrivacyTip, onNavigateToPrivacy))
        add(AccountRow("Help", Icons.AutoMirrored.Filled.Help, onNavigateToHelp))
        if (uiState.isDebugMenuAvailable) {
            add(AccountRow("Debug info", Icons.Filled.BugReport, onNavigateToDebugInfo))
        }
    }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Account") }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item { ProfileHeader(uiState) }
            items(rows) { row ->
                ListItem(
                    headlineContent = { Text(row.title) },
                    leadingContent = { Icon(imageVector = row.icon, contentDescription = null) },
                    trailingContent = {
                        Icon(imageVector = Icons.Filled.ChevronRight, contentDescription = null)
                    },
                    modifier = Modifier.clickableRow(row.onClick),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Sign out") },
                    leadingContent = {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    },
                    modifier = Modifier.clickableRow { onAction(AccountUiAction.SignOutRequested) },
                )
            }
        }
    }

    if (uiState.isSignOutDialogVisible) {
        ConfirmationDialog(
            title = "Sign out?",
            text = "Authentication wiring will be added in a later chunk, so this is a placeholder — " +
                "there's no real session to end yet.",
            confirmLabel = "Sign out",
            onConfirm = { onAction(AccountUiAction.SignOutConfirmed) },
            onDismiss = { onAction(AccountUiAction.SignOutDismissed) },
            isDestructive = true,
        )
    }
}

@Composable
private fun ProfileHeader(uiState: AccountUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(LocalBuzzDimens.space16),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.padding(LocalBuzzDimens.space16).size(32.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column {
            Text(text = uiState.displayName, style = MaterialTheme.typography.titleMedium)
            if (uiState.isProActive) {
                Text(
                    text = "LocalBuzz Pro",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else {
                Text(
                    text = "Sign-in and profile sync arrive in a later chunk",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

@Preview(showBackground = true)
@Composable
private fun AccountScreenPreview() {
    LocalBuzzTheme {
        AccountScreen(
            uiState = AccountUiState(isDebugMenuAvailable = true),
            onAction = {},
            onNavigateToSavedItems = {},
            onNavigateToMyTrips = {},
            onNavigateToMyBusinesses = {},
            onNavigateToSubscription = {},
            onNavigateToNotifications = {},
            onNavigateToPrivacy = {},
            onNavigateToHelp = {},
            onNavigateToDebugInfo = {},
        )
    }
}
