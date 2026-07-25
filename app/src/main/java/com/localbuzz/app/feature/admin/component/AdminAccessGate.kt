package com.localbuzz.app.feature.admin.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

/**
 * The admin section's own authorization gate — checked independently on
 * every entry, not just once at app start, so access is removed the
 * moment a revoked account's token refreshes (`ADMIN_OPERATIONS.md`:
 * "Access removed when claims are revoked"). This is a **UI-visibility**
 * check only; the real enforcement is server-side (`firestore.rules`'
 * `isAdmin()`/`isModerator()`, and each `functions/src/functions/admin/`
 * callable's own role assertion) — this gate exists so a non-admin never
 * even sees admin screens render, not as the security boundary itself.
 * [requireAdmin] narrows the gate to admin-only sections (e.g. account
 * suspension, config) vs. the broader moderator-or-admin gate most admin
 * screens use.
 */
@Composable
fun AdminAccessGate(
    requireAdmin: Boolean = false,
    content: @Composable () -> Unit,
) {
    val viewModel: AdminAccessViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.checkAccess() }

    when {
        state.isChecking -> LoadingScreen()
        (requireAdmin && state.isAdmin) || (!requireAdmin && state.isModerator) -> content()
        else -> AccessDeniedScreen()
    }
}

@Composable
private fun AccessDeniedScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(LocalBuzzDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = LocalBuzzIcons.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
        )
        Text(
            text = "Admin access required",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Your account doesn't have permission to view this section.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
