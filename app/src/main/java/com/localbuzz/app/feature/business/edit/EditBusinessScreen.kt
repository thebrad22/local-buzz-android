package com.localbuzz.app.feature.business.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.feature.business.register.SocialPlatform

@Composable
fun EditBusinessScreen(
    onNavigateBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EditBusinessViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.didSave) {
        onSaved()
        return
    }

    Scaffold(topBar = { LocalBuzzTopBar(title = "Edit Business", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(message = "Couldn't load this business.", onRetry = { viewModel.onAction(EditBusinessAction.Retry) }, modifier = Modifier.padding(padding))
            else -> EditBusinessForm(uiState = uiState, onAction = viewModel::onAction, modifier = Modifier.padding(padding).fillMaxSize())
        }
    }
}

@Composable
private fun EditBusinessForm(uiState: EditBusinessUiState, onAction: (EditBusinessAction) -> Unit, modifier: Modifier) {
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAction(EditBusinessAction.LogoSelected(uri.toString())) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAction(EditBusinessAction.CoverSelected(uri.toString())) }

    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(text = "Identity", style = MaterialTheme.typography.titleMedium)
        LocalBuzzTextField(value = uiState.name, onValueChange = { onAction(EditBusinessAction.NameChanged(it)) }, label = "Business name")
        LocalBuzzTextField(value = uiState.description, onValueChange = { onAction(EditBusinessAction.DescriptionChanged(it)) }, label = "Description", singleLine = false)

        Spacer(Modifier.height(16.dp))
        Text(text = "Contact", style = MaterialTheme.typography.titleMedium)
        LocalBuzzTextField(value = uiState.email, onValueChange = { onAction(EditBusinessAction.EmailChanged(it)) }, label = "Email")
        LocalBuzzTextField(value = uiState.phone, onValueChange = { onAction(EditBusinessAction.PhoneChanged(it)) }, label = "Phone")
        LocalBuzzTextField(value = uiState.websiteUrl, onValueChange = { onAction(EditBusinessAction.WebsiteChanged(it)) }, label = "Website")
        LocalBuzzTextField(value = uiState.socialLinks.facebook.orEmpty(), onValueChange = { onAction(EditBusinessAction.SocialLinkChanged(SocialPlatform.FACEBOOK, it)) }, label = "Facebook")
        LocalBuzzTextField(value = uiState.socialLinks.instagram.orEmpty(), onValueChange = { onAction(EditBusinessAction.SocialLinkChanged(SocialPlatform.INSTAGRAM, it)) }, label = "Instagram")

        Spacer(Modifier.height(16.dp))
        Text(text = "Location", style = MaterialTheme.typography.titleMedium)
        LocalBuzzTextField(value = uiState.addressLine1, onValueChange = { onAction(EditBusinessAction.AddressLine1Changed(it)) }, label = "Address line 1")
        LocalBuzzTextField(value = uiState.city, onValueChange = { onAction(EditBusinessAction.CityChanged(it)) }, label = "City")
        LocalBuzzTextField(value = uiState.state, onValueChange = { onAction(EditBusinessAction.StateChanged(it)) }, label = "State or region")
        LocalBuzzTextField(value = uiState.postalCode, onValueChange = { onAction(EditBusinessAction.PostalCodeChanged(it)) }, label = "Postal code")
        LocalBuzzTextField(value = uiState.country, onValueChange = { onAction(EditBusinessAction.CountryChanged(it)) }, label = "Country")

        Spacer(Modifier.height(16.dp))
        Text(text = "Hours", style = MaterialTheme.typography.titleMedium)
        BusinessHours.WEEKDAYS.forEach { day ->
            val dayHours = uiState.weeklyHours[day] ?: return@forEach
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(text = day.replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f))
                Text(text = "Closed")
                Checkbox(checked = dayHours.closed, onCheckedChange = { onAction(EditBusinessAction.ToggleDayClosed(day)) })
            }
            if (!dayHours.closed) {
                dayHours.intervals.forEachIndexed { index, interval ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalBuzzTextField(value = interval.opensAt, onValueChange = { onAction(EditBusinessAction.UpdateInterval(day, index, it, interval.closesAt)) }, label = "Opens", modifier = Modifier.weight(1f))
                        LocalBuzzTextField(value = interval.closesAt, onValueChange = { onAction(EditBusinessAction.UpdateInterval(day, index, interval.opensAt, it)) }, label = "Closes", modifier = Modifier.weight(1f))
                        SecondaryButton(text = "Remove", onClick = { onAction(EditBusinessAction.RemoveInterval(day, index)) }, fullWidth = false)
                    }
                }
                SecondaryButton(text = "Add interval", onClick = { onAction(EditBusinessAction.AddInterval(day)) }, fullWidth = false)
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(text = "Images", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = "Change logo", onClick = { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, fullWidth = false)
            if (uiState.logoUrl != null) SecondaryButton(text = "Remove logo", onClick = { onAction(EditBusinessAction.RemoveLogo) }, fullWidth = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = "Change cover", onClick = { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, fullWidth = false)
            if (uiState.coverImageUrl != null) SecondaryButton(text = "Remove cover", onClick = { onAction(EditBusinessAction.RemoveCover) }, fullWidth = false)
        }

        if (uiState.fieldErrors.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            uiState.fieldErrors.forEach { Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Spacer(Modifier.height(16.dp))
        PrimaryButton(text = "Save changes", onClick = { onAction(EditBusinessAction.Save) }, isLoading = uiState.isSaving, modifier = Modifier.fillMaxWidth())
    }
}
