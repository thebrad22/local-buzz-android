package com.localbuzz.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun SignInRoute(
    onNavigateBack: () -> Unit,
    onNavigateToResetPassword: () -> Unit,
    onNavigateToCreateAccount: () -> Unit,
    onSignedIn: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.didSignIn) {
        if (uiState.didSignIn) onSignedIn()
    }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(SignInUiAction.ErrorMessageShown)
        }
    }

    SignInScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onNavigateToResetPassword = onNavigateToResetPassword,
        onNavigateToCreateAccount = onNavigateToCreateAccount,
    )
}

@Composable
private fun SignInScreen(
    uiState: SignInUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (SignInUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToResetPassword: () -> Unit,
    onNavigateToCreateAccount: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Sign in", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            LocalBuzzTextField(
                value = uiState.email,
                onValueChange = { onAction(SignInUiAction.EmailChanged(it)) },
                label = "Email",
                keyboardType = KeyboardType.Email,
                enabled = !uiState.isSubmitting,
            )
            LocalBuzzTextField(
                value = uiState.password,
                onValueChange = { onAction(SignInUiAction.PasswordChanged(it)) },
                label = "Password",
                isPassword = true,
                enabled = !uiState.isSubmitting,
            )
            TextButton(onClick = onNavigateToResetPassword) {
                Text("Forgot password?")
            }
            PrimaryButton(
                text = "Sign in",
                onClick = { onAction(SignInUiAction.Submit) },
                isLoading = uiState.isSubmitting,
                enabled = uiState.canSubmit,
            )
            HorizontalDivider()
            GoogleSignInButton(
                onStarted = { onAction(SignInUiAction.GoogleSignInStarted) },
                onSucceeded = { onAction(SignInUiAction.GoogleSignInSucceeded(it)) },
                onCancelled = { onAction(SignInUiAction.GoogleSignInCancelled) },
                onUnavailable = { onAction(SignInUiAction.GoogleSignInUnavailable) },
                onFailed = { onAction(SignInUiAction.GoogleSignInFailed(it)) },
                enabled = !uiState.isSubmitting && !uiState.isGoogleSignInInProgress,
            )
            TextButton(onClick = onNavigateToCreateAccount) {
                Text("Don't have an account? Create one")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SignInScreenPreview() {
    LocalBuzzTheme {
        SignInScreen(
            uiState = SignInUiState(email = "user@example.com"),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onNavigateBack = {},
            onNavigateToResetPassword = {},
            onNavigateToCreateAccount = {},
        )
    }
}
