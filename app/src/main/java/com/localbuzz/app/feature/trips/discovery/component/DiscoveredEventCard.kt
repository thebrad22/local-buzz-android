package com.localbuzz.app.feature.trips.discovery.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import com.localbuzz.app.feature.trips.discovery.discoveryAccent
import com.localbuzz.app.feature.trips.discovery.discoveryDisplayName
import com.localbuzz.app.feature.trips.discovery.discoveryIcon
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** This chunk's brief's own mandated, exact wording — plain-language, never a raw score, never "business verified" (`APP_SPEC.md` §6.5: an externally-sourced event is never shown as business-verified). [isPositive] tells the caller whether to render this as a confirmation vs. a warning (color, icon), never inferred from string content. */
data class VerificationStatusText(val text: String, val isPositive: Boolean)

@Composable
fun EventDiscoveryVerificationStatus.statusText(): VerificationStatusText = when (this) {
    EventDiscoveryVerificationStatus.SOURCE_CONFIRMED -> VerificationStatusText(stringResource(R.string.discovery_status_source_confirmed), isPositive = true)
    EventDiscoveryVerificationStatus.PARTIAL_INFORMATION -> VerificationStatusText(stringResource(R.string.discovery_status_partial_information), isPositive = false)
    EventDiscoveryVerificationStatus.LOW_CONFIDENCE -> VerificationStatusText(stringResource(R.string.discovery_status_low_confidence), isPositive = false)
    EventDiscoveryVerificationStatus.UNKNOWN -> VerificationStatusText(stringResource(R.string.discovery_status_partial_information), isPositive = false)
}

@Composable
fun DiscoveredEventCard(
    candidate: DiscoveredEventCandidate,
    alreadySaved: Boolean,
    isSaving: Boolean,
    onVerifyDetails: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = candidate.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val zoned = candidate.startAt.atZone(zone)
    val dateTimeText = zoned.format(DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a"))

    Card(modifier = modifier.fillMaxWidth()) {
        Column {
            AsyncImageCard(
                contentDescription = candidate.title,
                placeholderIcon = candidate.category.discoveryIcon(),
                accent = candidate.category.discoveryAccent(),
            )
            Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                Text(text = candidate.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(text = dateTimeText, style = MaterialTheme.typography.bodyMedium)
                candidate.venueName?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
                candidate.address?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

                Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                    candidate.category?.let {
                        AssistChip(onClick = {}, enabled = false, label = { Text(it.discoveryDisplayName()) })
                    }
                    candidate.displayCost?.let {
                        AssistChip(onClick = {}, enabled = false, label = { Text(it) })
                    }
                }

                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4),
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = LocalBuzzDimens.space4))
                    Text(
                        text = "${stringResource(R.string.discovery_information_from_source)}: ${candidate.sourceName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val status = candidate.verificationStatus.statusText()
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.isPositive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = LocalBuzzDimens.space8),
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    SecondaryButton(text = "Verify Details", onClick = onVerifyDetails, modifier = Modifier.weight(1f))
                    PrimaryButton(
                        text = if (alreadySaved) "Saved" else "Save to Trip",
                        onClick = onSave,
                        enabled = !alreadySaved && !isSaving,
                        isLoading = isSaving,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
