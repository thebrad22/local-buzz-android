import Foundation

/// Category-driven SF Symbol + `PlaceholderAccent` used by `AsyncImageCard`'s
/// placeholder state on `EventCard`/`BusinessCard` — no real photo source
/// exists for Gemini-discovered listings. Ported here as a **self-contained**
/// subset of Android's `feature.trips.discovery.CategoryDisplay.kt` /
/// `feature.business.discovery.CategoryDisplay.kt` (icon+accent mapping
/// only — the rest of those files is Chunk 9/Chunk 8 territory and out of
/// scope here). Deliberately named distinctly from those Kotlin files' iOS
/// ports to avoid a symbol collision when Chunk 9/Chunk 8 port the full
/// discovery packages later — those chunks should reuse these functions
/// rather than redefine them.
enum HomeCategoryIcon {
    static func forEventCategory(_ category: EventCategory) -> String {
        switch category {
        case .food: return "fork.knife"
        case .liveMusic: return "music.note"
        case .nightlife: return "moon.stars.fill"
        case .sports: return "sportscourt.fill"
        case .family: return "figure.2.and.child.holdinghands"
        case .outdoors: return "figure.walk"
        case .artsCulture: return "paintpalette.fill"
        case .shopping: return "bag.fill"
        case .community: return "person.3.fill"
        case .festival: return "party.popper.fill"
        case .wellness: return "leaf.fill"
        case .travel: return "airplane"
        case .other, .unknown: return "calendar"
        }
    }

    static func accentForEventCategory(_ category: EventCategory) -> PlaceholderAccent {
        switch category {
        case .food, .nightlife, .festival: return .primary
        case .sports, .outdoors, .wellness, .community: return .secondary
        case .liveMusic, .family, .artsCulture, .shopping, .travel: return .tertiary
        case .other, .unknown: return .neutral
        }
    }

    /// Fallback taxonomy for a `Business.category` free-text value that
    /// doesn't match any `EventCategory` — mirrors Android's discovery-only
    /// business category vocabulary (`restaurant`, `cafe`, ...).
    static func forBusinessCategory(_ category: String) -> String {
        switch category {
        case "restaurant": return "fork.knife"
        case "cafe": return "cup.and.saucer.fill"
        case "retail": return "bag.fill"
        case "nightlife": return "moon.stars.fill"
        case "service": return "storefront.fill"
        case "fitness": return "figure.run"
        case "arts_culture": return "paintpalette.fill"
        case "outdoors": return "tree.fill"
        case "lodging": return "bed.double.fill"
        default: return "storefront.fill"
        }
    }

    static func accentForBusinessCategory(_ category: String) -> PlaceholderAccent {
        switch category {
        case "restaurant", "cafe", "nightlife": return .primary
        case "fitness", "outdoors": return .secondary
        case "retail", "arts_culture", "lodging": return .tertiary
        default: return .neutral
        }
    }

    /// Mirrors `BusinessCard.kt`'s two-taxonomy fallback: try the registered
    /// `EventCategory` vocabulary first (the richer icon set), then the
    /// discovery-only vocabulary.
    static func forBusiness(category: String) -> String {
        let asEventCategory = EventCategory.fromValue(category)
        if asEventCategory != .unknown, asEventCategory != .other {
            return forEventCategory(asEventCategory)
        }
        return forBusinessCategory(category)
    }

    static func accentForBusiness(category: String) -> PlaceholderAccent {
        let asEventCategory = EventCategory.fromValue(category)
        if asEventCategory != .unknown, asEventCategory != .other {
            return accentForEventCategory(asEventCategory)
        }
        return accentForBusinessCategory(category)
    }
}
