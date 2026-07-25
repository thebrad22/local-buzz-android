package com.localbuzz.app.feature.business.specials

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.localbuzz.app.domain.usecase.business.ContentLifecycle

@Composable
fun SpecialEditorScreen(
    onNavigateBack: () -> Unit,
    onDeleted: () -> Unit,
    onDuplicated: (String) -> Unit,
    viewModel: SpecialEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.didDelete) {
        onDeleted()
        return
    }
    uiState.duplicatedSpecialId?.let {
        onDuplicated(it)
        return
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = if (uiState.isEditMode) "Edit Special" else "Create Special", onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(message = "Couldn't load this special.", onRetry = { viewModel.onAction(SpecialEditorAction.Retry) }, modifier = Modifier.padding(padding))
            uiState.showPreview -> SpecialPreview(uiState, onBack = { viewModel.onAction(SpecialEditorAction.TogglePreview) }, modifier = Modifier.padding(padding).fillMaxSize())
            else -> SpecialEditorForm(uiState = uiState, onAction = viewModel::onAction, modifier = Modifier.padding(padding).fillMaxSize())
        }
    }
}

@Composable
private fun SpecialEditorForm(uiState: SpecialEditorUiState, onAction: (SpecialEditorAction) -> Unit, modifier: Modifier) {
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAction(SpecialEditorAction.ImageSelected(uri.toString())) }

    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        LocalBuzzTextField(value = uiState.title, onValueChange = { onAction(SpecialEditorAction.TitleChanged(it)) }, label = "Title")
        Spacer(Modifier.height(8.dp))
        LocalBuzzTextField(value = uiState.description, onValueChange = { onAction(SpecialEditorAction.DescriptionChanged(it)) }, label = "Description", singleLine = false)

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = if (uiState.imageRemoteUrl == null) "Add image" else "Replace image", onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, fullWidth = false)
            if (uiState.imageRemoteUrl != null) SecondaryButton(text = "Remove", onClick = { onAction(SpecialEditorAction.RemoveImage) }, fullWidth = false)
        }

        Spacer(Modifier.height(16.dp))
        Text(text = "Pricing", style = MaterialTheme.typography.titleSmall)
        LocalBuzzTextField(value = uiState.originalPrice, onValueChange = { onAction(SpecialEditorAction.OriginalPriceChanged(it)) }, label = "Original price", keyboardType = KeyboardType.Decimal)
        LocalBuzzTextField(value = uiState.offerPrice, onValueChange = { onAction(SpecialEditorAction.OfferPriceChanged(it)) }, label = "Offer price", keyboardType = KeyboardType.Decimal)
        LocalBuzzTextField(value = uiState.currency, onValueChange = { onAction(SpecialEditorAction.CurrencyChanged(it)) }, label = "Currency (e.g. USD)")
        LocalBuzzTextField(value = uiState.couponCode, onValueChange = { onAction(SpecialEditorAction.CouponCodeChanged(it)) }, label = "Coupon code (optional)")
        LocalBuzzTextField(value = uiState.terms, onValueChange = { onAction(SpecialEditorAction.TermsChanged(it)) }, label = "Terms (optional)", singleLine = false)

        Spacer(Modifier.height(16.dp))
        Text(text = "Availability window", style = MaterialTheme.typography.titleSmall)
        LocalBuzzTextField(
            value = uiState.startsAtEpochSeconds?.toString().orEmpty(),
            onValueChange = { it.toLongOrNull()?.let { seconds -> onAction(SpecialEditorAction.StartsAtChanged(seconds)) } },
            label = "Starts (epoch seconds)", keyboardType = KeyboardType.Number,
        )
        LocalBuzzTextField(
            value = uiState.expiresAtEpochSeconds?.toString().orEmpty(),
            onValueChange = { it.toLongOrNull()?.let { seconds -> onAction(SpecialEditorAction.ExpiresAtChanged(seconds)) } },
            label = "Expires (epoch seconds)", keyboardType = KeyboardType.Number,
        )

        Spacer(Modifier.height(16.dp))
        Text(text = "Redemption", style = MaterialTheme.typography.titleSmall)
        LocalBuzzTextField(value = uiState.redemptionUrl, onValueChange = { onAction(SpecialEditorAction.RedemptionUrlChanged(it)) }, label = "Redemption URL (optional)")
        LocalBuzzTextField(value = uiState.redemptionInstructions, onValueChange = { onAction(SpecialEditorAction.RedemptionInstructionsChanged(it)) }, label = "Redemption instructions (optional)", singleLine = false)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(text = "In-store", modifier = Modifier.weight(1f))
            Checkbox(checked = uiState.inStore, onCheckedChange = { onAction(SpecialEditorAction.InStoreChanged(it)) })
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(text = "Online", modifier = Modifier.weight(1f))
            Checkbox(checked = uiState.online, onCheckedChange = { onAction(SpecialEditorAction.OnlineChanged(it)) })
        }
        LocalBuzzTextField(value = uiState.quantityCap, onValueChange = { onAction(SpecialEditorAction.QuantityCapChanged(it)) }, label = "Quantity cap (optional)", keyboardType = KeyboardType.Number)

        if (uiState.fieldErrors.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            uiState.fieldErrors.forEach { Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(text = "Preview", onClick = { onAction(SpecialEditorAction.TogglePreview) }, fullWidth = false)
            SecondaryButton(text = "Save Draft", onClick = { onAction(SpecialEditorAction.SaveDraft) }, fullWidth = false)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ContentLifecycle.canPublishSpecial(uiState.status)) {
                PrimaryButton(text = "Publish", onClick = { onAction(SpecialEditorAction.Publish) }, isLoading = uiState.isSaving, fullWidth = false)
            }
            if (ContentLifecycle.canUnpublishSpecial(uiState.status)) {
                SecondaryButton(text = "Unpublish", onClick = { onAction(SpecialEditorAction.Unpublish) }, fullWidth = false)
            }
            if (uiState.isEditMode && ContentLifecycle.canDuplicateSpecial(uiState.status)) {
                SecondaryButton(text = "Duplicate", onClick = { onAction(SpecialEditorAction.Duplicate) }, fullWidth = false)
            }
            if (uiState.isEditMode && ContentLifecycle.canDeleteSpecial(uiState.status)) {
                SecondaryButton(text = "Delete", onClick = { onAction(SpecialEditorAction.SoftDelete) }, fullWidth = false)
            }
        }
    }
}

@Composable
private fun SpecialPreview(uiState: SpecialEditorUiState, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(text = uiState.title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(text = uiState.description, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Text(text = "${uiState.originalPrice} -> ${uiState.offerPrice} ${uiState.currency}", style = MaterialTheme.typography.titleMedium)
        if (uiState.couponCode.isNotBlank()) Text(text = "Code: ${uiState.couponCode}", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        SecondaryButton(text = "Back to editing", onClick = onBack, fullWidth = false)
    }
}
