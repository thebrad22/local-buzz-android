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
import androidx.compose.ui.platform.testTag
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
fun CreateAccountRoute(
    onNavigateBack: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    onNavigateToVerifyEmail: () -> Unit,
    viewModel: CreateAccountViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.infoMessage) {
        uiState.infoMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onAction(CreateAccountUiAction.InfoMessageShown)
        }
    }

    CreateAccountScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onNavigateToSignIn = onNavigateToSignIn,
        onNavigateToVerifyEmail = onNavigateToVerifyEmail,
    )
}

@Composable
private fun CreateAccountScreen(
    uiState: CreateAccountUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (CreateAccountUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    onNavigateToVerifyEmail: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Create account", onNavigateBack = onNavigateBack) },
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
                onValueChange = { onAction(CreateAccountUiAction.EmailChanged(it)) },
                label = "Email",
                keyboardType = KeyboardType.Email,
            )
            LocalBuzzTextField(
                value = uiState.password,
                onValueChange = { onAction(CreateAccountUiAction.PasswordChanged(it)) },
                label = "Password",
                isPassword = true,
            )
            LocalBuzzTextField(
                value = uiState.confirmPassword,
                onValueChange = { onAction(CreateAccountUiAction.ConfirmPasswordChanged(it)) },
                label = "Confirm password",
                isPassword = true,
                errorText = if (!uiState.passwordsMatch) "Passwords don't match" else null,
            )
            PrimaryButton(
                text = "Create account",
                onClick = {
                    onAction(CreateAccountUiAction.Submit)
                    onNavigateToVerifyEmail()
                },
                isLoading = uiState.isSubmitting,
                enabled = uiState.passwordsMatch,
                modifier = Modifier.testTag("createAccountSubmit"),
            )
            TextButton(onClick = onNavigateToSignIn) {
                Text("Already have an account? Sign in")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateAccountScreenPreview() {
    LocalBuzzTheme {
        CreateAccountScreen(
            uiState = CreateAccountUiState(),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onNavigateBack = {},
            onNavigateToSignIn = {},
            onNavigateToVerifyEmail = {},
        )
    }
}
