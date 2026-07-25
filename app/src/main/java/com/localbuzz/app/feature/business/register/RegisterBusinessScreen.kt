package com.localbuzz.app.feature.business.register

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.usecase.business.BusinessCategory

@Composable
fun RegisterBusinessScreen(
    onNavigateBack: () -> Unit,
    onFinished: (businessId: String) -> Unit,
    viewModel: RegisterBusinessViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.didSubmit) {
        uiState.businessId?.let { onFinished(it) }
        return
    }

    if (uiState.isLoadingDraft) {
        LoadingScreen(message = "Loading your draft…")
        return
    }

    RegisterBusinessContent(uiState = uiState, onNavigateBack = onNavigateBack, onAction = viewModel::onAction)
}

@Composable
private fun RegisterBusinessContent(
    uiState: RegisterBusinessUiState,
    onNavigateBack: () -> Unit,
    onAction: (RegisterBusinessAction) -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = androidx.compose.ui.res.stringResource(com.localbuzz.app.R.string.business_register_title), onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            LinearProgressIndicator(
                progress = { (uiState.step + 1).toFloat() / uiState.stepCount },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(text = "Step ${uiState.step + 1} of ${uiState.stepCount}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(16.dp))

            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (uiState.step) {
                    RegisterBusinessUiState.STEP_IDENTITY -> IdentityStep(uiState, onAction)
                    RegisterBusinessUiState.STEP_CONTACT -> ContactStep(uiState, onAction)
                    RegisterBusinessUiState.STEP_LOCATION -> LocationStep(uiState, onAction)
                    RegisterBusinessUiState.STEP_HOURS -> HoursStep(uiState, onAction)
                    RegisterBusinessUiState.STEP_IMAGES -> ImagesStep(uiState, onAction)
                    RegisterBusinessUiState.STEP_REVIEW -> ReviewStep(uiState, onAction)
                }
                if (uiState.stepErrors.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    uiState.stepErrors.forEach { error ->
                        Text(text = error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uiState.step > 0) {
                    SecondaryButton(text = "Back", onClick = { onAction(RegisterBusinessAction.PreviousStep) }, modifier = Modifier.weight(1f))
                }
                if (uiState.step == RegisterBusinessUiState.STEP_REVIEW) {
                    SecondaryButton(text = "Save Draft", onClick = { onAction(RegisterBusinessAction.SaveDraftAndExit) }, modifier = Modifier.weight(1f))
                    PrimaryButton(text = "Submit", onClick = { onAction(RegisterBusinessAction.Submit) }, isLoading = uiState.isSavingStep, modifier = Modifier.weight(1f))
                } else {
                    PrimaryButton(text = "Continue", onClick = { onAction(RegisterBusinessAction.NextStep) }, isLoading = uiState.isSavingStep, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun IdentityStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    Text(text = "Business identity", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
    LocalBuzzTextField(value = uiState.name, onValueChange = { onAction(RegisterBusinessAction.NameChanged(it)) }, label = "Business name")
    Spacer(Modifier.height(12.dp))
    CategoryDropdown(selected = uiState.category, onSelected = { onAction(RegisterBusinessAction.CategorySelected(it)) })
    Spacer(Modifier.height(12.dp))
    LocalBuzzTextField(value = uiState.description, onValueChange = { onAction(RegisterBusinessAction.DescriptionChanged(it)) }, label = "Description", singleLine = false)
}

@Composable
private fun CategoryDropdown(selected: BusinessCategory?, onSelected: (BusinessCategory) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        LocalBuzzTextField(
            value = selected?.displayName.orEmpty(),
            onValueChange = {},
            label = "Category",
            enabled = false,
            trailingIcon = Icons.Filled.KeyboardArrowDown,
            onTrailingIconClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().clickable { expanded = true },
        )
        Box(modifier = Modifier.wrapContentSize()) {
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                BusinessCategory.entries.forEach { category ->
                    DropdownMenuItem(text = { Text(category.displayName) }, onClick = { onSelected(category); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun ContactStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    Text(text = "Contact information", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
    LocalBuzzTextField(value = uiState.email, onValueChange = { onAction(RegisterBusinessAction.EmailChanged(it)) }, label = "Email (optional)")
    Spacer(Modifier.height(12.dp))
    LocalBuzzTextField(value = uiState.phone, onValueChange = { onAction(RegisterBusinessAction.PhoneChanged(it)) }, label = "Phone (optional)")
    Spacer(Modifier.height(12.dp))
    LocalBuzzTextField(value = uiState.websiteUrl, onValueChange = { onAction(RegisterBusinessAction.WebsiteChanged(it)) }, label = "Website (optional)")
    Spacer(Modifier.height(12.dp))
    Text(text = "Social links (optional)", style = MaterialTheme.typography.titleSmall)
    LocalBuzzTextField(value = uiState.socialLinks.facebook.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.FACEBOOK, it)) }, label = "Facebook")
    LocalBuzzTextField(value = uiState.socialLinks.instagram.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.INSTAGRAM, it)) }, label = "Instagram")
    LocalBuzzTextField(value = uiState.socialLinks.x.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.X, it)) }, label = "X")
    LocalBuzzTextField(value = uiState.socialLinks.tiktok.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.TIKTOK, it)) }, label = "TikTok")
    LocalBuzzTextField(value = uiState.socialLinks.youtube.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.YOUTUBE, it)) }, label = "YouTube")
    LocalBuzzTextField(value = uiState.socialLinks.linkedin.orEmpty(), onValueChange = { onAction(RegisterBusinessAction.SocialLinkChanged(SocialPlatform.LINKEDIN, it)) }, label = "LinkedIn")
}

