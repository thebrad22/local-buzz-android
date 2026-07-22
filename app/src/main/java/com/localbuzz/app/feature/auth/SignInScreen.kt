package com.localbuzz.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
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
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.infoMessage) {
        uiState.infoMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(SignInUiAction.InfoMessageShown)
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
            Text(
                text = "Authentication wiring (Firebase Auth) will be added in a later chunk. " +
                    "This screen is a visual placeholder today.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LocalBuzzTextField(
                value = uiState.email,
                onValueChange = { onAction(SignInUiAction.EmailChanged(it)) },
                label = "Email",
                keyboardType = KeyboardType.Email,
            )
            LocalBuzzTextField(
                value = uiState.password,
                onValueChange = { onAction(SignInUiAction.PasswordChanged(it)) },
                label = "Password",
                isPassword = true,
            )
            TextButton(onClick = onNavigateToResetPassword) {
                Text("Forgot password?")
            }
            PrimaryButton(
                text = "Sign in",
                onClick = { onAction(SignInUiAction.Submit) },
                isLoading = uiState.isSubmitting,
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
