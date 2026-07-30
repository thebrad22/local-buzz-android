import Foundation

/// Backs both "create item" and "edit item" — `itemId` is `nil` in create
/// mode. Mirrors Android's `ItemEditorViewModel`.
@MainActor
final class ItemEditorViewModel: ObservableObject {
    @Published private(set) var uiState: ItemEditorUiState

    private let tripId: String
    private let itemId: String?
    private let tripRepository: TripRepository
    private var nextSortOrder = 0
    private var loadedItem: TripItem?

    init(tripId: String, itemId: String?, dependencies: AppDependencies) {
        self.tripId = tripId
        self.itemId = itemId
        self.tripRepository = dependencies.tripRepository
        self.uiState = ItemEditorUiState(isEditMode: itemId != nil)
        load()
    }

    func onAction(_ action: ItemEditorUiAction) {
        switch action {
        case .typeChanged(let value): uiState.itemType = value
        case .titleChanged(let value): uiState.title = value; uiState.fieldErrors = [:]
        case .dateChanged(let value): uiState.date = value; uiState.fieldErrors = [:]
        case .dateCleared: uiState.date = nil
        case .startTimeChanged(let value): uiState.startTime = value.isEmpty ? nil : value; uiState.fieldErrors = [:]
        case .endTimeChanged(let value): uiState.endTime = value.isEmpty ? nil : value; uiState.fieldErrors = [:]
        case .venueChanged(let value): uiState.venueName = value
        case .addressLine1Changed(let value): uiState.addressLine1 = value
        case .cityChanged(let value): uiState.city = value
        case .stateChanged(let value): uiState.state = value
        case .postalCodeChanged(let value): uiState.postalCode = value
        case .countryChanged(let value): uiState.country = value
        case .latitudeChanged(let value): uiState.latitude = value; uiState.fieldErrors = [:]
        case .longitudeChanged(let value): uiState.longitude = value; uiState.fieldErrors = [:]
        case .costLabelChanged(let value): uiState.costLabel = value
        case .notesChanged(let value): uiState.notes = value; uiState.fieldErrors = [:]
        case .isFixedChanged(let value): uiState.isFixed = value
        case .save: save()
        case .saveErrorShown: uiState.saveError = nil
        case .requestDelete: uiState.pendingDelete = true
        case .dismissDelete: uiState.pendingDelete = false
        case .confirmDelete: delete()
        }
    }

    private func load() {
        Task {
            guard case .success(let trip) = await tripRepository.getTrip(tripId: tripId) else {
                uiState.isLoading = false
                uiState.loadError = true
                return
            }
            guard let currentItemId = itemId else {
                let items = (await tripRepository.getTripItems(tripId: tripId)).value ?? []
                nextSortOrder = items.count
                uiState.isLoading = false
                uiState.tripStartDate = trip.startDate
                uiState.tripEndDate = trip.endDate
                uiState.date = trip.startDate
                return
            }
            switch await tripRepository.getTripItem(tripId: tripId, itemId: currentItemId) {
            case .success(let item):
                loadedItem = item
                uiState.isLoading = false
                uiState.tripStartDate = trip.startDate
                uiState.tripEndDate = trip.endDate
                uiState.isFactLocked = item.type == .localEvent || item.type == .externalEvent
                uiState.itemType = item.type
                uiState.title = item.title
                uiState.date = item.date
                uiState.startTime = item.startTime
                uiState.endTime = item.endTime
                uiState.venueName = item.venueName ?? ""
                uiState.addressLine1 = item.address?.line1 ?? ""
                uiState.city = item.address?.city ?? ""
                uiState.state = item.address?.state ?? ""
                uiState.postalCode = item.address?.postalCode ?? ""
                uiState.country = item.address?.country ?? ""
                uiState.latitude = item.geo.map { String($0.latitude) } ?? ""
                uiState.longitude = item.geo.map { String($0.longitude) } ?? ""
                uiState.costLabel = item.costLabel ?? ""
                uiState.notes = item.notes ?? ""
                uiState.isFixed = item.isFixed
            case .failure:
                uiState.isLoading = false
                uiState.loadError = true
            }
        }
    }

