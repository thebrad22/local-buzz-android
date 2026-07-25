package com.localbuzz.app.core.itinerary

import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.domain.model.TripItem

/** Distance (miles) from one item to the next within a single day's ordered list. `null` when either endpoint has no coordinates — never guessed. */
data class ItinerarySegment(val fromItemId: String, val toItemId: String, val distanceMiles: Double?)

/**
 * Straight-line (Haversine) distance between consecutive geolocated items in
 * a day's itinerary — deliberately never presented as driving/transit time
 * (no routing provider is configured in this chunk).
 */
object ItineraryDistanceCalculator {

    fun computeDaySegments(dayItemsInOrder: List<TripItem>): List<ItinerarySegment> =
        dayItemsInOrder.zipWithNext().map { (from, to) ->
            val distance = if (from.geo != null && to.geo != null) {
                GeoDistance.haversineDistanceMiles(from.geo.latitude, from.geo.longitude, to.geo.latitude, to.geo.longitude)
            } else {
                null
            }
            ItinerarySegment(from.id, to.id, distance)
        }
}
