package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

@Composable
fun NamePhotoScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingStepScaffold(
        step = OnboardingStep.NAME_PHOTO,
        title = "What should we call you?",
        subtitle = "Your name and photo help businesses and neighbors recognize you in Buzz.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .size(88.dp)
                .clickable { onAction(OnboardingUiAction.PhotoPlaceholderSelected) },
        ) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (uiState.hasSelectedPhoto) Icons.Filled.Check else Icons.Filled.AddAPhoto,
                    contentDescription = "Choose a profile photo",
                    modifier = Modifier.padding(LocalBuzzDimens.space24),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(LocalBuzzDimens.space24))
        LocalBuzzTextField(
            value = uiState.displayName,
            onValueChange = { onAction(OnboardingUiAction.DisplayNameChanged(it)) },
            label = "Display name",
            placeholder = "e.g. Jordan",
            supportingText = "Optional — you can skip this and add it later.",
        )
    }
}