    private func buildAddress(_ state: ItemEditorUiState) -> Address? {
        guard !state.addressLine1.isEmpty || !state.city.isEmpty else { return nil }
        return Address(
            line1: state.addressLine1.trimmingCharacters(in: .whitespaces), line2: nil,
            city: state.city.trimmingCharacters(in: .whitespaces), state: state.state.trimmingCharacters(in: .whitespaces),
            postalCode: state.postalCode.trimmingCharacters(in: .whitespaces),
            country: state.country.trimmingCharacters(in: .whitespaces).isEmpty ? "US" : state.country.trimmingCharacters(in: .whitespaces)
        )
    }

    private func buildGeo(_ state: ItemEditorUiState) -> GeoLocation? {
        guard let lat = Double(state.latitude), let lng = Double(state.longitude),
              GeoLocation.isValidLatitude(lat), GeoLocation.isValidLongitude(lng) else { return nil }
        return GeoLocation(latitude: lat, longitude: lng)
    }

    private func save() {
        let state = uiState
        let geo = buildGeo(state)
        let validation = TripItemValidation.validate(
            title: state.title, date: state.date, startTime: state.startTime, endTime: state.endTime,
            tripStartDate: state.tripStartDate, tripEndDate: state.tripEndDate, notes: state.notes, geo: geo, sourceUrl: nil
        )
        guard validation.isValid else {
            uiState.fieldErrors = validation.errors
            return
        }
        if (!state.latitude.isEmpty || !state.longitude.isEmpty) && geo == nil {
            uiState.fieldErrors = ["coordinates": "Enter a valid latitude and longitude, or leave both blank."]
            return
        }
        uiState.isSaving = true
        uiState.saveError = nil
        let address = buildAddress(state)
        Task {
            let result: DomainResult<Void>
            if state.isEditMode, let itemId {
                result = await tripRepository.updateTripItem(
                    tripId: tripId, itemId: itemId, title: state.title.trimmingCharacters(in: .whitespaces),
                    date: state.date, startTime: state.startTime, endTime: state.endTime, timezone: loadedItem?.timezone,
                    venueName: state.venueName.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.venueName.trimmingCharacters(in: .whitespaces),
                    address: address, geo: geo, costLabel: state.costLabel.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.costLabel.trimmingCharacters(in: .whitespaces),
                    notes: state.notes.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.notes.trimmingCharacters(in: .whitespaces),
                    isFixed: state.isFixed
                )
            } else {
                let created = await tripRepository.createTripItem(
                    tripId: tripId, type: state.itemType, eventId: nil, externalEventSnapshot: nil,
                    title: state.title.trimmingCharacters(in: .whitespaces), date: state.date, startTime: state.startTime, endTime: state.endTime,
                    timezone: nil, venueName: state.venueName.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.venueName.trimmingCharacters(in: .whitespaces),
                    address: address, geo: geo, costLabel: state.costLabel.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.costLabel.trimmingCharacters(in: .whitespaces),
                    sourceType: .userSubmitted, sourceUrl: nil, sourceName: nil,
                    notes: state.notes.trimmingCharacters(in: .whitespaces).isEmpty ? nil : state.notes.trimmingCharacters(in: .whitespaces),
                    sortOrder: nextSortOrder, isFixed: state.isFixed
                )
                result = created.map { _ in () }
            }
            uiState.isSaving = false
            switch result {
            case .success: uiState.didSave = true
            case .failure: uiState.saveError = "Couldn't save this item — try again."
            }
        }
    }

    private func delete() {
        guard let itemId else { return }
        uiState.pendingDelete = false
        uiState.isSaving = true
        Task {
            let result = await tripRepository.deleteTripItem(tripId: tripId, itemId: itemId)
            uiState.isSaving = false
            switch result {
            case .success: uiState.didDelete = true
            case .failure: uiState.saveError = "Couldn't remove this item — try again."
            }
        }
    }
}
