package com.localbuzz.app.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

/**
 * A single, opt-in prompt at the bottom of Explore's results list --
 * deliberately not merged into `FeedItem`'s sort/filter/relevance pipeline
 * (that pipeline only knows about the three real Firestore-backed
 * collections; teaching it a fourth, quota-limited, on-demand-only source
 * would be a much larger change than this feature needs). Tapping it opens
 * `feature/business/discovery/`'s own flow, seeded from Explore's current
 * location -- one explicit tap, never an auto-fired web search on every
 * keystroke (which would exhaust the 5-25/day quota immediately).
 */
@Composable
fun ExploreDiscoverBusinessesPrompt(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            Text(text = "Can't find it?", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Search the web for local businesses that aren't on LocalBuzz yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(text = "Discover businesses", onClick = onClick)
        }
    }
}
