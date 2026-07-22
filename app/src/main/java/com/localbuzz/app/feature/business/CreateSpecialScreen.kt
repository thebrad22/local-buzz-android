package com.localbuzz.app.feature.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun CreateSpecialScreen(onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Create special", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            Text(
                text = "The special form (title, description, discount/offer details, valid " +
                    "date range, recurrence, image) arrives in the business management phase.",
                style = MaterialTheme.typography.bodyMedium,
            )
            PrimaryButton(text = "Save special", onClick = {}, enabled = false)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateSpecialScreenPreview() {
    LocalBuzzTheme {
        CreateSpecialScreen(onNavigateBack = {})
    }
}
