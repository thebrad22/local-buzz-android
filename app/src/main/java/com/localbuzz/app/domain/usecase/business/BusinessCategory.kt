package com.localbuzz.app.domain.usecase.business

/**
 * Registration-form category taxonomy for [com.localbuzz.app.domain.model.Business.category],
 * which remains a free-form `String` on the domain model (unchanged —
 * `domain/model/Business.kt` isn't in this chunk's owned file set). This
 * enum exists purely so the registration/edit UI offers a fixed picker
 * instead of free text, and — critically — reuses the *exact* string
 * vocabulary [com.localbuzz.app.domain.model.EventCategory] already uses
 * (`food`, `live_music`, ...), because that's the same vocabulary Home's
 * category chips send as the `category` filter to
 * `BusinessRepository.queryActiveBusinessesNear` (see `HOME_FEED.md` §9 and
 * `PROJECT_STATE.md` decision #38, both of which flag "no enforced taxonomy
 * yet" as a gap this chunk should close). Writing one of these values into
 * `Business.category` makes a business actually match a Home category chip
 * for the first time — a wholly new taxonomy with different string values
 * would leave that match just as broken as free text. See
 * `BUSINESS_MANAGEMENT.md` for the full writeup of this decision.
 */
enum class BusinessCategory(val value: String, val displayName: String) {
    FOOD("food", "Food & Dining"),
    LIVE_MUSIC("live_music", "Live Music"),
    NIGHTLIFE("nightlife", "Nightlife"),
    SPORTS("sports", "Sports & Recreation"),
    FAMILY("family", "Family"),
    OUTDOORS("outdoors", "Outdoors"),
    ARTS_CULTURE("arts_culture", "Arts & Culture"),
    SHOPPING("shopping", "Shopping & Retail"),
    COMMUNITY("community", "Community"),
    FESTIVAL("festival", "Festival & Events"),
    WELLNESS("wellness", "Health & Wellness"),
    TRAVEL("travel", "Travel & Lodging"),
    OTHER("other", "Other");

    companion object {
        fun fromValue(value: String?): BusinessCategory? = entries.firstOrNull { it.value == value }
    }
}
