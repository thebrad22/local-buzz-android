package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.InterestCategory

/**
 * Triggers the actual completion write on first entering this step (never
 * before — Review is display-only). Retrying after a failure re-invokes the
 * same idempotent write rather than starting over (APP_SPEC.md's "retry
 * safely... never route to Main prematurely").
 */
@Composable
fun CompletionScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        if (!uiState.isSaving && !uiState.didComplete && uiState.completionError == null) {
            onAction(OnboardingUiAction.CompleteOnboarding)
        }
    }

    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                uiState.completionError != null -> ErrorState(
                    message = uiState.completionError,
                    onRetry = { onAction(OnboardingUiAction.RetryCompleteOnboarding) },
                )
                uiState.isSaving -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(LocalBuzzDimens.space16))
                    Text(
                        text = "Setting up your account…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                uiState.didComplete -> {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondary) {
                        Icon(
                            imageVector = LocalBuzzIcons.BrandMark,
                            contentDescription = null,
                            modifier = Modifier.padding(LocalBuzzDimens.space20).size(40.dp),
                            tint = MaterialTheme.colorScheme.onSecondary,
                        )
                    }
                    Spacer(Modifier.height(LocalBuzzDimens.space24))
                    Text(
                        text = "You're all set!",
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(LocalBuzzDimens.space8))
                    Text(
                        text = "Welcome to LocalBuzz" +
                            (uiState.locationSelection?.label?.let { ", $it" } ?: "") +
                            ".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (uiState.selectedInterestIds.isNotEmpty()) {
                        Spacer(Modifier.height(LocalBuzzDimens.space8))
                        val topInterests = InterestCategory.entries
                            .filter { it.id in uiState.selectedInterestIds }
                            .take(3)
                            .joinToString(", ") { it.displayName }
                        Text(
                            text = "Top interests: $topInterests",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(LocalBuzzDimens.space32))
                    PrimaryButton(text = "Start exploring", onClick = onGetStarted, fullWidth = false)
                }
            }
        }
    }
}