@Composable
private fun LocationStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    Text(text = "Location", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
    LocalBuzzTextField(value = uiState.addressLine1, onValueChange = { onAction(RegisterBusinessAction.AddressLine1Changed(it)) }, label = "Address line 1")
    Spacer(Modifier.height(8.dp))
    LocalBuzzTextField(value = uiState.addressLine2, onValueChange = { onAction(RegisterBusinessAction.AddressLine2Changed(it)) }, label = "Address line 2 (optional)")
    Spacer(Modifier.height(8.dp))
    LocalBuzzTextField(value = uiState.city, onValueChange = { onAction(RegisterBusinessAction.CityChanged(it)) }, label = "City")
    Spacer(Modifier.height(8.dp))
    LocalBuzzTextField(value = uiState.state, onValueChange = { onAction(RegisterBusinessAction.StateChanged(it)) }, label = "State or region")
    Spacer(Modifier.height(8.dp))
    LocalBuzzTextField(value = uiState.postalCode, onValueChange = { onAction(RegisterBusinessAction.PostalCodeChanged(it)) }, label = "Postal code")
    Spacer(Modifier.height(8.dp))
    LocalBuzzTextField(value = uiState.country, onValueChange = { onAction(RegisterBusinessAction.CountryChanged(it)) }, label = "Country")
}

@Composable
private fun HoursStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    Text(text = "Hours", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
    BusinessHours.WEEKDAYS.forEach { day ->
        val dayHours = uiState.weeklyHours[day] ?: return@forEach
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(text = day.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(text = "Closed", style = MaterialTheme.typography.bodySmall)
                Checkbox(checked = dayHours.closed, onCheckedChange = { onAction(RegisterBusinessAction.ToggleDayClosed(day)) })
            }
            if (!dayHours.closed) {
                dayHours.intervals.forEachIndexed { index, interval ->
                    IntervalRow(
                        interval = interval,
                        onChange = { opensAt, closesAt -> onAction(RegisterBusinessAction.UpdateInterval(day, index, opensAt, closesAt)) },
                        onRemove = { onAction(RegisterBusinessAction.RemoveInterval(day, index)) },
                    )
                }
                SecondaryButton(text = "Add interval", onClick = { onAction(RegisterBusinessAction.AddInterval(day)) }, fullWidth = false)
                SecondaryButton(
                    text = "Copy to all days",
                    onClick = { onAction(RegisterBusinessAction.CopyToOtherDays(day, BusinessHours.WEEKDAYS.filter { it != day })) },
                    fullWidth = false,
                )
            }
        }
    }
}

