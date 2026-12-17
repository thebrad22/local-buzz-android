import Foundation

/// Mirrors Android's `BusinessRole`.
enum BusinessRole {
    case owner, manager

    var label: String {
        switch self {
        case .owner: return "Owner"
        case .manager: return "Manager"
        }
    }
}

/// Mirrors Android's `BusinessSummary`.
struct BusinessSummary {
    let business: Business
    let role: BusinessRole
    let activeCount: Int
    let draftCount: Int
}

/// Mirrors Android's `MyBusinessesUiState`.
struct MyBusinessesUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var businesses: [BusinessSummary] = []
}

enum MyBusinessesAction {
    case retry
}
