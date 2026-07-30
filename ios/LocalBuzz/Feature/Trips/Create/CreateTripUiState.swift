import Foundation

enum CreateTripStep: Int, CaseIterable {
    case basics, dates, interests, budget, pace, transport, review

    static let totalSteps = CreateTripStep.allCases.count

    /// Which `TripFormValidation.errors` keys gate advancing past this step
    /// — pulled out as a pure, directly-testable mapping (mirrors Chunk 6's
    /// own "pure re-filter logic split out of the ViewModel" precedent,
    /// `ExploreResultsBuilder`) rather than living inline in
    /// `CreateTripViewModel.validateStep`. `.review` (and any step not
    /// listed) blocks on nothing itself — `CreateTripViewModel.submit()`
    /// re-validates everything before actually creating the trip.
    var relevantValidationKeys: Set<String> {
        switch self {
        case .basics: return ["name", "destination"]
        case .dates: return ["startDate", "endDate"]
        case .interests: return ["interests"]
        case .budget, .pace, .transport, .review: return []
        }
    }
}

enum TravelerType: String, CaseIterable, Hashable {
    case solo, couple, family, friends, business

    var label: String {
        switch self {
        case .solo: return "Solo"
        case .couple: return "Couple"
        case .family: return "Family"
        case .friends: return "Friends"
        case .business: return "Business"
        }
    }
}

enum BudgetLevel: String, CaseIterable, Hashable {
    case budget, moderate, luxury

    var label: String {
        switch self {
        case .budget: return "Budget"
        case .moderate: return "Moderate"
        case .luxury: return "Luxury"
        }
    }
}

struct CreateTripUiState {
    var step: CreateTripStep = .basics
    var name = ""
    var destinationQuery = ""
    var destinationResults: [LocationSelection] = []
    var isSearchingDestination = false
    var selectedDestination: LocationSelection?
    var startDate: CalendarDate?
    var endDate: CalendarDate?
    var selectedInterests: Set<String> = []
    var travelerType: TravelerType?
    var budget: BudgetLevel?
    var pace: TripPace = .balanced
    var transportMode: TransportMode = .mixed
    var fieldErrors: [String: String] = [:]
    var isSubmitting = false
    var submitError: String?
    var createdTripId: String?

    var canGoBack: Bool { step.rawValue > 0 }
}

enum CreateTripUiAction {
    case nextStep
    case previousStep
    case nameChanged(String)
    case destinationQueryChanged(String)
    case searchDestination
    case destinationSelected(LocationSelection)
    case startDateChanged(CalendarDate)
    case endDateChanged(CalendarDate)
    case interestToggled(String)
    case travelerTypeChanged(TravelerType)
    case budgetChanged(BudgetLevel)
    case paceChanged(TripPace)
    case transportModeChanged(TransportMode)
    case submit
    case submitErrorShown
}
