package com.localbuzz.app.feature.account.feedback

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.repository.FeedbackCategory

@Composable
fun FeedbackRoute(
    onNavigateBack: () -> Unit,
    viewModel: FeedbackViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.submitSucceeded) {
        if (uiState.submitSucceeded) onNavigateBack()
    }
    FeedbackScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

private fun FeedbackCategory.displayLabel(): String = when (this) {
    FeedbackCategory.BUG_REPORT -> "Bug report"
    FeedbackCategory.FEATURE_REQUEST -> "Feature request"
    FeedbackCategory.ACCOUNT_ISSUE -> "Account issue"
    FeedbackCategory.CONTENT_CONCERN -> "Content concern"
    FeedbackCategory.OTHER -> "Other"
}

@Composable
private fun FeedbackScreen(
    uiState: FeedbackUiState,
    onAction: (FeedbackUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(topBar = { LocalBuzzTopBar(title = "Send feedback", onNavigateBack = onNavigateBack) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(LocalBuzzDimens.space16)) {
            Text(text = "Category", style = MaterialTheme.typography.titleSmall)
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 140.dp), modifier = Modifier.height(96.dp)) {
                items(FeedbackCategory.entries, key = { it.name }) { category ->
                    FilterChip(
                        selected = uiState.category == category,
                        onClick = { onAction(FeedbackUiAction.CategorySelected(category)) },
                        label = { Text(category.displayLabel()) },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            LocalBuzzTextField(
                value = uiState.subject,
                onValueChange = { onAction(FeedbackUiAction.SubjectChanged(it)) },
                label = "Subject",
            )
            Spacer(Modifier.height(LocalBuzzDimens.space16))
            LocalBuzzTextField(
                value = uiState.details,
                onValueChange = { onAction(FeedbackUiAction.DetailsChanged(it)) },
                label = "Details",
                singleLine = false,
                supportingText = "${uiState.details.length}/2000",
            )

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = uiState.includeDiagnosticConsent,
                    onCheckedChange = { onAction(FeedbackUiAction.DiagnosticConsentChanged(it)) },
                )
                Text(
                    text = "Include my app version and build number to help diagnose this",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = LocalBuzzDimens.space8),
                )
            }
            PrimaryButton(
                text = "Submit",
                onClick = { onAction(FeedbackUiAction.Submit) },
                enabled = uiState.canSubmit,
                isLoading = uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FeedbackScreenPreview() {
    LocalBuzzTheme {
        FeedbackScreen(uiState = FeedbackUiState(), onAction = {}, onNavigateBack = {})
    }
}
