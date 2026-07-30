package com.localbuzz.app.feature.business.discovery.component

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryVerificationStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import com.localbuzz.app.feature.business.discovery.businessDiscoveryCategoryAccent
import com.localbuzz.app.feature.business.discovery.businessDiscoveryCategoryDisplayName
import com.localbuzz.app.feature.business.discovery.businessDiscoveryCategoryIcon
import com.localbuzz.app.feature.business.discovery.discoveryOpenStateLabel

/** This feature's own mandated wording — plain-language, never a raw score, never a real LocalBuzz verification claim (`APP_SPEC.md` §6.5; mirrors `feature/trips/discovery/component/DiscoveredEventCard.kt`'s own `VerificationStatusText`). [isPositive] tells the caller whether to render this as a confirmation vs. a warning, never inferred from string content. */
data class BusinessVerificationStatusText(val text: String, val isPositive: Boolean)

@Composable
fun BusinessDiscoveryVerificationStatus.statusText(): BusinessVerificationStatusText = when (this) {
    BusinessDiscoveryVerificationStatus.SOURCE_CONFIRMED -> BusinessVerificationStatusText(stringResource(R.string.business_discovery_status_source_confirmed), isPositive = true)
    BusinessDiscoveryVerificationStatus.PARTIAL_INFORMATION -> BusinessVerificationStatusText(stringResource(R.string.business_discovery_status_partial_information), isPositive = false)
    BusinessDiscoveryVerificationStatus.LOW_CONFIDENCE -> BusinessVerificationStatusText(stringResource(R.string.business_discovery_status_low_confidence), isPositive = false)
    BusinessDiscoveryVerificationStatus.UNKNOWN -> BusinessVerificationStatusText(stringResource(R.string.business_discovery_status_partial_information), isPositive = false)
}

@Composable
fun DiscoveredBusinessCard(
    candidate: DiscoveredBusinessCandidate,
    onViewDetails: () -> Unit,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column {
            AsyncImageCard(
                contentDescription = candidate.name,
                placeholderIcon = businessDiscoveryCategoryIcon(candidate.category),
                accent = businessDiscoveryCategoryAccent(candidate.category),
            )
            Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                Text(text = candidate.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                candidate.address?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

                candidate.category?.let {
                    Row(horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
                        AssistChip(onClick = {}, enabled = false, label = { Text(businessDiscoveryCategoryDisplayName(it)) })
                    }
                }

                discoveryOpenStateLabel(candidate.hours)?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4),
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = LocalBuzzDimens.space4))
                    Text(
                        text = "${stringResource(R.string.business_discovery_information_from_source)}: ${candidate.sourceName}",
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
                    SecondaryButton(text = "View Details", onClick = onViewDetails, modifier = Modifier.weight(1f))
                    PrimaryButton(text = "Claim this business", onClick = onClaim, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
