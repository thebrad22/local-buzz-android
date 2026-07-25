package com.localbuzz.app.feature.business.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.BusinessVerificationStatus

@Composable
fun MyBusinessesScreen(
    onNavigateBack: () -> Unit,
    onRegisterBusiness: () -> Unit,
    onManageBusiness: (String) -> Unit,
    viewModel: MyBusinessesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MyBusinessesContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onAction = { action ->
            when (action) {
                MyBusinessesAction.RegisterBusiness -> onRegisterBusiness()
                is MyBusinessesAction.ManageBusiness -> onManageBusiness(action.businessId)
                else -> viewModel.onAction(action)
            }
        },
    )
}

@Composable
private fun MyBusinessesContent(
    uiState: MyBusinessesUiState,
    onNavigateBack: () -> Unit,
    onAction: (MyBusinessesAction) -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = stringResource(R.string.business_my_businesses_title), onNavigateBack = onNavigateBack) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error == DomainError.Offline -> ErrorState(
                message = stringResource(R.string.business_offline_message),
                onRetry = { onAction(MyBusinessesAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.error != null -> ErrorState(
                message = stringResource(R.string.business_load_error_message),
                onRetry = { onAction(MyBusinessesAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.isEmpty -> EmptyState(
                title = stringResource(R.string.business_empty_title),
                description = stringResource(R.string.business_empty_description),
                icon = LocalBuzzIcons.Business,
                primaryActionLabel = stringResource(R.string.business_register_action),
                onPrimaryAction = { onAction(MyBusinessesAction.RegisterBusiness) },
                modifier = Modifier.padding(padding).fillMaxSize(),
            )
            else -> Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.businesses, key = { it.business.id }) { summary ->
                        BusinessSummaryCard(summary = summary, onClick = { onAction(MyBusinessesAction.ManageBusiness(summary.business.id)) })
                    }
                    item {
                        PrimaryButton(text = stringResource(R.string.business_register_another_action), onClick = { onAction(MyBusinessesAction.RegisterBusiness) })
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessSummaryCard(summary: BusinessSummary, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                Icon(
                    imageVector = LocalBuzzIcons.Business,
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).size(28.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = summary.business.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${summary.business.category} · ${roleLabel(summary.role)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = verificationLabel(summary.business.verificationStatus),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${summary.activeContentCount} active · ${summary.draftContentCount} drafts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun roleLabel(role: BusinessRole): String = when (role) {
    BusinessRole.OWNER -> "Owner"
    BusinessRole.MANAGER -> "Manager"
}

private fun verificationLabel(status: BusinessVerificationStatus): String = when (status) {
    BusinessVerificationStatus.UNVERIFIED -> "Unverified"
    BusinessVerificationStatus.PENDING -> "Verification pending"
    BusinessVerificationStatus.VERIFIED -> "Verified"
    BusinessVerificationStatus.REJECTED -> "Verification rejected"
    BusinessVerificationStatus.SUSPENDED -> "Suspended"
    BusinessVerificationStatus.UNKNOWN -> "Unknown"
}
