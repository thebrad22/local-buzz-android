import Foundation

/// Human-readable labels/icons for `EventCategory` — this feature's own
/// category chips (`GEMINI_EVENT_DISCOVERY.md`); no shared label mapping
/// exists elsewhere in the codebase to reuse. Mirrors Android's
/// `CategoryDisplay.kt`.
extension EventCategory {
    var discoveryDisplayName: String {
        switch self {
        case .food: return "Food & Drink"
        case .liveMusic: return "Live Music"
        case .nightlife: return "Nightlife"
        case .sports: return "Sports"
        case .family: return "Family"
        case .outdoors: return "Outdoors"
        case .artsCulture: return "Arts & Culture"
        case .shopping: return "Shopping"
        case .community: return "Community"
        case .festival: return "Festival"
        case .wellness: return "Wellness"
        case .travel: return "Travel"
        case .other, .unknown: return "Other"
        }
    }

    /// No real photo source exists for discovered events (grounded text
    /// search, not an image API) — a category-specific SF Symbol stands in
    /// for one via `AsyncImageCard`'s placeholder mode.
    var discoveryIcon: String {
        switch self {
        case .food: return "fork.knife"
        case .liveMusic: return "music.note"
        case .nightlife: return "moon.stars"
        case .sports: return "sportscourt"
        case .family: return "figure.2.and.child.holdinghands"
        case .outdoors: return "figure.walk"
        case .artsCulture: return "paintpalette"
        case .shopping: return "bag"
        case .community: return "person.3"
        case .festival: return "party.popper"
        case .wellness: return "leaf"
        case .travel: return "airplane"
        case .other, .unknown: return "calendar"
        }
    }

    var discoveryAccent: PlaceholderAccent {
        switch self {
        case .food, .nightlife, .festival: return .primary
        case .sports, .outdoors, .wellness, .community: return .secondary
        case .liveMusic, .family, .artsCulture, .shopping, .travel: return .tertiary
        case .other, .unknown: return .neutral
        }
    }
}

extension Optional where Wrapped == EventCategory {
    var discoveryIcon: String { self?.discoveryIcon ?? "calendar" }
    var discoveryAccent: PlaceholderAccent { self?.discoveryAccent ?? .neutral }
}

/// Selectable categories for the discovery filter UI — every real category
/// except `.unknown` (a parse fallback, never a user-facing choice).
let discoverySelectableCategories: [EventCategory] = EventCategory.allCases.filter { $0 != .unknown }

let discoveryRadiusOptionsMiles: [Double] = [10.0, 25.0, 50.0, 100.0]
