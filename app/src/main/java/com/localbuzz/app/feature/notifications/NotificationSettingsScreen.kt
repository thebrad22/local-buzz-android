package com.localbuzz.app.feature.notifications

import android.Manifest
import android.app.Activity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.notifications.NotificationPermissionChecker
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.feature.notifications.component.NotificationCategoryToggleRow
import com.localbuzz.app.feature.notifications.component.NotificationPermissionCard

private data class CategoryRow(
    val title: String,
    val description: String,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
)

/**
 * Notification Settings — reached from `NotificationsSettingsRoute` (Account
 * → "Notifications" row, and the overflow action on [NotificationCenterScreen]).
 * The [NotificationPermissionCard] at the top reflects/drives real OS
 * permission state; every category toggle below it stays independently
 * editable no matter what that state is (spec requirement #7) — this
 * function never disables a [NotificationCategoryToggleRow] based on
 * [com.localbuzz.app.core.notifications.NotificationPermissionState].
 */
@Composable
fun NotificationSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: NotificationSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val checker = remember(context) { NotificationPermissionChecker(context.applicationContext) }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun refreshPermissionState() {
        val activity = context as? Activity
        val shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
        } ?: false
        viewModel.onAction(NotificationSettingsUiAction.PermissionStateChanged(checker.resolveState(shouldShowRationale)))
    }

    LaunchedEffect(Unit) { refreshPermissionState() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onAction(NotificationSettingsUiAction.TransientMessageShown)
        }
    }

    fun update(transform: NotificationPreferences.() -> NotificationPreferences) {
        viewModel.onAction(NotificationSettingsUiAction.TogglePreference(transform))
    }

    val prefs = uiState.preferences
    val categories = listOf(
        CategoryRow(
            "Event reminders", "Reminders for events you've saved",
            prefs.savedEventReminders,
        ) { update { copy(savedEventReminders = it) } },
        CategoryRow(
            "Event changes", "Updates when a saved event changes or is cancelled",
            prefs.eventChanges,
        ) { update { copy(eventChanges = it) } },
        CategoryRow(
            "Expiring specials", "Alerts when a saved special is about to expire",
            prefs.expiringSpecials,
        ) { update { copy(expiringSpecials = it) } },
        CategoryRow(
            "Weekend recommendations", "Suggestions for things to do this weekend",
            prefs.weekendRecommendations,
        ) { update { copy(weekendRecommendations = it) } },
        CategoryRow(
            "Buzz replies & reactions",
            "Replies and reactions to your Buzz messages — combined under one setting for now",
            prefs.buzzReplies,
        ) { update { copy(buzzReplies = it) } },
        CategoryRow(
            "Business verification updates", "Updates on your business verification status",
            prefs.businessVerification,
        ) { update { copy(businessVerification = it) } },
        CategoryRow(
            "Business post expiration", "Alerts when your business posts are about to expire",
            prefs.businessPostExpiration,
        ) { update { copy(businessPostExpiration = it) } },
        CategoryRow(
            "Trip reminders", "Reminders for upcoming trip items",
            prefs.tripReminders,
        ) { update { copy(tripReminders = it) } },
        CategoryRow(
            "Marketing and promotions", "Occasional news and promotions from LocalBuzz (off by default)",
            prefs.marketing,
        ) { update { copy(marketing = it) } },
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { LocalBuzzTopBar(title = "Notification settings", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.fillMaxSize().padding(padding))
            uiState.errorMessage != null -> ErrorState(
                message = uiState.errorMessage!!,
                onRetry = { viewModel.onAction(NotificationSettingsUiAction.Retry) },
                modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    NotificationPermissionCard(
                        permissionState = uiState.permissionState,
                        onPermissionStateChanged = { state ->
                            viewModel.onAction(NotificationSettingsUiAction.PermissionStateChanged(state))
                        },
                        modifier = Modifier.padding(LocalBuzzDimens.space16),
                    )
                }
                item { HorizontalDivider() }
                items(categories, key = { it.title }) { category ->
                    NotificationCategoryToggleRow(
                        title = category.title,
                        description = category.description,
                        checked = category.checked,
                        onCheckedChange = category.onToggle,
                    )
                }
                item {
                    Spacer(Modifier.height(LocalBuzzDimens.space16))
                }
            }
        }
    }
}
