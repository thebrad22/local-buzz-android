package com.localbuzz.app.feature.auth

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.AccountStatus

private const val SUPPORT_EMAIL = "support@localbuzz.app"

@Composable
fun AccountStatusRoute(
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountStatusViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.didSignOut) {
        if (uiState.didSignOut) onSignedOut()
    }

    AccountStatusScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

private data class StatusCopy(val icon: ImageVector, val title: String, val explanation: String)

private fun AccountStatus.toCopy(): StatusCopy = when (this) {
    AccountStatus.SUSPENDED -> StatusCopy(
        icon = Icons.Filled.Block,
        title = "Your account is suspended",
        explanation = "Your account has been temporarily suspended for a violation of our community " +
            "guidelines. Contact support if you think this is a mistake.",
    )
    AccountStatus.DISABLED -> StatusCopy(
        icon = Icons.Filled.PersonOff,
        title = "Your account is disabled",
        explanation = "Your account has been disabled. Contact support for more information.",
    )
    AccountStatus.DELETION_PENDING -> StatusCopy(
        icon = Icons.Filled.HourglassEmpty,
        title = "Account deletion in progress",
        explanation = "We're processing your request to delete this account and its data. This can " +
            "take a few days. Contact support if you'd like to cancel this request.",
    )
    AccountStatus.ACTIVE, AccountStatus.DELETED, AccountStatus.UNKNOWN -> StatusCopy(
        icon = Icons.Filled.Block,
        title = "Your account needs attention",
        explanation = "Something about your account needs attention. Contact support for help.",
    )
}

@Composable
fun AccountStatusScreen(
    uiState: AccountStatusUiState,
    onAction: (AccountStatusUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Account status") },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator()
                return@Scaffold
            }

            val copy = uiState.status.toCopy()
            Icon(
                imageVector = copy.icon,
                contentDescription = null,
                modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Text(text = copy.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = copy.explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            SecondaryButton(
                text = "Contact support",
                onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL"))
                        context.startActivity(intent)
                    } catch (error: ActivityNotFoundException) {
                        // No email app available — the support address is
                        // still shown as plain text above/around this button.
                    }
                },
                fullWidth = false,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space12))
            SecondaryButton(
                text = "Sign out",
                onClick = { onAction(AccountStatusUiAction.SignOut) },
                fullWidth = false,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountStatusScreenPreview() {
    LocalBuzzTheme {
        AccountStatusScreen(
            uiState = AccountStatusUiState(status = AccountStatus.SUSPENDED, isLoading = false),
            onAction = {},
        )
    }
}
