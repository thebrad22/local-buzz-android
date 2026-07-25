package com.localbuzz.app.feature.account.editprofile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.GenderOption
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun EditProfileRoute(
    onNavigateBack: () -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.saveSucceeded) {
        if (uiState.saveSucceeded) onNavigateBack()
    }

    EditProfileScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileScreen(
    uiState: EditProfileUiState,
    onAction: (EditProfileUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAction(EditProfileUiAction.PhotoSelected(uri.toString()))
    }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Edit profile", onNavigateBack = onNavigateBack) }) { padding ->
        if (uiState.isLoading) {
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
            val photoToShow = uiState.pendingLocalPhotoUri ?: uiState.photoUrl
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(96.dp)
                        .clickable { pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                ) {
                    if (photoToShow.isNullOrBlank()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(imageVector = Icons.Filled.AddAPhoto, contentDescription = "Choose a profile photo")
                        }
                    } else {
                        SubcomposeAsyncImage(
                            model = photoToShow,
                            contentDescription = "Your profile photo",
                            modifier = Modifier.clip(CircleShape),
                            error = { Icon(imageVector = Icons.Filled.Person, contentDescription = null) },
                        )
                    }
                }
            }
            if (uiState.photoUploadProgress != null) {
                LinearProgressIndicator(
                    progress = { uiState.photoUploadProgress },
                    modifier = Modifier.fillMaxWidth().padding(top = LocalBuzzDimens.space8),
                )
            }
            if (!photoToShow.isNullOrBlank()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { onAction(EditProfileUiAction.PhotoRemoved) }) { Text("Remove photo") }
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            LocalBuzzTextField(
                value = uiState.displayName,
                onValueChange = { onAction(EditProfileUiAction.DisplayNameChanged(it)) },
                label = "Display name",
                errorText = uiState.displayNameError,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            LocalBuzzTextField(
                value = uiState.bio,
                onValueChange = { onAction(EditProfileUiAction.BioChanged(it)) },
                label = "Bio",
                supportingText = "${uiState.bio.length}/280",
                errorText = uiState.bioError,
                singleLine = false,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            LocalBuzzTextField(
                value = uiState.approximateAreaLabel,
                onValueChange = { onAction(EditProfileUiAction.AreaLabelChanged(it)) },
                label = "Approximate area",
                placeholder = "e.g. Downtown Denver",
            )

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(text = "Date of birth (private, never shown publicly)", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            TextButton(onClick = { showDatePicker = true }) {
                Text(uiState.dateOfBirth.ifBlank { "Choose a date" })
            }
            if (uiState.dateOfBirth.isNotBlank()) {
                TextButton(onClick = { onAction(EditProfileUiAction.DateOfBirthChanged("")) }) {
                    Text("Clear")
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Text(text = "Gender (private, never shown publicly)", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 140.dp), modifier = Modifier.height(120.dp)) {
                items(items = GenderOption.entries, key = { it.id }) { option ->
                    FilterChip(
                        selected = uiState.gender == option,
                        onClick = { onAction(EditProfileUiAction.GenderSelected(if (uiState.gender == option) null else option)) },
                        label = { Text(option.displayName) },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            if (uiState.gender == GenderOption.CUSTOM) {
                LocalBuzzTextField(
                    value = uiState.customGenderText,
                    onValueChange = { onAction(EditProfileUiAction.CustomGenderTextChanged(it)) },
                    label = "Custom gender",
                )
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = LocalBuzzDimens.space8),
                )
            }
            PrimaryButton(
                text = "Save",
                onClick = { onAction(EditProfileUiAction.Save) },
                enabled = uiState.canSave,
                isLoading = uiState.isSaving,
            )
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            TextButton(onClick = onNavigateBack, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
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
                        onAction(EditProfileUiAction.DateOfBirthChanged(iso))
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

@Preview(showBackground = true)
@Composable
private fun EditProfileScreenPreview() {
    LocalBuzzTheme {
        EditProfileScreen(
            uiState = EditProfileUiState(isLoading = false, displayName = "Jordan", bio = "Local food lover"),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
