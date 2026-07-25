package com.localbuzz.app.feature.account.delete

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.auth.GoogleSignInController
import com.localbuzz.app.core.auth.GoogleSignInResult
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDispositionChoice
import com.localbuzz.app.domain.model.SignInMethod
import kotlinx.coroutines.launch

@Composable
fun AccountDeletionRoute(
    onNavigateBack: () -> Unit,
    onDeletionRequested: () -> Unit,
    viewModel: AccountDeletionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.submitSucceeded) {
        if (uiState.submitSucceeded) onDeletionRequested()
    }
    AccountDeletionScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun AccountDeletionScreen(
    uiState: AccountDeletionUiState,
    onAction: (AccountDeletionUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = "Delete account",
                onNavigateBack = { if (uiState.currentStep == DeletionStep.EXPLANATION) onNavigateBack() else onAction(AccountDeletionUiAction.BackStep) },
            )
        },
    ) { padding ->
        if (uiState.isLoadingBusinesses) {
            LoadingScreen(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16)
                .verticalScroll(rememberScrollState()),
        ) {
            when (uiState.currentStep) {
                DeletionStep.EXPLANATION -> ExplanationStep(onAction)
                DeletionStep.SUBSCRIPTION -> SubscriptionStep(uiState, onAction)
                DeletionStep.BUSINESS_DISPOSITION -> BusinessDispositionStep(uiState, onAction)
                DeletionStep.REAUTHENTICATION -> ReauthenticationStep(uiState, onAction)
                DeletionStep.FINAL_CONFIRMATION -> FinalConfirmationStep(uiState, onAction)
            }
            if (uiState.submitError != null) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(text = uiState.submitError, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ExplanationStep(onAction: (AccountDeletionUiAction) -> Unit) {
    Text(text = "This is permanent", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(
        text = "Deleting your account permanently removes your profile, saved items, trips, and Buzz activity. " +
            "An active subscription may need to be cancelled separately. Businesses you own may need to be " +
            "transferred or deactivated. Public content you posted may be anonymized rather than fully deleted. " +
            "Some minimized records may be retained where required for legal or security purposes.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(LocalBuzzDimens.space24))
    PrimaryButton(text = "Continue", onClick = { onAction(AccountDeletionUiAction.ContinueFromExplanation) })
}

@Composable
private fun SubscriptionStep(uiState: AccountDeletionUiState, onAction: (AccountDeletionUiAction) -> Unit) {
    Text(text = "Subscription", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(
        text = "Deleting your LocalBuzz account does not automatically cancel a subscription purchased through " +
            "Google Play, the App Store, or a web billing provider. Manage or cancel it separately from " +
            "Account > Subscription before or after deleting your account.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = uiState.acknowledgedSubscriptionWarning,
            onCheckedChange = { onAction(AccountDeletionUiAction.SubscriptionWarningAcknowledged(it)) },
        )
        Text("I understand I may need to cancel my subscription separately.")
    }
    Spacer(Modifier.height(LocalBuzzDimens.space24))
    PrimaryButton(
        text = "Continue",
        enabled = uiState.acknowledgedSubscriptionWarning,
        onClick = { onAction(AccountDeletionUiAction.ContinueFromSubscription) },
    )
}

@Composable
private fun BusinessDispositionStep(uiState: AccountDeletionUiState, onAction: (AccountDeletionUiAction) -> Unit) {
    Text(text = "Your businesses", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(
        text = "Choose what happens to each business you own. This also affects its events and specials.",
        style = MaterialTheme.typography.bodyMedium,
    )
    uiState.ownedBusinesses.forEach { business -> BusinessDispositionRow(business, uiState, onAction) }
    Spacer(Modifier.height(LocalBuzzDimens.space24))
    PrimaryButton(
        text = "Continue",
        enabled = uiState.canContinueFromBusinessDisposition,
        onClick = { onAction(AccountDeletionUiAction.ContinueFromBusinessDisposition) },
    )
}

@Composable
private fun BusinessDispositionRow(business: Business, uiState: AccountDeletionUiState, onAction: (AccountDeletionUiAction) -> Unit) {
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(text = business.name, style = MaterialTheme.typography.titleMedium)
    val selected = uiState.dispositionChoices[business.id]
    Row {
        FilterChip(
            selected = selected == BusinessDispositionChoice.TRANSFER,
            onClick = { onAction(AccountDeletionUiAction.BusinessDispositionChanged(business.id, BusinessDispositionChoice.TRANSFER)) },
            label = { Text("Transfer") },
            modifier = Modifier.padding(4.dp),
        )
        FilterChip(
            selected = selected == BusinessDispositionChoice.DEACTIVATE,
            onClick = { onAction(AccountDeletionUiAction.BusinessDispositionChanged(business.id, BusinessDispositionChoice.DEACTIVATE)) },
            label = { Text("Deactivate") },
            modifier = Modifier.padding(4.dp),
        )
        FilterChip(
            selected = selected == BusinessDispositionChoice.REQUEST_SUPPORT_REVIEW,
            onClick = { onAction(AccountDeletionUiAction.BusinessDispositionChanged(business.id, BusinessDispositionChoice.REQUEST_SUPPORT_REVIEW)) },
            label = { Text("Ask support") },
            modifier = Modifier.padding(4.dp),
        )
    }
    if (selected == BusinessDispositionChoice.TRANSFER) {
        LocalBuzzTextField(
            value = uiState.transferTargets[business.id].orEmpty(),
            onValueChange = { onAction(AccountDeletionUiAction.BusinessTransferTargetChanged(business.id, it)) },
            label = "Recipient's account ID",
            supportingText = "The recipient must already have a LocalBuzz account.",
        )
    }
}

@Composable
private fun ReauthenticationStep(uiState: AccountDeletionUiState, onAction: (AccountDeletionUiAction) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Text(text = "Verify it's you", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(
        text = "For your security, sign in again before we process a permanent deletion request.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(LocalBuzzDimens.space16))

    if (uiState.reauthCompleted) {
        Text(text = "Verified.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    } else when (uiState.signInMethod) {
        SignInMethod.EMAIL -> {
            LocalBuzzTextField(
                value = uiState.reauthPassword,
                onValueChange = { onAction(AccountDeletionUiAction.ReauthPasswordChanged(it)) },
                label = "Password",
                isPassword = true,
                errorText = uiState.reauthError,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            PrimaryButton(
                text = "Verify",
                isLoading = uiState.isReauthenticating,
                enabled = uiState.reauthPassword.isNotBlank(),
                onClick = { onAction(AccountDeletionUiAction.ReauthenticateWithEmail) },
            )
        }
        SignInMethod.GOOGLE -> {
            PrimaryButton(
                text = "Verify with Google",
                isLoading = uiState.isReauthenticating,
                onClick = {
                    scope.launch {
                        when (val result = GoogleSignInController(context).signIn(filterByAuthorizedAccounts = true)) {
                            is GoogleSignInResult.Success -> onAction(AccountDeletionUiAction.ReauthenticateWithGoogle(result.idToken))
                            else -> Unit
                        }
                    }
                },
            )
            if (uiState.reauthError != null) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(text = uiState.reauthError, color = MaterialTheme.colorScheme.error)
            }
        }
        SignInMethod.UNKNOWN -> Text(
            text = "We couldn't determine your sign-in method. Sign out and back in, then try again.",
            color = MaterialTheme.colorScheme.error,
        )
    }

    Spacer(Modifier.height(LocalBuzzDimens.space24))
    PrimaryButton(
        text = "Continue",
        enabled = uiState.reauthCompleted,
        onClick = { onAction(AccountDeletionUiAction.ContinueFromReauthentication) },
    )
}

@Composable
private fun FinalConfirmationStep(uiState: AccountDeletionUiState, onAction: (AccountDeletionUiAction) -> Unit) {
    Text(text = "Final confirmation", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    Text(
        text = "Type ${uiState.confirmationPhrase} to permanently delete your account. This cannot be undone.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(LocalBuzzDimens.space16))
    LocalBuzzTextField(
        value = uiState.finalConfirmationText,
        onValueChange = { onAction(AccountDeletionUiAction.FinalConfirmationTextChanged(it)) },
        label = "Type ${uiState.confirmationPhrase}",
    )
    Spacer(Modifier.height(LocalBuzzDimens.space24))
    SecondaryButton(
        text = if (uiState.isSubmitting) "Deleting…" else "Delete my account",
        enabled = uiState.canConfirmFinalDeletion && !uiState.isSubmitting,
        onClick = { onAction(AccountDeletionUiAction.ConfirmDeletion) },
    )
}

@Preview(showBackground = true)
@Composable
private fun AccountDeletionScreenPreview() {
    LocalBuzzTheme {
        AccountDeletionScreen(uiState = AccountDeletionUiState(isLoadingBusinesses = false), onAction = {}, onNavigateBack = {})
    }
}
