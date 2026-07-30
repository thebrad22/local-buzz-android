import Foundation

enum SavedTab: CaseIterable {
    case events, specials, businesses

    var label: String {
        switch self {
        case .events: return "Events"
        case .specials: return "Specials"
        case .businesses: return "Businesses"
        }
    }
}

enum EventSortOption: CaseIterable {
    case soonest, recentlySaved, nearest
    var label: String {
        switch self {
        case .soonest: return "Soonest"
        case .recentlySaved: return "Recently saved"
        case .nearest: return "Nearest"
        }
    }
}

enum SpecialSortOption: CaseIterable {
    case expiringSoon, recentlySaved, nearest
    var label: String {
        switch self {
        case .expiringSoon: return "Expiring soon"
        case .recentlySaved: return "Recently saved"
        case .nearest: return "Nearest"
        }
    }
}

enum BusinessSortOption: CaseIterable {
    case recentlySaved, nearest, name
    var label: String {
        switch self {
        case .recentlySaved: return "Recently saved"
        case .nearest: return "Nearest"
        case .name: return "Name"
        }
    }
}

/// One resolved row for the saved list — `.unavailable` covers both "removed
/// entirely" and "no longer readable" (`DETAIL_SCREENS.md`: cancelled/expired
/// content stays readable and is flagged by its own screen, so reaching
/// `.unavailable` here means the document is gone or off-limits, not just
/// cancelled/expired). Mirrors Android's `SavedEntry`.
enum SavedEntry {
    case event(savedItem: SavedItem, event: Event, distanceMiles: Double?)
    case special(savedItem: SavedItem, special: Special, businessName: String?, distanceMiles: Double?)
    case business(savedItem: SavedItem, business: Business, distanceMiles: Double?)
    case unavailable(savedItem: SavedItem)

    var savedItem: SavedItem {
        switch self {
        case .event(let item, _, _), .special(let item, _, _, _), .business(let item, _, _), .unavailable(let item):
            return item
        }
    }

    var distanceMiles: Double? {
        switch self {
        case .event(_, _, let d), .special(_, _, _, let d), .business(_, _, let d): return d
        case .unavailable: return nil
        }
    }
}

struct SavedUiState {
    var isLoading = true
    var selectedTab: SavedTab = .events
    var eventSort: EventSortOption = .soonest
    var specialSort: SpecialSortOption = .expiringSoon
    var businessSort: BusinessSortOption = .recentlySaved
    var events: [SavedEntry] = []
    var specials: [SavedEntry] = []
    var businesses: [SavedEntry] = []
    var pendingUnsaveIds: Set<String> = []
    var errorMessage: String?
    var transientMessage: String?

    var currentList: [SavedEntry] {
        switch selectedTab {
        case .events: return events
        case .specials: return specials
        case .businesses: return businesses
        }
    }
}

enum SavedUiAction {
    case selectTab(SavedTab)
    case changeEventSort(EventSortOption)
    case changeSpecialSort(SpecialSortOption)
    case changeBusinessSort(BusinessSortOption)
    case unsave(SavedEntry)
    case retry
    case transientMessageShown
}
