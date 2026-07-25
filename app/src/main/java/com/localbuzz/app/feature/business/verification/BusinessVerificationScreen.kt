package com.localbuzz.app.feature.business.verification

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus

@Composable
fun BusinessVerificationScreen(
    onNavigateBack: () -> Unit,
    onSubmitted: () -> Unit,
    viewModel: BusinessVerificationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.didSubmit) {
        onSubmitted()
        return
    }

    Scaffold(topBar = { LocalBuzzTopBar(title = androidx.compose.ui.res.stringResource(com.localbuzz.app.R.string.business_verification_title), onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(message = "Couldn't load verification status.", onRetry = { viewModel.onAction(BusinessVerificationAction.Retry) }, modifier = Modifier.padding(padding))
            else -> VerificationForm(uiState = uiState, onAction = viewModel::onAction, modifier = Modifier.padding(padding).fillMaxSize())
        }
    }
}

@Composable
private fun VerificationForm(uiState: BusinessVerificationUiState, onAction: (BusinessVerificationAction) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            onAction(BusinessVerificationAction.DocumentSelected(uri.toString(), mimeType))
        }
    }

    Column(modifier = modifier.padding(16.dp)) {
        Text(text = statusLabel(uiState.currentStatus), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))

        if (uiState.currentStatus == BusinessVerificationStatus.VERIFIED || uiState.currentStatus == BusinessVerificationStatus.PENDING) {
            Text(text = "A verification request is already in progress or complete.", style = MaterialTheme.typography.bodyMedium)
            return
        }

        Text(text = "Verification method", style = MaterialTheme.typography.titleSmall)
        listOf(
            BusinessVerificationRequestMethod.DOMAIN_EMAIL to "Business-domain email",
            BusinessVerificationRequestMethod.PHONE to "Phone",
            BusinessVerificationRequestMethod.DOCUMENT to "Proof document",
            BusinessVerificationRequestMethod.MANUAL to "Manual review",
        ).forEach { (method, label) ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(selected = uiState.selectedMethod == method, onClick = { onAction(BusinessVerificationAction.MethodSelected(method)) })
                Text(text = label)
            }
        }

        Spacer(Modifier.height(12.dp))
        when (uiState.selectedMethod) {
            BusinessVerificationRequestMethod.DOMAIN_EMAIL -> LocalBuzzTextField(value = uiState.businessEmail, onValueChange = { onAction(BusinessVerificationAction.BusinessEmailChanged(it)) }, label = "Business email")
            BusinessVerificationRequestMethod.PHONE -> LocalBuzzTextField(value = uiState.businessPhone, onValueChange = { onAction(BusinessVerificationAction.BusinessPhoneChanged(it)) }, label = "Business phone")
            BusinessVerificationRequestMethod.DOCUMENT -> Column {
                SecondaryButton(text = if (uiState.documentLocalUri == null) "Attach document" else "Replace document", onClick = { pickDocument.launch("*/*") }, fullWidth = false)
                if (uiState.documentLocalUri != null) {
                    Text(text = "Document attached", style = MaterialTheme.typography.bodySmall)
                    SecondaryButton(text = "Remove", onClick = { onAction(BusinessVerificationAction.RemoveDocument) }, fullWidth = false)
                }
                uiState.documentUploadProgress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
            }
            BusinessVerificationRequestMethod.MANUAL, BusinessVerificationRequestMethod.UNKNOWN -> Unit
        }

        Spacer(Modifier.height(12.dp))
        LocalBuzzTextField(value = uiState.notes, onValueChange = { onAction(BusinessVerificationAction.NotesChanged(it)) }, label = "Notes (optional)", singleLine = false)

        if (uiState.fieldErrors.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            uiState.fieldErrors.forEach { Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Spacer(Modifier.height(16.dp))
        PrimaryButton(text = "Submit for verification", onClick = { onAction(BusinessVerificationAction.Submit) }, isLoading = uiState.isSubmitting, modifier = Modifier.fillMaxWidth())
    }
}

private fun statusLabel(status: BusinessVerificationStatus): String = when (status) {
    BusinessVerificationStatus.UNVERIFIED -> "Unverified"
    BusinessVerificationStatus.PENDING -> "Pending review"
    BusinessVerificationStatus.VERIFIED -> "Verified"
    BusinessVerificationStatus.REJECTED -> "Rejected — you may resubmit"
    BusinessVerificationStatus.SUSPENDED -> "Suspended"
    BusinessVerificationStatus.UNKNOWN -> "Unknown"
}
