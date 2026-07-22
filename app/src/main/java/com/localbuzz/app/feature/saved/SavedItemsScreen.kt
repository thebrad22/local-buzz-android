package com.localbuzz.app.feature.saved

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun SavedItemsScreen(onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Saved items", onNavigateBack = onNavigateBack) },
    ) { padding ->
        EmptyState(
            title = "Nothing saved yet",
            description = "Bookmark events and specials to find them here. Saving connects to " +
                "the `savedItems` collection in a later chunk.",
            icon = LocalBuzzIcons.EmptyInbox,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SavedItemsScreenPreview() {
    LocalBuzzTheme {
        SavedItemsScreen(onNavigateBack = {})
    }
}
