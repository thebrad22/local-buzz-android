package com.localbuzz.app.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.validation.OnboardingValidation
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionalDetailsScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    OnboardingStepScaffold(
        step = OnboardingStep.OPTIONAL_DETAILS,
        title = "Anything else?",
        subtitle = "These help us personalize your experience. Both are completely optional and never shown publicly.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Column {
            Text(text = "Date of birth", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            TextButton(onClick = { showDatePicker = true }) {
                Text(uiState.dateOfBirth.ifBlank { "Choose a date" })
            }
            if (uiState.dateOfBirth.isNotBlank() &&
                !OnboardingValidation.isValidDateOfBirth(uiState.dateOfBirth)
            ) {
                Text(
                    text = "That doesn't look like a valid date of birth.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (uiState.dateOfBirth.isNotBlank()) {
                TextButton(onClick = { onAction(OnboardingUiAction.DateOfBirthChanged("")) }) {
                    Text("Prefer not to say")
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(text = "Gender", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 140.dp)) {
                items(items = GenderOption.entries, key = { it.id }) { option ->
                    FilterChip(
                        selected = uiState.gender == option,
                        onClick = {
                            onAction(OnboardingUiAction.GenderSelected(if (uiState.gender == option) null else option))
                        },
                        label = { Text(option.displayName) },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            if (uiState.gender == GenderOption.CUSTOM) {
                LocalBuzzTextField(
                    value = uiState.customGenderText,
                    onValueChange = { onAction(OnboardingUiAction.CustomGenderTextChanged(it)) },
                    label = "Custom gender",
                    errorText = if (!OnboardingValidation.isValidCustomGenderText(uiState.customGenderText)) {
                        "Keep it under 40 characters."
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val iso = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        onAction(OnboardingUiAction.DateOfBirthChanged(iso))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
