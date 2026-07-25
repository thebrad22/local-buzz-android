package com.localbuzz.app.feature.auth

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.auth.GoogleSignInController
import com.localbuzz.app.core.auth.GoogleSignInResult
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import kotlinx.coroutines.launch

/**
 * Shared "Continue with Google" control for Sign In and Create Account.
 * Only ever reports a fully-resolved [GoogleSignInResult] outward — callers
 * never see a Credential Manager type.
 */
@Composable
fun GoogleSignInButton(
    onStarted: () -> Unit,
    onSucceeded: (idToken: String) -> Unit,
    onCancelled: () -> Unit,
    onUnavailable: () -> Unit,
    onFailed: (message: String?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    SecondaryButton(
        text = "Continue with Google",
        icon = Icons.Filled.AccountCircle,
        onClick = {
            onStarted()
            scope.launch {
                when (val result = GoogleSignInController(context).signIn()) {
                    is GoogleSignInResult.Success -> onSucceeded(result.idToken)
                    GoogleSignInResult.Cancelled -> onCancelled()
                    GoogleSignInResult.NotAvailable -> onUnavailable()
                    is GoogleSignInResult.Error -> onFailed(result.message)
                }
            }
        },
        enabled = enabled,
        modifier = modifier,
    )
}

@Preview(showBackground = true)
@Composable
private fun GoogleSignInButtonPreview() {
    LocalBuzzTheme {
        GoogleSignInButton(
            onStarted = {},
            onSucceeded = {},
            onCancelled = {},
            onUnavailable = {},
            onFailed = {},
        )
    }
}
