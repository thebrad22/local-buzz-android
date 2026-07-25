package com.localbuzz.app.feature.trips.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.feature.trips.TripCardUiModel
import java.time.format.DateTimeFormatter

private val CARD_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

/** No real cover-image upload exists in this chunk (no Storage-upload flow was in scope) — a deterministic color tile keyed off the destination text stands in for "cover image" (`APP_SPEC.md` §4.4). */
@Composable
fun TripCard(model: TripCardUiModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val trip = model.trip
    Card(modifier = modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            CoverTile(trip)
            Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Text(text = trip.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (model.hasConflict) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "This trip has a scheduling conflict",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (!trip.destinationLabel.isNullOrBlank()) {
                    Text(text = trip.destinationLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "${trip.startDate.format(CARD_DATE_FORMAT)} – ${trip.endDate.format(CARD_DATE_FORMAT)}, ${trip.endDate.year}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (model.nextActivityLabel != null) {
                    Text(
                        text = "Next: ${model.nextActivityLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (model.totalDayCount > 0) {
                    val progress = (model.plannedDayCount.toFloat() / model.totalDayCount.toFloat()).coerceIn(0f, 1f)
                    Text(
                        text = "${model.plannedDayCount} of ${model.totalDayCount} day(s) planned • ${model.itemCount} item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                if (model.isFromCache) {
                    Text(text = "Showing saved information", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CoverTile(trip: Trip) {
    val hue = (trip.destinationLabel ?: trip.name).hashCode().let { Math.floorMod(it, 360) }
    val color = androidx.compose.ui.graphics.Color.hsv(hue.toFloat(), 0.35f, 0.85f)
    Surface(color = color, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(LocalBuzzDimens.space16),
            horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f), modifier = Modifier.size(LocalBuzzDimens.iconSizeMedium)) {}
            Text(
                text = (trip.destinationLabel ?: trip.name).take(2).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = LocalBuzzDimens.space4),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TripCardPreview() {
    LocalBuzzTheme {
        TripCard(
            model = TripCardUiModel(
                trip = Trip(
                    id = "1", schemaVersion = 1, ownerUid = "u1", name = "Weekend in Denver",
                    destinationLabel = "Denver, CO", destinationGeo = null, destinationGeohash = null,
                    destinationCity = "Denver", destinationState = "CO", destinationCountry = "US",
                    timezone = "America/Denver", startDate = java.time.LocalDate.now(), endDate = java.time.LocalDate.now().plusDays(2),
                    interests = emptyList(), travelerType = null, budget = null,
                    pace = com.localbuzz.app.domain.model.TripPace.BALANCED,
                    transportMode = com.localbuzz.app.domain.model.TransportMode.MIXED,
                    status = com.localbuzz.app.domain.model.TripStatus.ACTIVE, createdAt = null, updatedAt = null,
                ),
                itemCount = 5, plannedDayCount = 2, totalDayCount = 3, nextActivityLabel = "Rooftop dinner", hasConflict = true, isFromCache = false,
            ),
            onClick = {},
        )
    }
}
