package com.localbuzz.app.feature.admin.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.usecase.admin.FeaturableEntityType

@Composable
fun ContentRoute(
    onNavigateBack: () -> Unit,
    viewModel: ContentViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = { LocalBuzzTopBar(title = "Content", onNavigateBack = onNavigateBack) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            Text("Feature or unfeature an event, special, or business", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                FeaturableEntityType.entries.forEach { type ->
                    FilterChip(
                        selected = uiState.entityType == type,
                        onClick = { viewModel.onEntityTypeChanged(type) },
                        label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            OutlinedTextField(
                value = uiState.entityId,
                onValueChange = viewModel::onEntityIdChanged,
                label = { Text("Entity ID") },
                modifier = Modifier.fillMaxWidth(),
            )
            uiState.resultMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            uiState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryButton(text = "Feature", onClick = { viewModel.setFeatured(true) }, isLoading = uiState.isSubmitting)
            SecondaryButton(text = "Unfeature", onClick = { viewModel.setFeatured(false) }, enabled = !uiState.isSubmitting)
        }
    }
}
