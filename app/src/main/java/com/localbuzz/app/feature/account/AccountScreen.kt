package com.localbuzz.app.feature.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Interests
import androidx.compose.material.icons.filled.LocationOn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

private data class AccountRow(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

private data class AccountSection(
    val title: String?,
    val rows: List<AccountRow>,
)

@Composable
fun AccountRoute(
    onNavigateToSavedItems: () -> Unit,
    onNavigateToMyTrips: () -> Unit,
    onNavigateToMyBusinesses: () -> Unit,
    onNavigateToEditProfile: () -> Unit,
    onNavigateToLocation: () -> Unit,
    onNavigateToInterests: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToBlockedUsers: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onNavigateToHelp: () -> Unit,
    onNavigateToFeedback: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToDataExport: () -> Unit,
    onNavigateToDeleteAccount: () -> Unit,
    onNavigateToDebugInfo: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.didSignOut) {
        if (uiState.didSignOut) onSignedOut()
    }

    AccountScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateToSavedItems = onNavigateToSavedItems,
        onNavigateToMyTrips = onNavigateToMyTrips,
        onNavigateToMyBusinesses = onNavigateToMyBusinesses,
        onNavigateToEditProfile = onNavigateToEditProfile,
        onNavigateToLocation = onNavigateToLocation,
        onNavigateToInterests = onNavigateToInterests,
        onNavigateToNotifications = onNavigateToNotifications,
        onNavigateToSubscription = onNavigateToSubscription,
        onNavigateToBlockedUsers = onNavigateToBlockedUsers,
        onNavigateToPrivacy = onNavigateToPrivacy,
        onNavigateToHelp = onNavigateToHelp,
        onNavigateToFeedback = onNavigateToFeedback,
        onNavigateToAbout = onNavigateToAbout,
        onNavigateToDataExport = onNavigateToDataExport,
        onNavigateToDeleteAccount = onNavigateToDeleteAccount,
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
    onNavigateToEditProfile: () -> Unit,
    onNavigateToLocation: () -> Unit,
    onNavigateToInterests: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToBlockedUsers: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onNavigateToHelp: () -> Unit,
    onNavigateToFeedback: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToDataExport: () -> Unit,
    onNavigateToDeleteAccount: () -> Unit,
    onNavigateToDebugInfo: () -> Unit,
) {
    val sections = buildList {
        add(
            AccountSection(
                title = "Your content",
                rows = listOf(
                    AccountRow("Edit profile", Icons.Filled.Edit, onNavigateToEditProfile),
                    AccountRow("Saved items", Icons.Filled.Bookmark, onNavigateToSavedItems),
                    AccountRow("My trips", Icons.Filled.Luggage, onNavigateToMyTrips),
                    AccountRow("My businesses", Icons.Filled.Storefront, onNavigateToMyBusinesses),
                ),
            ),
        )
        add(
            AccountSection(
                title = "Settings",
                rows = listOf(
                    AccountRow("Subscription", Icons.Filled.WorkspacePremium, onNavigateToSubscription),
                    AccountRow("Location and radius", Icons.Filled.LocationOn, onNavigateToLocation),
                    AccountRow("Interests", Icons.Filled.Interests, onNavigateToInterests),
                    AccountRow("Notifications", Icons.Filled.Notifications, onNavigateToNotifications),
                    AccountRow("Blocked users", Icons.Filled.Block, onNavigateToBlockedUsers),
                ),
            ),
        )
        add(
            AccountSection(
                title = "Support and legal",
                rows = listOf(
                    AccountRow("Privacy and terms", Icons.Filled.PrivacyTip, onNavigateToPrivacy),
                    AccountRow("Help", Icons.AutoMirrored.Filled.Help, onNavigateToHelp),
                    AccountRow("Send feedback", Icons.Filled.Feedback, onNavigateToFeedback),
                    AccountRow("About", Icons.Filled.Person, onNavigateToAbout),
                ),
            ),
        )
        add(
            AccountSection(
                title = "Your data",
                rows = listOf(
                    AccountRow("Export my data", Icons.Filled.Download, onNavigateToDataExport),
                    AccountRow("Delete account", Icons.Filled.Delete, onNavigateToDeleteAccount),
                ),
            ),
        )
        if (uiState.isDebugMenuAvailable) {
            add(AccountSection(title = null, rows = listOf(AccountRow("Debug info", Icons.Filled.BugReport, onNavigateToDebugInfo))))
        }
    }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Account") }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.errorMessage != null -> ErrorState(
                message = uiState.errorMessage,
                onRetry = { onAction(AccountUiAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item { ProfileHeader(uiState) }
                sections.forEach { section ->
                    if (section.title != null) {
                        item { SectionHeader(title = section.title) }
                    }
                    items(section.rows) { row ->
                        ListItem(
                            headlineContent = { Text(row.title) },
                            leadingContent = { Icon(imageVector = row.icon, contentDescription = null) },
                            trailingContent = { Icon(imageVector = Icons.Filled.ChevronRight, contentDescription = null) },
                            modifier = Modifier.clickableRow(row.onClick),
                        )
                    }
                }
                item {
                    ListItem(
                        headlineContent = { Text("Sign out") },
                        leadingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                        modifier = Modifier.clickableRow { onAction(AccountUiAction.SignOutRequested) },
                    )
                }
            }
        }
    }

    if (uiState.isSignOutDialogVisible) {
        ConfirmationDialog(
            title = "Sign out?",
            text = "You'll need to sign in again to access your saved items, trips, and Buzz activity.",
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
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(64.dp)) {
            if (uiState.photoUrl.isNullOrBlank()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SubcomposeAsyncImage(
                    model = uiState.photoUrl,
                    contentDescription = "Your profile photo",
                    modifier = Modifier.clip(CircleShape),
                    error = { Icon(imageVector = Icons.Filled.Person, contentDescription = null) },
                )
            }
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                Text(text = uiState.displayName, style = MaterialTheme.typography.titleMedium)
                if (uiState.supporterBadge) {
                    Icon(
                        imageVector = Icons.Filled.WorkspacePremium,
                        contentDescription = "Supporter",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (uiState.approximateAreaLabel != null) {
                Text(
                    text = uiState.approximateAreaLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = when (uiState.planBadge) {
                    PlanBadge.PRO -> "LocalBuzz Pro"
                    PlanBadge.BILLING_ISSUE -> "LocalBuzz Pro — billing issue"
                    PlanBadge.FREE -> "Free plan"
                    PlanBadge.UNKNOWN -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.planBadge == PlanBadge.BILLING_ISSUE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.secondary
                },
            )
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

@Preview(showBackground = true)
@Composable
private fun AccountScreenPreview() {
    LocalBuzzTheme {
        AccountScreen(
            uiState = AccountUiState(isLoading = false, displayName = "Jordan", isDebugMenuAvailable = true),
            onAction = {},
            onNavigateToSavedItems = {},
            onNavigateToMyTrips = {},
            onNavigateToMyBusinesses = {},
            onNavigateToEditProfile = {},
            onNavigateToLocation = {},
            onNavigateToInterests = {},
            onNavigateToNotifications = {},
            onNavigateToSubscription = {},
            onNavigateToBlockedUsers = {},
            onNavigateToPrivacy = {},
            onNavigateToHelp = {},
            onNavigateToFeedback = {},
            onNavigateToAbout = {},
            onNavigateToDataExport = {},
            onNavigateToDeleteAccount = {},
            onNavigateToDebugInfo = {},
        )
    }
}
