package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

/**
 * Shared chrome for every onboarding step: a progress indicator, a title/
 * subtitle, the step's own content, and a Back/Continue (or Skip) row.
 */
@Composable
fun OnboardingStepScaffold(
    step: OnboardingStep,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    continueEnabled: Boolean,
    continueLabel: String = "Continue",
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
        ) {
            val progress = (step.index + 1).toFloat() / OnboardingStep.TOTAL_STEPS
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Step ${step.index + 1} of ${OnboardingStep.TOTAL_STEPS}"
                    },
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(text = title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space24))

            Column(modifier = Modifier.weight(1f)) {
                content()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
            ) {
                if (step.index > 0) {
                    SecondaryButton(text = "Back", onClick = onBack, modifier = Modifier.weight(1f))
                }
                PrimaryButton(
                    text = if (!continueEnabled && step.isSkippable) "Skip" else continueLabel,
                    onClick = onContinue,
                    enabled = continueEnabled || step.isSkippable,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
