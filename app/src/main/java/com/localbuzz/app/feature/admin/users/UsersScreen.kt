package com.localbuzz.app.feature.admin.users

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.UserAccount

@Composable
fun UsersRoute(
    onNavigateBack: () -> Unit,
    onOpenUser: (String) -> Unit,
    viewModel: UsersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = { LocalBuzzTopBar(title = "Users", onNavigateBack = onNavigateBack) }) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxWidth().padding(LocalBuzzDimens.space16)) {
            Text("Look up a user by UID", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = uiState.lookupUid,
                onValueChange = viewModel::onLookupUidChanged,
                label = { Text("Firebase UID") },
                modifier = Modifier.fillMaxWidth(),
                isError = uiState.lookupError != null,
                supportingText = uiState.lookupError?.let { { Text(it) } },
            )
            PrimaryButton(text = "Open", onClick = { viewModel.lookupUser(onOpenUser) }, fullWidth = false)

            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = LocalBuzzDimens.space16))
            Text("Currently suspended", style = MaterialTheme.typography.titleSmall)

            val errorMessage = uiState.errorMessage
            when {
                uiState.isLoading -> LoadingScreen()
                errorMessage != null -> ErrorState(message = errorMessage, onRetry = viewModel::refresh)
                uiState.suspendedUsers.isEmpty() -> Text("No suspended accounts.")
                else -> LazyColumn(
                    contentPadding = PaddingValues(vertical = LocalBuzzDimens.space8),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    items(uiState.suspendedUsers, key = { it.uid }) { user ->
                        SuspendedUserRow(user = user, onClick = { onOpenUser(user.uid) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SuspendedUserRow(user: UserAccount, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = user.displayName?.takeIf { it.isNotBlank() } ?: user.uid, style = MaterialTheme.typography.titleMedium)
            Text(
                text = user.uid,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
