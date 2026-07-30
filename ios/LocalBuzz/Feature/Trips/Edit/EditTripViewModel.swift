import Foundation

@MainActor
final class EditTripViewModel: ObservableObject {
    @Published private(set) var uiState = EditTripUiState()

    private let tripId: String
    private let tripRepository: TripRepository
    private var loaded: Trip?

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        load()
    }

    func onAction(_ action: EditTripUiAction) {
        switch action {
        case .nameChanged(let value): uiState.name = value; uiState.fieldErrors = [:]
        case .startDateChanged(let value): uiState.startDate = value; uiState.fieldErrors = [:]
        case .endDateChanged(let value): uiState.endDate = value; uiState.fieldErrors = [:]
        case .interestToggled(let id):
            if uiState.interests.contains(id) { uiState.interests.remove(id) } else { uiState.interests.insert(id) }
        case .paceChanged(let value): uiState.pace = value
        case .transportModeChanged(let value): uiState.transportMode = value
        case .archiveToggled: uiState.status = uiState.status == .archived ? .active : .archived
        case .save: save()
        case .saveErrorShown: uiState.saveError = nil
        case .requestDelete: uiState.pendingDelete = true
        case .dismissDelete: uiState.pendingDelete = false
        case .confirmDelete: delete()
        }
    }

    private func load() {
        Task {
            switch await tripRepository.getTrip(tripId: tripId) {
            case .success(let trip):
                loaded = trip
                uiState.isLoading = false
                uiState.name = trip.name
                uiState.destinationLabel = trip.destinationLabel ?? ""
                uiState.startDate = trip.startDate
                uiState.endDate = trip.endDate
                uiState.interests = Set(trip.interests)
                uiState.travelerType = trip.travelerType
                uiState.budget = trip.budget
                uiState.pace = trip.pace
                uiState.transportMode = trip.transportMode
                uiState.status = trip.status
            case .failure:
                uiState.isLoading = false
                uiState.loadError = true
            }
        }
    }

    private func save() {
        let state = uiState
        guard let original = loaded, let startDate = state.startDate, let endDate = state.endDate else { return }
        let validation = TripValidation.validate(name: state.name, destinationLabel: state.destinationLabel, startDate: startDate, endDate: endDate, interests: Array(state.interests))
        guard validation.isValid else {
            uiState.fieldErrors = validation.errors
            return
        }
        uiState.isSaving = true
        uiState.saveError = nil
        Task {
            let result = await tripRepository.updateTrip(
                tripId: tripId,
                name: state.name.trimmingCharacters(in: .whitespaces),
                destinationLabel: original.destinationLabel,
                destinationGeo: original.destinationGeo,
                destinationGeohash: original.destinationGeohash,
                destinationCity: original.destinationCity,
                destinationState: original.destinationState,
                destinationCountry: original.destinationCountry,
                timezone: original.timezone,
                startDate: startDate,
                endDate: endDate,
                interests: Array(state.interests),
                travelerType: state.travelerType,
                budget: state.budget,
                pace: state.pace,
                transportMode: state.transportMode,
                status: state.status
            )
            uiState.isSaving = false
            switch result {
            case .success: uiState.didSave = true
            case .failure: uiState.saveError = "Couldn't save your changes — try again."
            }
        }
    }

    private func delete() {
        uiState.pendingDelete = false
        uiState.isSaving = true
        Task {
            let result = await tripRepository.deleteTrip(tripId: tripId)
            uiState.isSaving = false
            switch result {
            case .success: uiState.didDelete = true
            case .failure: uiState.saveError = "Couldn't delete this trip — try again."
            }
        }
    }
}
