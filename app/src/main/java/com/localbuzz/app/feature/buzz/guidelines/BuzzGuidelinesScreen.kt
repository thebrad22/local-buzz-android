package com.localbuzz.app.feature.buzz.guidelines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

private data class GuidelineItem(val title: String, val body: String)

private val GUIDELINES = listOf(
    GuidelineItem("Be kind and keep it local", "The Buzz is for your neighbors — keep the conversation friendly and relevant to your area."),
    GuidelineItem("No harassment or hate", "Personal attacks, threats, and hateful language aren't allowed and will be removed."),
    GuidelineItem("No spam or scams", "Don't post repetitive content, unsolicited promotions, or anything designed to defraud others."),
    GuidelineItem("Protect your privacy", "Avoid sharing your own or anyone else's phone number, address, or other personal information."),
    GuidelineItem("Keep it legal and safe", "Don't post explicit content or anything that references violence."),
    GuidelineItem("Reports are reviewed", "Every report is reviewed by our team. Messages may be hidden automatically pending review."),
)

/** Static screen — `BuzzRoutes.Guidelines`, reached from the channel header. */
@Composable
fun BuzzGuidelinesScreen(onNavigateBack: () -> Unit) {
    Scaffold(topBar = { LocalBuzzTopBar(title = "Community guidelines", onNavigateBack = onNavigateBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space20),
        ) {
            items(GUIDELINES) { guideline ->
                Column(verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                    Text(text = guideline.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = guideline.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
