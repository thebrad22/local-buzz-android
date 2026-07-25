package com.localbuzz.app.feature.account.interests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun InterestsRoute(
    onNavigateBack: () -> Unit,
    viewModel: InterestsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.saveSucceeded) {
        if (uiState.saveSucceeded) onNavigateBack()
    }
    InterestsScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun InterestsScreen(
    uiState: InterestsUiState,
    onAction: (InterestsUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar(title = "Interests", onNavigateBack = onNavigateBack)
        },
    ) { padding ->
        if (uiState.isLoading) {
            LoadingScreen(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SectionHeader(title = "What are you into?", subtitle = "Feeds your Home recommendations. Pick as many as you like.")
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16)) {
                TextButton(onClick = { onAction(InterestsUiAction.SelectAll) }) { Text("Select all") }
                TextButton(onClick = { onAction(InterestsUiAction.ClearAll) }) { Text("Clear all") }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier.weight(1f).padding(horizontal = LocalBuzzDimens.space8),
            ) {
                items(uiState.allCategories, key = { it.id }) { category ->
                    FilterChip(
                        selected = category.id in uiState.selectedIds,
                        onClick = { onAction(InterestsUiAction.Toggled(category)) },
                        label = { Text(category.displayName) },
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(LocalBuzzDimens.space16),
                )
            }
            Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
                PrimaryButton(text = "Save", onClick = { onAction(InterestsUiAction.Save) }, isLoading = uiState.isSaving, enabled = uiState.canSave)
                TextButton(onClick = onNavigateBack, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun InterestsScreenPreview() {
    LocalBuzzTheme {
        InterestsScreen(uiState = InterestsUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
