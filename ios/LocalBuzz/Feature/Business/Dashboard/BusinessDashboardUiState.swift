import Foundation

/// Mirrors Android's `ContentTab`.
enum ContentTab: CaseIterable {
    case draft, published, expired

    var label: String {
        switch self {
        case .draft: return "Draft"
        case .published: return "Published"
        case .expired: return "Expired"
        }
    }

    /// Statuses fetched for this tab's events.
    var eventStatuses: [EventStatus] {
        switch self {
        case .draft: return [.draft]
        case .published: return [.published]
        case .expired: return [.expired, .cancelled, .unpublished, .removed]
        }
    }

    /// Statuses fetched for this tab's specials.
    var specialStatuses: [SpecialStatus] {
        switch self {
        case .draft: return [.draft]
        case .published: return [.published]
        case .expired: return [.expired, .unpublished, .removed]
        }
    }
}

/// Mirrors Android's `BusinessDashboardUiState`.
struct BusinessDashboardUiState {
    var isLoading: Bool = true
    var business: Business?
    var error: DomainError?
    var profileCompleteness: Int = 0
    var selectedTab: ContentTab = .draft
    var isContentLoading: Bool = false
    var events: [Event] = []
    var specials: [Special] = []
    var transientMessage: String?
}

/// Mirrors Android's `BusinessDashboardAction`.
enum BusinessDashboardAction {
    case retry
    case selectTab(ContentTab)
    case publishEvent(String)
    case unpublishEvent(String)
    case duplicateEvent(Event)
    case deleteEvent(String)
    case publishSpecial(String)
    case unpublishSpecial(String)
    case duplicateSpecial(Special)
    case deleteSpecial(String)
    case transientMessageShown
}
