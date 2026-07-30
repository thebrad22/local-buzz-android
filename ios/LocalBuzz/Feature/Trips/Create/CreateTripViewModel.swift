import Foundation

/// The 7-step create-trip stepper (`APP_SPEC.md` §4.4: Destination → Dates →
/// Interests → Budget → Pace → Transportation → Review). Destination search
/// reuses `AppDependencies.locationRepository` (the same `CLGeocoder`-backed
/// service onboarding/Explore already use) rather than porting Android's
/// separate `GeocodingRepository`/`TimezoneResolver` abstractions — iOS's
/// `LocationSelection.timezone` already comes back populated straight from
/// `CLPlacemark.timeZone` on a text search, so no second async
/// timezone-resolution step is needed the way Android's plain
/// `android.location.Geocoder.Address` (no timezone field) requires. Mirrors
/// Android's `CreateTripViewModel`.
@MainActor
final class CreateTripViewModel: ObservableObject {
    @Published private(set) var uiState = CreateTripUiState()

    private let tripRepository: TripRepository
    private let locationRepository: LocationRepository
    private let authRepository: AuthRepository

    init(dependencies: AppDependencies) {
        self.tripRepository = dependencies.tripRepository
        self.locationRepository = dependencies.locationRepository
        self.authRepository = dependencies.authRepository
    }

    func onAction(_ action: CreateTripUiAction) {
        switch action {
        case .nextStep: advance()
        case .previousStep: retreat()
        case .nameChanged(let value): uiState.name = value; uiState.fieldErrors = [:]
        case .destinationQueryChanged(let value): uiState.destinationQuery = value
        case .searchDestination: searchDestination()
        case .destinationSelected(let selection): selectDestination(selection)
        case .startDateChanged(let value): uiState.startDate = value; uiState.fieldErrors = [:]
        case .endDateChanged(let value): uiState.endDate = value; uiState.fieldErrors = [:]
        case .interestToggled(let id): toggleInterest(id)
        case .travelerTypeChanged(let value): uiState.travelerType = value
        case .budgetChanged(let value): uiState.budget = value
        case .paceChanged(let value): uiState.pace = value
        case .transportModeChanged(let value): uiState.transportMode = value
        case .submit: submit()
        case .submitErrorShown: uiState.submitError = nil
        }
    }

    private func advance() {
        let errors = validateStep(uiState)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        guard uiState.step.rawValue < CreateTripStep.allCases.count - 1 else { return }
        uiState.step = CreateTripStep(rawValue: uiState.step.rawValue + 1) ?? uiState.step
        uiState.fieldErrors = [:]
    }

    private func retreat() {
        guard uiState.step.rawValue > 0 else { return }
        uiState.step = CreateTripStep(rawValue: uiState.step.rawValue - 1) ?? uiState.step
        uiState.fieldErrors = [:]
    }

    private func validateStep(_ state: CreateTripUiState) -> [String: String] {
        let full = TripValidation.validate(
            name: state.name,
            destinationLabel: state.selectedDestination?.label ?? (state.destinationQuery.isEmpty ? nil : state.destinationQuery),
            startDate: state.startDate,
            endDate: state.endDate,
            interests: Array(state.selectedInterests)
        ).errors
        let relevantKeys = state.step.relevantValidationKeys
        return full.filter { relevantKeys.contains($0.key) }
    }

    private func searchDestination() {
        let query = uiState.destinationQuery
        guard !query.isEmpty else { return }
        uiState.isSearchingDestination = true
        Task {
            let result = await locationRepository.searchByQuery(query)
            uiState.isSearchingDestination = false
            uiState.destinationResults = result.value ?? []
        }
    }

    private func selectDestination(_ selection: LocationSelection) {
        uiState.selectedDestination = selection
        uiState.destinationQuery = selection.label
        uiState.destinationResults = []
        uiState.fieldErrors = [:]
    }

    private func toggleInterest(_ id: String) {
        if uiState.selectedInterests.contains(id) {
            uiState.selectedInterests.remove(id)
        } else {
            uiState.selectedInterests.insert(id)
        }
        uiState.fieldErrors = [:]
    }

    private func submit() {
        let state = uiState
        guard let startDate = state.startDate, let endDate = state.endDate else { return }
        guard let uid = authRepository.currentUser()?.uid else {
            uiState.submitError = "Sign in to create a trip."
            return
        }
        let validation = TripValidation.validate(
            name: state.name, destinationLabel: state.selectedDestination?.label ?? state.destinationQuery,
            startDate: startDate, endDate: endDate, interests: Array(state.selectedInterests)
        )
        guard validation.isValid else {
            uiState.fieldErrors = validation.errors
            uiState.step = .basics
            return
        }
        uiState.isSubmitting = true
        uiState.submitError = nil
        let destination = state.selectedDestination
        Task {
            let result = await tripRepository.createTrip(
                ownerUid: uid,
                name: state.name.trimmingCharacters(in: .whitespaces),
                destinationLabel: destination?.label ?? (state.destinationQuery.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.destinationQuery),
                destinationGeo: destination?.geo,
                destinationGeohash: destination?.geohash,
                destinationCity: destination?.city,
                destinationState: destination?.state,
                destinationCountry: destination?.country,
                timezone: destination?.timezone,
                startDate: startDate,
                endDate: endDate,
                interests: Array(state.selectedInterests),
                travelerType: state.travelerType?.rawValue,
                budget: state.budget?.rawValue,
                pace: state.pace,
                transportMode: state.transportMode
            )
            uiState.isSubmitting = false
            switch result {
            case .success(let tripId): uiState.createdTripId = tripId
            case .failure: uiState.submitError = "Couldn't create your trip — try again."
            }
        }
    }
}
