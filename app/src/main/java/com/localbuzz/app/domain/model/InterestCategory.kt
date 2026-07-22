package com.localbuzz.app.domain.model

/**
 * Onboarding's interest-preference taxonomy — stable IDs persisted in
 * [PrivateProfile.interests] (never a translated display string, per
 * APP_SPEC.md). Deliberately a separate taxonomy from [EventCategory]:
 * interests describe what a *user* likes (a fixed preference list this
 * chunk's onboarding UI needs), while `EventCategory` tags what a piece of
 * content *is* — the two may diverge over time (e.g. `EventCategory.OTHER`
 * has no interest-preference equivalent).
 */
enum class InterestCategory(val id: String, val displayName: String) {
    FOOD_AND_DRINK("food_drink", "Food and Drink"),
    LIVE_MUSIC("live_music", "Live Music"),
    NIGHTLIFE("nightlife", "Nightlife"),
    SPORTS("sports", "Sports"),
    FAMILY("family", "Family"),
    OUTDOORS("outdoors", "Outdoors"),
    ARTS_CULTURE("arts_culture", "Arts and Culture"),
    SHOPPING("shopping", "Shopping"),
    COMMUNITY("community", "Community"),
    FESTIVALS("festivals", "Festivals"),
    WELLNESS("wellness", "Wellness"),
    TRAVEL("travel", "Travel"),
    ;

    companion object {
        fun fromId(id: String): InterestCategory? = entries.firstOrNull { it.id == id }
    }
}
