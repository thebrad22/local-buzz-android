package com.localbuzz.app.feature.home.component

import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.SourceType

/** Human-readable card text for domain enums that don't carry display
 * strings themselves (kept out of `domain/model` so the domain layer stays
 * free of presentation concerns). */
fun EventCategory.toDisplayLabel(): String = when (this) {
    EventCategory.FOOD -> "Food"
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
    EventCategory.OTHER, EventCategory.UNKNOWN -> "Event"
}

val VERIFIED_EVENT_STATUSES: Set<EventVerificationStatus> = setOf(
    EventVerificationStatus.BUSINESS_VERIFIED,
    EventVerificationStatus.ADMIN_VERIFIED,
    EventVerificationStatus.SOURCE_BACKED,
)

/** Never hides source status — `APP_SPEC.md`: "do not hide event-source
 * status." Shown alongside (not instead of) the verified badge. */
fun SourceType.toSourceLabel(): String? = when (this) {
    SourceType.BUSINESS -> null // the organizer/business name already covers this; no extra badge needed.
    SourceType.ADMIN -> "Added by LocalBuzz"
    SourceType.EXTERNAL -> "From an external source"
    SourceType.USER_SUBMITTED -> "Submitted by a user"
    SourceType.UNKNOWN -> null
}
