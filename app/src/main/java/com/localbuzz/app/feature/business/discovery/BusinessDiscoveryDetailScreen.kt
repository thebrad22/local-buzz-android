package com.localbuzz.app.feature.business.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.localbuzz.app.R
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.common.SafeUrl
import com.localbuzz.app.core.designsystem.component.AsyncImageCard
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import com.localbuzz.app.feature.business.discovery.component.statusText
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full detail for one candidate — never exposes raw model reasoning/chain
 * of thought; only the structured, validated fields ever reach this screen.
 * "Claim this business" only ever navigates to the registration wizard
 * pre-filled with these fields — it never writes to Firestore itself, and
 * the resulting business still starts `unverified`/`draft` like any other
 * registration.
 */
@Composable
fun BusinessDiscoveryDetailScreen(
    candidate: DiscoveredBusinessCandidate?,
    onClaim: (DiscoveredBusinessCandidate) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Business Details", onNavigateBack = onNavigateBack) },
    ) { padding ->
        if (candidate == null) {
            ErrorState(message = "We couldn't find that business anymore.", onRetry = onNavigateBack, modifier = Modifier.padding(padding))
            return@Scaffold
        }

        val context = LocalContext.current

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            AsyncImageCard(
                contentDescription = candidate.name,
                placeholderIcon = businessDiscoveryCategoryIcon(candidate.category),
                accent = businessDiscoveryCategoryAccent(candidate.category),
            )

            Text(text = candidate.name, style = MaterialTheme.typography.headlineSmall)

            val status = candidate.verificationStatus.statusText()
            Text(
                text = status.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.isPositive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.business_discovery_verify_before_claiming),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            DetailRow(label = "Category", value = candidate.category?.let(::businessDiscoveryCategoryDisplayName) ?: missingFieldText())
            DetailRow(label = "Address", value = candidate.address ?: missingFieldText())
            DetailRow(label = "Phone", value = candidate.phone ?: missingFieldText())
            DetailRow(label = "Email", value = candidate.email ?: missingFieldText())
            DetailRow(label = "Hours", value = candidate.hours?.toDisplayText() ?: missingFieldText())
            discoveryOpenStateLabel(candidate.hours)?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            candidate.description?.let {
                HorizontalDivider()
                Text(text = "Description", style = MaterialTheme.typography.titleSmall)
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }

            HorizontalDivider()
            Text(text = stringResource(R.string.business_discovery_information_from_source), style = MaterialTheme.typography.titleSmall)
            DetailRow(label = "Source", value = candidate.sourceName)
            DetailRow(
                label = "Retrieved",
                value = candidate.sourceRetrievedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
            )
            if (SafeUrl.isSafe(candidate.sourceUrl)) {
                SecondaryButton(text = "View Original Source", onClick = { ExternalIntents.launchWebsite(context, candidate.sourceUrl) })
            }
            candidate.websiteUrl?.takeIf { SafeUrl.isSafe(it) }?.let { websiteUrl ->
                SecondaryButton(text = "Visit Website", onClick = { ExternalIntents.launchWebsite(context, websiteUrl) })
            }

            PrimaryButton(
                text = "Claim this business",
                onClick = { onClaim(candidate) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun missingFieldText() = "Not available from this source"

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true)
@Composable
private fun BusinessDiscoveryDetailScreenPreview() {
    LocalBuzzTheme {
        BusinessDiscoveryDetailScreen(
            candidate = null,
            onClaim = {},
            onNavigateBack = {},
        )
    }
}
