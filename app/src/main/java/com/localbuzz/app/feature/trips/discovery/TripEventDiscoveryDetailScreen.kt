package com.localbuzz.app.feature.trips.discovery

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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.feature.trips.discovery.component.statusText
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full detail for one candidate — never exposes raw model reasoning/chain
 * of thought (brief: only the structured, validated fields ever reach this
 * screen; there is no free-text "why" from Gemini anywhere in this
 * contract).
 */
@Composable
fun TripEventDiscoveryDetailScreen(
    candidate: DiscoveredEventCandidate?,
    alreadySaved: Boolean,
    isSaving: Boolean,
    transientMessage: String?,
    onTransientMessageShown: () -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(transientMessage) {
        transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onTransientMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { LocalBuzzTopBar(title = "Event Details", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (candidate == null) {
            ErrorState(message = "We couldn't find that event anymore.", onRetry = onNavigateBack, modifier = Modifier.padding(padding))
            return@Scaffold
        }

        val context = LocalContext.current
        val zone = candidate.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        val zoned = candidate.startAt.atZone(zone)
        val endZoned = candidate.endAt?.atZone(zone)
        val dateTimeText = zoned.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy 'at' h:mm a")) +
            (endZoned?.let { " – ${it.format(DateTimeFormatter.ofPattern("h:mm a"))}" } ?: "")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            AsyncImageCard(
                contentDescription = candidate.title,
                placeholderIcon = candidate.category.discoveryIcon(),
                accent = candidate.category.discoveryAccent(),
            )

            Text(text = candidate.title, style = MaterialTheme.typography.headlineSmall)

            val status = candidate.verificationStatus.statusText()
            Text(
                text = status.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.isPositive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.discovery_verify_before_traveling),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            DetailRow(label = "Date and time", value = dateTimeText)
            candidate.timezone?.let { DetailRow(label = "Timezone", value = it) }
            DetailRow(label = "Venue", value = candidate.venueName ?: missingFieldText())
            DetailRow(label = "Address", value = candidate.address ?: missingFieldText())
            DetailRow(label = "Organizer", value = candidate.organizerName ?: missingFieldText())
            DetailRow(label = "Price", value = candidate.displayCost ?: missingFieldText())
            candidate.description?.let {
                HorizontalDivider()
                Text(text = "Description", style = MaterialTheme.typography.titleSmall)
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }

            HorizontalDivider()
            Text(text = stringResource(R.string.discovery_information_from_source), style = MaterialTheme.typography.titleSmall)
            DetailRow(label = "Source", value = candidate.sourceName)
            DetailRow(
                label = "Retrieved",
                value = candidate.sourceRetrievedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
            )
            if (SafeUrl.isSafe(candidate.sourceUrl)) {
                SecondaryButton(text = "View Original Source", onClick = { ExternalIntents.launchWebsite(context, candidate.sourceUrl) })
            }
            candidate.ticketUrl?.takeIf { SafeUrl.isSafe(it) }?.let { ticketUrl ->
                SecondaryButton(text = "View Tickets", onClick = { ExternalIntents.launchWebsite(context, ticketUrl) })
            }

            PrimaryButton(
                text = if (alreadySaved) "Saved to Trip" else "Save to Trip",
                onClick = onSave,
                enabled = !alreadySaved && !isSaving,
                isLoading = isSaving,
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
private fun TripEventDiscoveryDetailScreenPreview() {
    LocalBuzzTheme {
        TripEventDiscoveryDetailScreen(
            candidate = null,
            alreadySaved = false,
            isSaving = false,
            transientMessage = null,
            onTransientMessageShown = {},
            onSave = {},
            onNavigateBack = {},
        )
    }
}
