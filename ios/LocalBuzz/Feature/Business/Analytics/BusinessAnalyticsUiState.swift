import Foundation

/// Mirrors Android's `AnalyticsEntityType`.
enum AnalyticsEntityType {
    case event, special

    /// The `entityType` string `getContentAnalytics` takes.
    var wireValue: String {
        switch self {
        case .event: return "event"
        case .special: return "special"
        }
    }

    var cardCaption: String {
        switch self {
        case .event: return "Event · last 30 days"
        case .special: return "Special · last 30 days"
        }
    }
}

/// Mirrors Android's `AnalyticsRow`.
struct AnalyticsRow {
    let entityType: AnalyticsEntityType
    let entityId: String
    let title: String
    let summary: BusinessContentAnalyticsSummary?

    var key: String { "\(entityType.wireValue)_\(entityId)" }
}

/// Mirrors Android's `BusinessAnalyticsUiState`.
struct BusinessAnalyticsUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var rows: [AnalyticsRow] = []
}

enum BusinessAnalyticsAction {
    case retry
}
