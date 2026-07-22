package com.localbuzz.app.feature.auth

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun VerifyEmailRoute(
    onVerified: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VerifyEmailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isVerified) {
        if (uiState.isVerified) onVerified()
    }
    LaunchedEffect(uiState.didSignOut) {
        if (uiState.didSignOut) onSignedOut()
    }

    VerifyEmailScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
fun VerifyEmailScreen(
    uiState: VerifyEmailUiState,
    onAction: (VerifyEmailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Verify your email") },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Email,
                contentDescription = null,
                modifier = Modifier.size(LocalBuzzDimens.iconSizeLarge),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Text(
                text = "Check your inbox",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = buildString {
                    append("We sent a verification link to ")
                    append(uiState.email ?: "your email address")
                    append(". Tap the link, then come back and tap \"I have verified.\"")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            uiState.infoMessage?.let {
                Spacer(Modifier.height(LocalBuzzDimens.space12))
                Text(text = it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            uiState.errorMessage?.let {
                Spacer(Modifier.height(LocalBuzzDimens.space12))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            PrimaryButton(
                text = "I have verified",
                onClick = { onAction(VerifyEmailUiAction.CheckVerification) },
                isLoading = uiState.isCheckingVerification,
                fullWidth = false,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space12))
            SecondaryButton(
                text = "Open email app",
                onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL)
                        context.startActivity(intent)
                    } catch (error: ActivityNotFoundException) {
                        // No email app available — silently ignored, the
                        // rest of this screen still works without it.
                    }
                },
                fullWidth = false,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space12))
            SecondaryButton(
                text = if (uiState.resendCooldownSeconds > 0) {
                    "Resend in ${uiState.resendCooldownSeconds}s"
                } else {
                    "Resend verification email"
                },
                onClick = { onAction(VerifyEmailUiAction.ResendVerification) },
                enabled = uiState.canResend,
                fullWidth = false,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            SecondaryButton(
                text = "Sign out and use a different account",
                onClick = { onAction(VerifyEmailUiAction.SignOut) },
                fullWidth = false,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VerifyEmailScreenPreview() {
    LocalBuzzTheme {
        VerifyEmailScreen(
            uiState = VerifyEmailUiState(email = "alex@example.com", resendCooldownSeconds = 45),
            onAction = {},
        )
    }
}
