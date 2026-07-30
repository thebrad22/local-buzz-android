package com.localbuzz.app.feature.trips.discovery

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Sports
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector
import com.localbuzz.app.core.designsystem.component.PlaceholderAccent
import com.localbuzz.app.domain.model.EventCategory

/** Human-readable labels for [EventCategory] — this feature's own category chips (`GEMINI_EVENT_DISCOVERY.md`); no shared label mapping exists elsewhere in the codebase to reuse. */
fun EventCategory.discoveryDisplayName(): String = when (this) {
    EventCategory.FOOD -> "Food & Drink"
    EventCategory.LIVE_MUSIC -> "Live Music"
    EventCategory.NIGHTLIFE -> "Nightlife"
    EventCategory.SPORTS -> "Sports"
    EventCategory.FAMILY -> "Family"
    EventCategory.OUTDOORS -> "Outdoors"
    EventCategory.ARTS_CULTURE -> "Arts & Culture"
    EventCategory.SHOPPING -> "Shopping"
    EventCategory.COMMUNITY -> "Community"
    EventCategory.FESTIVAL -> "Festival"
    EventCategory.WELLNESS -> "Wellness"
    EventCategory.TRAVEL -> "Travel"
    EventCategory.OTHER -> "Other"
    EventCategory.UNKNOWN -> "Other"
}

/** Selectable categories for the discovery filter UI — every real category except [EventCategory.UNKNOWN] (a parse fallback, never a user-facing choice). */
val DISCOVERY_SELECTABLE_CATEGORIES: List<EventCategory> = EventCategory.entries.filter { it != EventCategory.UNKNOWN }

val DISCOVERY_RADIUS_OPTIONS_MILES: List<Double> = listOf(10.0, 25.0, 50.0, 100.0)

/** No real photo source exists for discovered events (see [com.localbuzz.app.core.designsystem.component.AsyncImageCard]'s doc comment) -- a category-specific icon stands in for one on the discovery results/detail screens instead of a blank image glyph. */
fun EventCategory?.discoveryIcon(): ImageVector = when (this) {
    EventCategory.FOOD -> Icons.Filled.Restaurant
    EventCategory.LIVE_MUSIC -> Icons.Filled.MusicNote
    EventCategory.NIGHTLIFE -> Icons.Filled.Nightlife
    EventCategory.SPORTS -> Icons.Filled.Sports
    EventCategory.FAMILY -> Icons.Filled.FamilyRestroom
    EventCategory.OUTDOORS -> Icons.AutoMirrored.Filled.DirectionsWalk
    EventCategory.ARTS_CULTURE -> Icons.Filled.Palette
    EventCategory.SHOPPING -> Icons.Filled.Storefront
    EventCategory.COMMUNITY -> Icons.Filled.Groups
    EventCategory.FESTIVAL -> Icons.Filled.Celebration
    EventCategory.WELLNESS -> Icons.Filled.Spa
    EventCategory.TRAVEL -> Icons.Filled.Flight
    EventCategory.OTHER, EventCategory.UNKNOWN, null -> Icons.Filled.Event
}

/** Purely a visual grouping for [com.localbuzz.app.core.designsystem.component.AsyncImageCard]'s placeholder tint -- gives a feed of event cards some color variety instead of every card sharing one flat gray box. */
fun EventCategory?.discoveryAccent(): PlaceholderAccent = when (this) {
    EventCategory.FOOD, EventCategory.NIGHTLIFE, EventCategory.FESTIVAL -> PlaceholderAccent.PRIMARY
    EventCategory.SPORTS, EventCategory.OUTDOORS, EventCategory.WELLNESS, EventCategory.COMMUNITY -> PlaceholderAccent.SECONDARY
    EventCategory.LIVE_MUSIC, EventCategory.FAMILY, EventCategory.ARTS_CULTURE, EventCategory.SHOPPING, EventCategory.TRAVEL -> PlaceholderAccent.TERTIARY
    EventCategory.OTHER, EventCategory.UNKNOWN, null -> PlaceholderAccent.NEUTRAL
}
