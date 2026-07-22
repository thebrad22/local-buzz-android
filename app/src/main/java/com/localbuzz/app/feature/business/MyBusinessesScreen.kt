package com.localbuzz.app.feature.business

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun MyBusinessesScreen(
    onNavigateBack: () -> Unit,
    onRegisterBusiness: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "My businesses", onNavigateBack = onNavigateBack) },
    ) { padding ->
        EmptyState(
            title = "You don't manage any businesses yet",
            description = "Register your business to publish events, specials, and reach nearby " +
                "customers. Verification and content tools arrive in the business management phase.",
            icon = Icons.Filled.Storefront,
            primaryActionLabel = "Register a business",
            onPrimaryAction = onRegisterBusiness,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MyBusinessesScreenPreview() {
    LocalBuzzTheme {
        MyBusinessesScreen(onNavigateBack = {}, onRegisterBusiness = {})
    }
}
