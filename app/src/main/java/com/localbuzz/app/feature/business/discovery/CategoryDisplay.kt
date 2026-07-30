package com.localbuzz.app.feature.business.discovery

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector
import com.localbuzz.app.core.designsystem.component.PlaceholderAccent
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessHours
import com.localbuzz.app.feature.home.format.BusinessHoursCalculator
import com.localbuzz.app.feature.home.format.BusinessOpenState
import java.time.Clock
import java.time.ZoneId

/**
 * The discovery-specific category taxonomy (mirrors
 * `functions`'s `BUSINESS_DISCOVERY_CATEGORIES`) and its human-readable
 * labels — this feature's own category chips, same reasoning as
 * `feature/trips/discovery/CategoryDisplay.kt`: no shared label mapping
 * exists elsewhere in the codebase to reuse, since a registered
 * [com.localbuzz.app.domain.model.Business.category] is itself just a
 * free-text string, not tied to any fixed enum.
 */
val DISCOVERY_BUSINESS_CATEGORIES: List<String> = listOf(
    "restaurant", "cafe", "retail", "nightlife", "service",
    "fitness", "arts_culture", "outdoors", "lodging", "other",
)

fun businessDiscoveryCategoryDisplayName(category: String): String = when (category) {
    "restaurant" -> "Restaurant"
    "cafe" -> "Cafe"
    "retail" -> "Retail"
    "nightlife" -> "Nightlife"
    "service" -> "Service"
    "fitness" -> "Fitness"
    "arts_culture" -> "Arts & Culture"
    "outdoors" -> "Outdoors"
    "lodging" -> "Lodging"
    else -> "Other"
}

val DISCOVERY_RADIUS_OPTIONS_MILES: List<Double> = listOf(10.0, 25.0, 50.0, 100.0)

/** No real photo source exists for discovered businesses (see [com.localbuzz.app.core.designsystem.component.AsyncImageCard]'s doc comment) -- a category-specific icon stands in for one on the discovery results/detail screens instead of a blank image glyph. */
fun businessDiscoveryCategoryIcon(category: String?): ImageVector = when (category) {
    "restaurant" -> Icons.Filled.Restaurant
    "cafe" -> Icons.Filled.LocalCafe
    "retail" -> Icons.Filled.Storefront
    "nightlife" -> Icons.Filled.Nightlife
    "service" -> Icons.Filled.Store
    "fitness" -> Icons.Filled.FitnessCenter
    "arts_culture" -> Icons.Filled.Palette
    "outdoors" -> Icons.Filled.Park
    "lodging" -> Icons.Filled.Hotel
    else -> Icons.Filled.Store
}

/** Purely a visual grouping for [com.localbuzz.app.core.designsystem.component.AsyncImageCard]'s placeholder tint -- gives a feed of discovery cards some color variety instead of every card sharing one flat gray box. */
fun businessDiscoveryCategoryAccent(category: String?): PlaceholderAccent = when (category) {
    "restaurant", "cafe", "nightlife" -> PlaceholderAccent.PRIMARY
    "fitness", "outdoors" -> PlaceholderAccent.SECONDARY
    "retail", "arts_culture", "lodging" -> PlaceholderAccent.TERTIARY
    else -> PlaceholderAccent.NEUTRAL
}

/**
 * Live open/closed label for a discovered candidate's Gemini-stated [hours],
 * resolved in the device's own zone the same lossy way
 * [com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl]
 * resolves it when publishing (see [DiscoveredBusinessHours]'s doc comment)
 * -- reuses [BusinessHoursCalculator] rather than re-deriving open/closed
 * logic a second time. `null` when there's no hours data or today's state
 * can't be determined, so the caller simply omits the line instead of
 * guessing.
 */
fun discoveryOpenStateLabel(hours: DiscoveredBusinessHours?, clock: Clock = Clock.systemDefaultZone()): String? {
    if (hours == null || hours.weekly.isEmpty()) return null
    val businessHours = BusinessHours(
        timezone = ZoneId.systemDefault().id,
        weekly = hours.weekly.mapValues { (_, day) ->
            DayHours(closed = day.closed, intervals = day.intervals.map { OpeningInterval(it.opensAt, it.closesAt) })
        },
    )
    return when (BusinessHoursCalculator.currentState(businessHours, clock)) {
        BusinessOpenState.OPEN -> "Open now"
        BusinessOpenState.CLOSED -> "Closed now"
        BusinessOpenState.HOURS_UNAVAILABLE -> null
    }
}

private val WEEKDAY_LABELS = mapOf(
    "monday" to "Mon", "tuesday" to "Tue", "wednesday" to "Wed", "thursday" to "Thu",
    "friday" to "Fri", "saturday" to "Sat", "sunday" to "Sun",
)

/** One line per day the source actually stated, in weekday order -- days it never mentioned are simply absent, never shown as "closed" (see [DiscoveredBusinessHours]'s doc comment for why that distinction matters). */
fun DiscoveredBusinessHours.toDisplayText(): String =
    WEEKDAY_LABELS.entries.mapNotNull { (key, label) ->
        val day = weekly[key] ?: return@mapNotNull null
        val hoursText = if (day.closed || day.intervals.isEmpty()) {
            "Closed"
        } else {
            day.intervals.joinToString(", ") { "${it.opensAt}–${it.closesAt}" }
        }
        "$label: $hoursText"
    }.joinToString("\n")
