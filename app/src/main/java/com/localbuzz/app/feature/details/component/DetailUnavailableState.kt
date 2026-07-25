package com.localbuzz.app.feature.details.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import androidx.compose.ui.tooling.preview.Preview

/**
 * A genuinely different state from [com.localbuzz.app.core.designsystem.component.ErrorState]
 * (a retryable network/backend failure) or `EmptyState` (a query with no
 * results): this specific document is gone, was never published, or the
 * signed-in user simply can't see it — retrying the same read would fail
 * the same way (`DETAIL_SCREENS.md`). Every detail/report/saved-items
 * screen reaches this from the same handful of causes:
 * `DomainError.NotFound` (deleted/removed), `DomainError.PermissionDenied`
 * (draft/suspended/unauthorized), or a locally-known "removed" saved-item
 * marker.
 */
@Composable
fun DetailUnavailableState(
    modifier: Modifier = Modifier,
    title: String = "This item is no longer available",
    description: String = "It may have been removed, or you may not have permission to view it.",
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
) {
    EmptyState(
        title = title,
        description = description,
        icon = LocalBuzzIcons.Unavailable,
        primaryActionLabel = primaryActionLabel,
        onPrimaryAction = onPrimaryAction,
        modifier = modifier
            .fillMaxSize()
            .padding(LocalBuzzDimens.space16),
    )
}

@Preview(showBackground = true)
@Composable
private fun DetailUnavailableStatePreview() {
    LocalBuzzTheme {
        DetailUnavailableState(primaryActionLabel = "Remove from saved", onPrimaryAction = {})
    }
}
