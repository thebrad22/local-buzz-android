package com.localbuzz.app.feature.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

/** Placeholder for name/category/address/description/contact/hours/logo
 * (APP_SPEC.md §4.5). Submitting is intentionally disabled — see the
 * supporting text — since there's no Firestore `businesses` write yet. */
@Composable
fun RegisterBusinessScreen(onNavigateBack: () -> Unit) {
    var name by remember { mutableStateOf("") }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Register your business", onNavigateBack = onNavigateBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space16),
        ) {
            Text(
                text = "This form previews the fields business registration will collect. " +
                    "Submitting connects to Firestore in the business management phase.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LocalBuzzTextField(value = name, onValueChange = { name = it }, label = "Business name")
            PrimaryButton(
                text = "Submit for review",
                onClick = {},
                enabled = false,
            )
            Text(
                text = "Submitting will be enabled once business registration is wired up.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RegisterBusinessScreenPreview() {
    LocalBuzzTheme {
        RegisterBusinessScreen(onNavigateBack = {})
    }
}
