import Foundation

/// Create/edit an event. For a new event the working id is client-generated
/// and reused on every retry — the idempotency mechanism (`BUSINESS_MANAGEMENT.md`).
/// Mirrors Android's `EventEditorViewModel`.
@MainActor
final class EventEditorViewModel: ObservableObject {
    @Published private(set) var uiState: EventEditorUiState

    let businessId: String
    private let routeEventId: String?
    private let workingEventId: String
    private var hasCreatedDocument: Bool

    private let businessManagementRepository: BusinessManagementRepository
    private let eventRepository: EventRepository
    private let locationRepository: LocationRepository
    private let authRepository: AuthRepository

    init(businessId: String, eventId: String?, dependencies: AppDependencies) {
        self.businessId = businessId
        self.routeEventId = eventId
        self.workingEventId = eventId ?? UUID().uuidString
        self.hasCreatedDocument = eventId != nil
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.eventRepository = dependencies.eventRepository
        self.locationRepository = dependencies.locationRepository
        self.authRepository = dependencies.authRepository
        var initial = EventEditorUiState()
        initial.isEditMode = eventId != nil
        initial.eventId = eventId ?? workingEventId
        self.uiState = initial
        if let eventId { load(eventId) } else { uiState.isLoading = false }
    }

    func onAction(_ action: EventEditorAction) {
        switch action {
        case .retry: if let id = routeEventId { load(id) }
        case .titleChanged(let v): uiState.title = v
        case .categorySelected(let v): uiState.category = v
        case .descriptionChanged(let v): uiState.description = v
        case .imageSelected(let url): uploadImage(url)
        case .removeImage:
            uiState.imageLocalURL = nil
            uiState.imageRemoteUrl = nil
        case .venueChanged(let v): uiState.venueName = v
        case .addressLine1Changed(let v): uiState.addressLine1 = v
        case .cityChanged(let v): uiState.city = v
        case .stateChanged(let v): uiState.state = v
        case .postalCodeChanged(let v): uiState.postalCode = v
        case .countryChanged(let v): uiState.country = v
        case .timezoneChanged(let v): uiState.timezone = v
        case .startAtChanged(let v): uiState.startAtEpochSeconds = v
        case .endAtChanged(let v): uiState.endAtEpochSeconds = v
        case .recurrenceChanged(let v): uiState.recurrence = v
        case .costTypeSelected(let v): uiState.costType = v
        case .minPriceChanged(let v): uiState.minPrice = v
        case .maxPriceChanged(let v): uiState.maxPrice = v
        case .currencyChanged(let v): uiState.currency = v
        case .ticketUrlChanged(let v): uiState.ticketUrl = v
        case .capacityChanged(let v): uiState.capacity = v
        case .ageRestrictionChanged(let v): uiState.ageRestriction = v
        case .familyFriendlyChanged(let v): uiState.familyFriendly = v
        case .togglePreview: uiState.showPreview.toggle()
        case .saveDraft: save()
        case .publish: publish()
        case .unpublish:
            transition({ await $0.businessManagementRepository.unpublishEvent(eventId: $0.workingEventId) })
        case .duplicate: duplicate()
        case .softDelete:
            transition(
                { await $0.businessManagementRepository.softDeleteEvent(eventId: $0.workingEventId) },
                onSuccess: { $0.uiState.didDelete = true }
            )
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load(_ eventId: String) {
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            switch await eventRepository.getEvent(eventId: eventId) {
            case .success(let event): hydrate(event)
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func hydrate(_ event: Event) {
        uiState.isLoading = false
        uiState.status = event.status
        uiState.title = event.title
        uiState.category = event.category
        uiState.description = event.description ?? ""
        uiState.imageRemoteUrl = event.imageUrl
        uiState.venueName = event.venueName ?? ""
        uiState.addressLine1 = event.address?.line1 ?? ""
        uiState.city = event.city ?? ""
        uiState.state = event.state ?? ""
        uiState.postalCode = event.address?.postalCode ?? ""
        uiState.country = event.country ?? ""
        uiState.geo = event.geo
        uiState.geohash = event.geohash
        uiState.timezone = event.timezone ?? ""
        uiState.startAtEpochSeconds = BusinessFormatting.epochSeconds(event.startAt)
        uiState.endAtEpochSeconds = event.endAt.map(BusinessFormatting.epochSeconds)
        uiState.recurrence = event.recurrence ?? ""
        uiState.costType = event.cost?.type ?? .free
        uiState.minPrice = BusinessFormatting.priceText(event.cost?.minAmount)
        uiState.maxPrice = BusinessFormatting.priceText(event.cost?.maxAmount)
        uiState.currency = event.cost?.currency ?? ""
        uiState.ticketUrl = event.ticketUrl ?? ""
        uiState.capacity = event.capacity.map(String.init) ?? ""
        uiState.ageRestriction = event.ageRestriction ?? ""
        uiState.familyFriendly = event.familyFriendly ?? true
    }

    /// The editor's cost model: `.unknown` means "no cost".
    static func buildCost(_ state: EventEditorUiState) -> Cost? {
        switch state.costType {
        case .free: return Cost(type: .free)
        case .fixed: return Cost(type: .fixed, minAmount: Double(state.minPrice))
        case .range:
            return Cost(type: .range, minAmount: Double(state.minPrice), maxAmount: Double(state.maxPrice), currency: state.currency.blankToNil)
        case .unknown: return nil
        }
    }

    static func validationErrors(_ state: EventEditorUiState, now: Date = Date()) -> [String] {
        let startAt = state.startAtEpochSeconds.map(BusinessFormatting.epochDate) ?? now
        let endAt = state.endAtEpochSeconds.map(BusinessFormatting.epochDate)
        return EventFormValidation.validate(
            title: state.title, description: state.description.blankToNil, startAt: startAt, endAt: endAt,
            cost: buildCost(state), ticketUrl: state.ticketUrl.blankToNil, capacity: Int(state.capacity)
        )
    }

    /// Creates (first call) or updates (every call after) the working event document.
    private func performSave() async -> DomainResult<Void> {
        let state = uiState
        let startAt = state.startAtEpochSeconds.map(BusinessFormatting.epochDate) ?? Date()
        let endAt = state.endAtEpochSeconds.map(BusinessFormatting.epochDate)
        let cost = Self.buildCost(state)
        let capacity = Int(state.capacity)

        let address: Address? = state.addressLine1.blankToNil == nil
            ? nil
            : Address(line1: state.addressLine1, line2: nil, city: state.city, state: state.state, postalCode: state.postalCode, country: state.country)
        let resolved: LocationSelection? = state.city.blankToNil == nil
            ? nil
            : await locationRepository.resolveManual(city: state.city, state: state.state, country: state.country, postalCode: state.postalCode)
        let geo = resolved?.geo ?? state.geo
        let geohash = resolved?.geohash ?? state.geohash
        let timezone = state.timezone.blankToNil ?? resolved?.timezone

        let result: DomainResult<Void>
        if !hasCreatedDocument {
            result = await businessManagementRepository.createEventDraft(
                eventId: workingEventId, ownerUid: authRepository.currentUser()?.uid ?? "", businessId: businessId,
                organizerName: nil, title: state.title.trimmedOrNil ?? "", normalizedTitle: (state.title.trimmedOrNil ?? "").lowercased(),
                description: state.description.trimmedOrNil, category: state.category, imageUrl: state.imageRemoteUrl,
                venueName: state.venueName.trimmedOrNil, address: address, geo: geo, geohash: geohash,
                city: state.city.trimmedOrNil, state: state.state.trimmedOrNil, country: state.country.trimmedOrNil,
                timezone: timezone, startAt: startAt, endAt: endAt, cost: cost, ticketUrl: state.ticketUrl.trimmedOrNil,
                familyFriendly: state.familyFriendly, ageRestriction: state.ageRestriction.trimmedOrNil, capacity: capacity
            )
        } else {
            result = await businessManagementRepository.updateEvent(
                eventId: workingEventId, organizerName: nil, title: state.title.trimmedOrNil ?? "",
                normalizedTitle: (state.title.trimmedOrNil ?? "").lowercased(), description: state.description.trimmedOrNil,
                category: state.category, imageUrl: state.imageRemoteUrl, venueName: state.venueName.trimmedOrNil,
                address: address, geo: geo, geohash: geohash, city: state.city.trimmedOrNil, state: state.state.trimmedOrNil,
                country: state.country.trimmedOrNil, timezone: timezone, startAt: startAt, endAt: endAt, cost: cost,
                ticketUrl: state.ticketUrl.trimmedOrNil, familyFriendly: state.familyFriendly,
                ageRestriction: state.ageRestriction.trimmedOrNil, capacity: capacity
            )
        }
        if case .success = result { hasCreatedDocument = true }
        return result
    }

    private func save() {
        let errors = Self.validationErrors(uiState)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSaving = true
        uiState.fieldErrors = []
        Task { [weak self] in
            guard let self else { return }
            switch await performSave() {
            case .success:
                uiState.isSaving = false
                uiState.transientMessage = "Draft saved."
            case .failure:
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't save — try again."
            }
        }
    }

    private func publish() {
        let errors = Self.validationErrors(uiState)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSaving = true
        uiState.fieldErrors = []
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await performSave() {
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't save — try again."
                return
            }
            switch await businessManagementRepository.publishEvent(eventId: workingEventId) {
            case .success:
                uiState.isSaving = false
                uiState.status = .published
                uiState.transientMessage = "Published."
            case .failure:
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't publish — try again."
            }
        }
    }

    private func duplicate() {
        Task { [weak self] in
            guard let self else { return }
            switch await eventRepository.getEvent(eventId: workingEventId) {
            case .success(let original):
                let newId = UUID().uuidString
                let currentUid = authRepository.currentUser()?.uid ?? ""
                switch await businessManagementRepository.duplicateEvent(newEventId: newId, ownerUid: currentUid, source: original) {
                case .success: uiState.duplicatedEventId = newId
                case .failure: uiState.transientMessage = "Couldn't duplicate — try again."
                }
            case .failure:
                uiState.transientMessage = "Couldn't duplicate — try again."
            }
        }
    }

    private func transition(
        _ block: @escaping (EventEditorViewModel) async -> DomainResult<Void>,
        onSuccess: @escaping (EventEditorViewModel) -> Void = { _ in }
    ) {
        Task { [weak self] in
            guard let self else { return }
            switch await block(self) {
            case .success:
                onSuccess(self)
                if let id = routeEventId { load(id) }
            case .failure:
                uiState.transientMessage = "Couldn't complete that action — try again."
            }
        }
    }

    private func uploadImage(_ url: URL) {
        uiState.imageLocalURL = url
        uiState.imageUploadProgress = 0
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadEventImage(
                businessId: businessId, eventId: workingEventId, localImageURL: url
            ) { [weak self] progress in
                Task { @MainActor in self?.uiState.imageUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.imageRemoteUrl = downloadUrl
                uiState.imageUploadProgress = nil
            case .failure:
                uiState.imageUploadProgress = nil
                uiState.transientMessage = "Image upload failed."
            }
        }
    }
}
