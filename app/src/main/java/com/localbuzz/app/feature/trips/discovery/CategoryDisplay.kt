package com.localbuzz.app.feature.trips.discovery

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
