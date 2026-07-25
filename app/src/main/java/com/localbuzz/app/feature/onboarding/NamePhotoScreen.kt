package com.localbuzz.app.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.validation.AuthValidation

@Composable
fun NamePhotoScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    // Photo Picker — no broad storage/media permission needed (APP_SPEC.md).
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAction(OnboardingUiAction.PhotoSelected(uri.toString()))
    }
    val photoToShow = uiState.photoLocalUri ?: uiState.photoRemoteUrl

    OnboardingStepScaffold(
        step = OnboardingStep.NAME_PHOTO,
        title = "What should we call you?",
        subtitle = "Your name and photo help businesses and neighbors recognize you in Buzz.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(88.dp)
                    .clickable {
                        pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
            ) {
                if (photoToShow == null) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AddAPhoto,
                            contentDescription = "Choose a profile photo",
                            modifier = Modifier.padding(LocalBuzzDimens.space24),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    SubcomposeAsyncImage(
                        model = photoToShow,
                        contentDescription = "Selected profile photo",
                        modifier = Modifier.clip(CircleShape),
                        error = {
                            Icon(imageVector = Icons.Filled.Person, contentDescription = null)
                        },
                    )
                }
            }
        }
        if (photoToShow != null) {
            TextButton(onClick = { onAction(OnboardingUiAction.PhotoRemoved) }) {
                Text("Remove photo")
            }
        }
        Spacer(Modifier.height(LocalBuzzDimens.space24))
        LocalBuzzTextField(
            value = uiState.displayName,
            onValueChange = { onAction(OnboardingUiAction.DisplayNameChanged(it)) },
            label = "Display name",
            placeholder = "e.g. Jordan",
            supportingText = "Required — up to ${AuthValidation.MAX_DISPLAY_NAME_LENGTH} characters.",
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NamePhotoScreenPreview() {
    com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme {
        NamePhotoScreen(uiState = OnboardingUiState(), onAction = {}, onBack = {}, onContinue = {})
    }
}