@Composable
private fun IntervalRow(interval: OpeningInterval, onChange: (String, String) -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LocalBuzzTextField(value = interval.opensAt, onValueChange = { onChange(it, interval.closesAt) }, label = "Opens", modifier = Modifier.weight(1f))
        LocalBuzzTextField(value = interval.closesAt, onValueChange = { onChange(interval.opensAt, it) }, label = "Closes", modifier = Modifier.weight(1f))
        SecondaryButton(text = "Remove", onClick = onRemove, fullWidth = false)
    }
}

@Composable
private fun ImagesStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAction(RegisterBusinessAction.LogoSelected(uri.toString()))
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAction(RegisterBusinessAction.CoverSelected(uri.toString()))
    }

    Text(text = "Images", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))

    Text(text = "Logo", style = MaterialTheme.typography.titleSmall)
    ImagePickerRow(
        localUri = uiState.logoLocalUri, remoteUrl = uiState.logoRemoteUrl, uploadProgress = uiState.logoUploadProgress, uploadError = uiState.logoUploadError,
        onPick = { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemove = { onAction(RegisterBusinessAction.RemoveLogo) },
        onRetry = { onAction(RegisterBusinessAction.RetryLogoUpload) },
    )

    Spacer(Modifier.height(16.dp))
    Text(text = "Cover image", style = MaterialTheme.typography.titleSmall)
    ImagePickerRow(
        localUri = uiState.coverLocalUri, remoteUrl = uiState.coverRemoteUrl, uploadProgress = uiState.coverUploadProgress, uploadError = uiState.coverUploadError,
        onPick = { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemove = { onAction(RegisterBusinessAction.RemoveCover) },
        onRetry = { onAction(RegisterBusinessAction.RetryCoverUpload) },
    )
}

@Composable
private fun ImagePickerRow(
    localUri: String?,
    remoteUrl: String?,
    uploadProgress: Float?,
    uploadError: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
) {
    val displayUri = localUri ?: remoteUrl
    Column {
        if (displayUri != null) {
            AsyncImage(
                model = displayUri,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(120.dp),
                contentScale = ContentScale.Crop,
            )
        }
        if (uploadProgress != null) {
            LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
        }
        if (uploadError) {
            Text(text = "Upload failed.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = if (displayUri == null) "Choose image" else "Replace", onClick = onPick, fullWidth = false)
            if (uploadError) SecondaryButton(text = "Retry", onClick = onRetry, fullWidth = false)
            if (displayUri != null) SecondaryButton(text = "Remove", onClick = onRemove, fullWidth = false)
        }
    }
}

@Composable
private fun ReviewStep(uiState: RegisterBusinessUiState, onAction: (RegisterBusinessAction) -> Unit) {
    Text(text = "Review", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
    ReviewSection(title = "Identity", onEdit = { onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_IDENTITY)) }) {
        Text("${uiState.name} · ${uiState.category?.displayName.orEmpty()}")
        Text(uiState.description)
    }
    ReviewSection(title = "Contact", onEdit = { onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_CONTACT)) }) {
        Text(uiState.email.ifBlank { "No email" })
        Text(uiState.phone.ifBlank { "No phone" })
        Text(uiState.websiteUrl.ifBlank { "No website" })
    }
    ReviewSection(title = "Location", onEdit = { onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_LOCATION)) }) {
        Text("${uiState.addressLine1}, ${uiState.city}, ${uiState.state} ${uiState.postalCode}, ${uiState.country}")
    }
    ReviewSection(title = "Hours", onEdit = { onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_HOURS)) }) {
        val openDays = uiState.weeklyHours.count { !it.value.closed }
        Text("$openDays day(s) with hours set")
    }
    ReviewSection(title = "Images", onEdit = { onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_IMAGES)) }) {
        Text(if (uiState.logoRemoteUrl != null) "Logo added" else "No logo")
        Text(if (uiState.coverRemoteUrl != null) "Cover added" else "No cover")
    }
}

@Composable
private fun ReviewSection(title: String, onEdit: () -> Unit, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            SecondaryButton(text = "Edit", onClick = onEdit, fullWidth = false)
        }
        content()
    }
}
