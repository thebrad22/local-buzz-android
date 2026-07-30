import Foundation

struct OptimizeUiState {
    var isLoading = true
    var trip: Trip?
    var itemsById: [String: TripItem] = [:]
    var proposal: TripOptimizationProposal?
    var isApplying = false
    var didApply = false
    var canUndo = false
    var didUndo = false
    var error: DomainError?
    var transientMessage: String?
}

enum OptimizeUiAction {
    case accept
    case undo
    case retry
    case transientMessageShown
}
