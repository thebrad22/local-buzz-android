import Foundation

/// Home's category chip row — a UI-facing taxonomy distinct from
/// `EventCategory` (the event-only backend enum) and from Explore's own
/// client-side taxonomy, left untouched by this chunk. Maps each chip to the
/// stable backend filter it applies, per `APP_SPEC.md`'s Home chip-to-ID
/// table. Mirrors Android's `feature.home.model.HomeCategoryChip`.
enum HomeCategoryChip: CaseIterable {
    case all, events, specials, food, music, family, sports, outdoors, community

    var id: String {
        switch self {
        case .all: return "all"
        case .events: return "events"
        case .specials: return "specials"
        case .food: return "food"
        case .music: return "live_music"
        case .family: return "family"
        case .sports: return "sports"
        case .outdoors: return "outdoors"
        case .community: return "community"
        }
    }

    var displayName: String {
        switch self {
        case .all: return "All"
        case .events: return "Events"
        case .specials: return "Specials"
        case .food: return "Food"
        case .music: return "Music"
        case .family: return "Family"
        case .sports: return "Sports"
        case .outdoors: return "Outdoors"
        case .community: return "Community"
        }
    }

    /// Non-nil only for chips that map onto a single `EventCategory` — used
    /// as a server-side equality filter for event queries.
    var eventCategory: EventCategory? {
        switch self {
        case .food: return .food
        case .music: return .liveMusic
        case .family: return .family
        case .sports: return .sports
        case .outdoors: return .outdoors
        case .community: return .community
        default: return nil
        }
    }

    /// True for the category chips (Food/Music/.../Community) that also
    /// restrict which sections are relevant — as opposed to `.all`/`.events`/
    /// `.specials`, which are entity-type-level toggles, not a category.
    var isCategoryFilter: Bool { eventCategory != nil }

    /// Best-effort equality filter against `Business.category`, a free-form
    /// string field (no enforced enum yet — see `HOME_FEED.md`'s known
    /// limitations). Only applied for the six real category chips.
    var businessCategoryFilter: String? { isCategoryFilter ? id : nil }

    // Section-visibility/entity-type-mix rules for the two entity-type
    // chips — see `HOME_FEED.md`'s category-chip section for the full
    // rationale. Category chips (Food/Music/...) never hide a section, only
    // `.events`/`.specials` do, since they assert an entity-type focus the
    // other sections' content doesn't match.
    var hidesTodayWeekendSections: Bool { self == .specials }
    var hidesSpecialsSection: Bool { self == .events }
    var hidesNewBusinessesSection: Bool { self == .events || self == .specials }
    var includeEventsInRecommended: Bool { self != .specials }
    var includeSpecialsInRecommended: Bool { self != .events }
    var includeBusinessesInRecommended: Bool { self != .events && self != .specials }

    static func fromId(_ id: String?) -> HomeCategoryChip {
        allCases.first { $0.id == id } ?? .all
    }
}
