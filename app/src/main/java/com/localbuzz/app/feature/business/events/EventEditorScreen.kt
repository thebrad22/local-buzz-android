package com.localbuzz.app.feature.business.events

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.usecase.business.ContentLifecycle

@Composable
fun EventEditorScreen(
    onNavigateBack: () -> Unit,
    onDeleted: () -> Unit,
    onDuplicated: (String) -> Unit,
    viewModel: EventEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.didDelete) {
        onDeleted()
        return
    }
    uiState.duplicatedEventId?.let {
        onDuplicated(it)
        return
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = if (uiState.isEditMode) "Edit Event" else "Create Event", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(message = "Couldn't load this event.", onRetry = { viewModel.onAction(EventEditorAction.Retry) }, modifier = Modifier.padding(padding))
            uiState.showPreview -> EventPreview(uiState, onBack = { viewModel.onAction(EventEditorAction.TogglePreview) }, modifier = Modifier.padding(padding).fillMaxSize())
            else -> EventEditorForm(uiState = uiState, onAction = viewModel::onAction, modifier = Modifier.padding(padding).fillMaxSize())
        }
    }
}

@Composable
private fun EventEditorForm(uiState: EventEditorUiState, onAction: (EventEditorAction) -> Unit, modifier: Modifier) {
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAction(EventEditorAction.ImageSelected(uri.toString())) }

    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        LocalBuzzTextField(value = uiState.title, onValueChange = { onAction(EventEditorAction.TitleChanged(it)) }, label = "Title")
        Spacer(Modifier.height(8.dp))
        CategoryDropdown(selected = uiState.category, onSelected = { onAction(EventEditorAction.CategorySelected(it)) })
        Spacer(Modifier.height(8.dp))
        LocalBuzzTextField(value = uiState.description, onValueChange = { onAction(EventEditorAction.DescriptionChanged(it)) }, label = "Description", singleLine = false)

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = if (uiState.imageRemoteUrl == null) "Add image" else "Replace image", onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, fullWidth = false)
            if (uiState.imageRemoteUrl != null) SecondaryButton(text = "Remove", onClick = { onAction(EventEditorAction.RemoveImage) }, fullWidth = false)
        }

        Spacer(Modifier.height(16.dp))
        Text(text = "Venue & location", style = MaterialTheme.typography.titleSmall)
        LocalBuzzTextField(value = uiState.venueName, onValueChange = { onAction(EventEditorAction.VenueChanged(it)) }, label = "Venue name")
        LocalBuzzTextField(value = uiState.addressLine1, onValueChange = { onAction(EventEditorAction.AddressLine1Changed(it)) }, label = "Address")
        LocalBuzzTextField(value = uiState.city, onValueChange = { onAction(EventEditorAction.CityChanged(it)) }, label = "City")
        LocalBuzzTextField(value = uiState.state, onValueChange = { onAction(EventEditorAction.StateChanged(it)) }, label = "State")
        LocalBuzzTextField(value = uiState.postalCode, onValueChange = { onAction(EventEditorAction.PostalCodeChanged(it)) }, label = "Postal code")
        LocalBuzzTextField(value = uiState.country, onValueChange = { onAction(EventEditorAction.CountryChanged(it)) }, label = "Country")
        LocalBuzzTextField(value = uiState.timezone, onValueChange = { onAction(EventEditorAction.TimezoneChanged(it)) }, label = "Timezone (IANA, e.g. America/Denver)")

        Spacer(Modifier.height(16.dp))
        Text(text = "Date & time", style = MaterialTheme.typography.titleSmall)
        LocalBuzzTextField(
            value = uiState.startAtEpochSeconds?.toString().orEmpty(),
            onValueChange = { it.toLongOrNull()?.let { seconds -> onAction(EventEditorAction.StartAtChanged(seconds)) } },
            label = "Start (epoch seconds)", keyboardType = KeyboardType.Number,
        )
        LocalBuzzTextField(
            value = uiState.endAtEpochSeconds?.toString().orEmpty(),
            onValueChange = { onAction(EventEditorAction.EndAtChanged(it.toLongOrNull())) },
            label = "End (epoch seconds, optional)", keyboardType = KeyboardType.Number,
        )
        LocalBuzzTextField(value = uiState.recurrence, onValueChange = { onAction(EventEditorAction.RecurrenceChanged(it)) }, label = "Recurrence (optional, e.g. \"every Tuesday\")")

        Spacer(Modifier.height(16.dp))
        Text(text = "Cost", style = MaterialTheme.typography.titleSmall)
        CostType.entries.filter { it != CostType.UNKNOWN }.forEach { type ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(selected = uiState.costType == type, onClick = { onAction(EventEditorAction.CostTypeSelected(type)) })
                Text(text = type.value)
            }
        }
        if (uiState.costType == CostType.FIXED || uiState.costType == CostType.RANGE) {
            LocalBuzzTextField(value = uiState.minPrice, onValueChange = { onAction(EventEditorAction.MinPriceChanged(it)) }, label = "Minimum price", keyboardType = KeyboardType.Decimal)
        }
        if (uiState.costType == CostType.RANGE) {
            LocalBuzzTextField(value = uiState.maxPrice, onValueChange = { onAction(EventEditorAction.MaxPriceChanged(it)) }, label = "Maximum price", keyboardType = KeyboardType.Decimal)
            LocalBuzzTextField(value = uiState.currency, onValueChange = { onAction(EventEditorAction.CurrencyChanged(it)) }, label = "Currency (e.g. USD)")
        }

        Spacer(Modifier.height(16.dp))
        LocalBuzzTextField(value = uiState.ticketUrl, onValueChange = { onAction(EventEditorAction.TicketUrlChanged(it)) }, label = "Ticket URL (optional)")
        LocalBuzzTextField(value = uiState.capacity, onValueChange = { onAction(EventEditorAction.CapacityChanged(it)) }, label = "Capacity (optional)", keyboardType = KeyboardType.Number)
        LocalBuzzTextField(value = uiState.ageRestriction, onValueChange = { onAction(EventEditorAction.AgeRestrictionChanged(it)) }, label = "Age restriction (optional)")
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(text = "Family-friendly", modifier = Modifier.weight(1f))
            Checkbox(checked = uiState.familyFriendly, onCheckedChange = { onAction(EventEditorAction.FamilyFriendlyChanged(it)) })
        }

        if (uiState.fieldErrors.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            uiState.fieldErrors.forEach { Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = "Preview", onClick = { onAction(EventEditorAction.TogglePreview) }, fullWidth = false)
            SecondaryButton(text = "Save Draft", onClick = { onAction(EventEditorAction.SaveDraft) }, fullWidth = false)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ContentLifecycle.canPublishEvent(uiState.status)) {
                PrimaryButton(text = "Publish", onClick = { onAction(EventEditorAction.Publish) }, isLoading = uiState.isSaving, fullWidth = false)
            }
            if (ContentLifecycle.canUnpublishEvent(uiState.status)) {
                SecondaryButton(text = "Unpublish", onClick = { onAction(EventEditorAction.Unpublish) }, fullWidth = false)
            }
            if (uiState.isEditMode && ContentLifecycle.canDuplicateEvent(uiState.status)) {
                SecondaryButton(text = "Duplicate", onClick = { onAction(EventEditorAction.Duplicate) }, fullWidth = false)
            }
            if (uiState.isEditMode && ContentLifecycle.canDeleteEvent(uiState.status)) {
                SecondaryButton(text = "Delete", onClick = { onAction(EventEditorAction.SoftDelete) }, fullWidth = false)
            }
        }
    }
}

@Composable
private fun CategoryDropdown(selected: EventCategory, onSelected: (EventCategory) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        SecondaryButton(text = "Category: ${selected.value}", onClick = { expanded = true }, fullWidth = false)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            EventCategory.entries.filter { it != EventCategory.UNKNOWN }.forEach { category ->
                DropdownMenuItem(text = { Text(category.value) }, onClick = { onSelected(category); expanded = false })
            }
        }
    }
}

@Composable
private fun EventPreview(uiState: EventEditorUiState, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(text = uiState.title, style = MaterialTheme.typography.headlineSmall)
        Text(text = uiState.category.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(text = uiState.description, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Text(text = uiState.venueName, style = MaterialTheme.typography.bodyMedium)
        Text(text = "${uiState.city}, ${uiState.state}", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        SecondaryButton(text = "Back to editing", onClick = onBack, fullWidth = false)
    }
}
