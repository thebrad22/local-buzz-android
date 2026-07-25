package com.localbuzz.app.feature.home.model

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.Special

/**
 * A single card in one of Home's feed sections — wraps whichever domain
 * entity it represents plus the two things every section/card needs that
 * aren't part of the entity itself: distance from the active discovery
 * location, and whether it's a sponsored placement. [Business] has no
 * `sponsored` field server-side (see `Business.kt`), so [BusinessItem]
 * is never sponsored.
 */
sealed interface FeedItem {
    val distanceMiles: Double
    val sponsored: Boolean

    /** A stable identity for list keys / dedup, independent of section. */
    val feedItemId: String

    data class EventItem(
        val event: Event,
        override val distanceMiles: Double,
        override val sponsored: Boolean,
    ) : FeedItem {
        override val feedItemId: String get() = "event_${event.id}"
    }

    data class SpecialItem(
        val special: Special,
        override val distanceMiles: Double,
        override val sponsored: Boolean,
        /** Best-effort join against the same refresh's nearby-businesses
         * batch (`Special` has no embedded business name) — null when the
         * special's business wasn't in that batch. See `HOME_FEED.md`'s
         * known limitations. */
        val businessName: String? = null,
        val isBusinessVerified: Boolean = false,
    ) : FeedItem {
        override val feedItemId: String get() = "special_${special.id}"
    }

    data class BusinessItem(
        val business: Business,
        override val distanceMiles: Double,
    ) : FeedItem {
        override val sponsored: Boolean get() = false
        override val feedItemId: String get() = "business_${business.id}"
    }
}
