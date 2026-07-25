package com.localbuzz.app.feature.home.model

import com.localbuzz.app.domain.model.EventCategory

/**
 * Home's category chip row — a UI-facing taxonomy distinct from
 * [EventCategory] (the event-only backend enum) and from
 * `core.model.Category` (Explore's own client-side taxonomy, left untouched
 * by this chunk). Maps each chip to the stable backend filter it applies,
 * per `APP_SPEC.md`'s Home chip-to-ID table.
 */
enum class HomeCategoryChip(
    val id: String,
    val displayName: String,
    /** Non-null only for chips that map onto a single [EventCategory] — used
     * as a server-side equality filter for event queries. */
    val eventCategory: EventCategory?,
) {
    ALL("all", "All", null),
    EVENTS("events", "Events", null),
    SPECIALS("specials", "Specials", null),
    FOOD("food", "Food", EventCategory.FOOD),
    MUSIC("live_music", "Music", EventCategory.LIVE_MUSIC),
    FAMILY("family", "Family", EventCategory.FAMILY),
    SPORTS("sports", "Sports", EventCategory.SPORTS),
    OUTDOORS("outdoors", "Outdoors", EventCategory.OUTDOORS),
    COMMUNITY("community", "Community", EventCategory.COMMUNITY),
    ;

    /** True for the category chips (Food/Music/.../Community) that also
     * restrict which sections are relevant — as opposed to [ALL]/[EVENTS]/
     * [SPECIALS], which are entity-type-level toggles, not a category. */
    val isCategoryFilter: Boolean get() = eventCategory != null

    /**
     * Best-effort equality filter against [com.localbuzz.app.domain.model.Business.category],
     * a free-form string field (no enforced enum yet — see `HOME_FEED.md`'s
     * known limitations). Only applied for the six real category chips.
     */
    val businessCategoryFilter: String? get() = if (isCategoryFilter) id else null

    // Section-visibility/entity-type-mix rules for the two entity-type
    // chips — see `HOME_FEED.md`'s category-chip section for the full
    // rationale. Category chips (Food/Music/...) never hide a section,
    // only [EVENTS]/[SPECIALS] do, since they assert an entity-type focus
    // the other sections' content doesn't match.
    val hidesTodayWeekendSections: Boolean get() = this == SPECIALS
    val hidesSpecialsSection: Boolean get() = this == EVENTS
    val hidesNewBusinessesSection: Boolean get() = this == EVENTS || this == SPECIALS
    val includeEventsInRecommended: Boolean get() = this != SPECIALS
    val includeSpecialsInRecommended: Boolean get() = this != EVENTS
    val includeBusinessesInRecommended: Boolean get() = this != EVENTS && this != SPECIALS

    companion object {
        fun fromId(id: String?): HomeCategoryChip = entries.firstOrNull { it.id == id } ?: ALL
    }
}
