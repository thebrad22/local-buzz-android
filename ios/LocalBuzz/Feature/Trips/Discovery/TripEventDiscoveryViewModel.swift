import Foundation

/// Backs every screen in this chunk's "find events" flow (Setup/Filters/
/// Results/Detail) — one instance shared across all four, owned by
/// `TripEventDiscoveryFlowView` the same way `ExploreViewModel` is shared
/// across Explore's own sub-screens. Mirrors Android's
/// `TripEventDiscoveryViewModel`.
///
/// `EventDiscoverySearchPhase` progression is a client-side, elapsed-time
/// heuristic, not real backend progress — the search is one atomic async
/// call, not a streaming API, so there's no real intermediate signal to
/// report. Advancing through named phases on a timer (cancelled the instant
/// a real response arrives) is honest about *what kind* of work is
/// happening without claiming a percentage it doesn't have.
///
/// Unlike Android (which still constructs its own `.notConfigured`-adjacent
/// stub for Trips Core and never wired this real repository back into
/// `AddEventViewModel`), this chunk also peeks quota on load — see
/// `ExternalEventDiscoveryRepository.peekQuota()`'s own doc comment — so the
/// Setup screen can show "Searches today: X/Y" before the first search,
/// which Android's own Setup screen never actually populates (its
/// `quota` field stays `nil` until after a search runs).
@MainActor
final class TripEventDiscoveryViewModel: ObservableObject {
    @Published private(set) var uiState = TripEventDiscoveryUiState()

    let tripId: String
    private let tripRepository: TripRepository
    private let discoveryRepository: ExternalEventDiscoveryRepository

    private var trip: Trip?
    private var nextSortOrder = 0
    private var existingExternalSourceUrls: Set<String> = []
    private var phaseTask: Task<Void, Never>?

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        self.discoveryRepository = dependencies.externalEventDiscoveryRepository
        loadTrip()
    }

    func onAction(_ action: TripEventDiscoveryUiAction) {
        switch action {
        case .search: search()
        case .retryLoadTrip: loadTrip()
        case .toggleCategory(let category):
            if uiState.selectedCategories.contains(category) { uiState.selectedCategories.remove(category) } else { uiState.selectedCategories.insert(category) }
        case .setFreeOnly(let value): uiState.freeOnly = value
        case .setFamilyFriendly(let value): uiState.familyFriendly = value
        case .setRadiusMiles(let value): uiState.radiusMiles = value
        case .saveCandidate(let candidate): saveCandidate(candidate)
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    /// True when `candidate` is already on this trip — either saved earlier
    /// this session, or found among the trip's existing items by source URL
    /// (a best-effort, persisted duplicate-save guard; external items have
    /// no stable `eventId` to key off of).
    func isAlreadySaved(_ candidate: DiscoveredEventCandidate) -> Bool {
        uiState.savedCandidateIds.contains(candidate.candidateId) || existingExternalSourceUrls.contains(candidate.sourceUrl)
    }

    private func loadTrip() {
        uiState.isLoadingTrip = true
        uiState.tripNotFound = false
        Task {
            guard case .success(let loadedTrip) = await tripRepository.getTrip(tripId: tripId) else {
                uiState.isLoadingTrip = false
                uiState.tripNotFound = true
                return
            }
            trip = loadedTrip
            let items = (await tripRepository.getTripItems(tripId: tripId)).value ?? []
            nextSortOrder = items.count
            existingExternalSourceUrls = Set(items.compactMap { $0.sourceUrl })

            uiState.isLoadingTrip = false
            uiState.destinationLabel = loadedTrip.destinationLabel ?? ""
            uiState.destinationGeo = loadedTrip.destinationGeo
            uiState.destinationTimezone = loadedTrip.timezone
            uiState.startDate = loadedTrip.startDate
            uiState.endDate = loadedTrip.endDate

            if let quota = (await discoveryRepository.peekQuota()).value {
                uiState.quota = quota
            }
        }
    }

    private func search() {
        let state = uiState
        guard let destGeo = state.destinationGeo, let startDate = state.startDate, let endDate = state.endDate else { return }
        guard state.canSearch, !state.isSearching else { return }

        uiState.searchPhase = .checkingCache
        uiState.searchError = nil

        phaseTask = Task { [weak self] in
            guard let self else { return }
            try? await Task.sleep(nanoseconds: Self.cachePhaseNanoseconds)
            guard !Task.isCancelled else { return }
            self.advancePhase(.searchingSources)
            try? await Task.sleep(nanoseconds: Self.searchPhaseNanoseconds)
            guard !Task.isCancelled else { return }
            self.advancePhase(.structuringDetails)
            try? await Task.sleep(nanoseconds: Self.structuringPhaseNanoseconds)
            guard !Task.isCancelled else { return }
            self.advancePhase(.validatingResults)
        }

        Task {
            let request = EventDiscoverySearchRequest(
                tripId: tripId, destinationLabel: state.destinationLabel, destinationGeo: destGeo,
                destinationTimezone: state.destinationTimezone ?? TimeZone.current.identifier,
                startDate: startDate, endDate: endDate, categories: Array(state.selectedCategories),
                freeOnly: state.freeOnly, familyFriendly: state.familyFriendly, radiusMiles: state.radiusMiles
            )
            let result = await discoveryRepository.searchEvents(request: request)
            phaseTask?.cancel()
            phaseTask = nil

            switch result {
            case .success(let searchResult):
                uiState.searchPhase = nil
                uiState.hasSearched = true
                uiState.resultStatus = searchResult.status
                uiState.resultMessage = searchResult.message
                uiState.candidates = searchResult.candidates
                uiState.quota = searchResult.quota
                uiState.backendAvailable = true
            case .failure(let error):
                uiState.searchPhase = nil
                uiState.hasSearched = true
                uiState.searchError = error
                uiState.candidates = []
            }
        }
    }

    private func advancePhase(_ phase: EventDiscoverySearchPhase) {
        if uiState.isSearching { uiState.searchPhase = phase }
    }

    private func saveCandidate(_ candidate: DiscoveredEventCandidate) {
        guard !isAlreadySaved(candidate), uiState.savingCandidateId == nil else { return }
        uiState.savingCandidateId = candidate.candidateId
        Task {
            let zone = candidate.timezone.flatMap { TimeZone(identifier: $0) }
                ?? trip?.timezone.flatMap { TimeZone(identifier: $0) }
                ?? .current
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = zone
            let startComponents = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: candidate.startAt)
            let startDate = CalendarDate(year: startComponents.year ?? 1970, month: startComponents.month ?? 1, day: startComponents.day ?? 1)
            let startTime = String(format: "%02d:%02d", startComponents.hour ?? 0, startComponents.minute ?? 0)
            let endTime: String? = candidate.endAt.map { endAt in
                let endComponents = calendar.dateComponents([.hour, .minute], from: endAt)
                return String(format: "%02d:%02d", endComponents.hour ?? 0, endComponents.minute ?? 0)
            }
            let geo: GeoLocation? = (candidate.latitude != nil && candidate.longitude != nil)
                ? GeoLocation(latitude: candidate.latitude!, longitude: candidate.longitude!) : nil

            let result = await tripRepository.createTripItem(
                tripId: tripId, type: .externalEvent, eventId: nil,
                externalEventSnapshot: ExternalEventSnapshot(
                    title: candidate.title, description: candidate.description, imageUrl: nil,
                    sourceUrl: candidate.sourceUrl, sourceName: candidate.sourceName
                ),
                title: candidate.title, date: startDate, startTime: startTime, endTime: endTime, timezone: zone.identifier,
                venueName: candidate.venueName, address: nil, geo: geo, costLabel: candidate.displayCost,
                sourceType: .external, sourceUrl: candidate.sourceUrl, sourceName: candidate.sourceName,
                notes: nil, sortOrder: nextSortOrder, isFixed: false
            )
            switch result {
            case .success:
                nextSortOrder += 1
                uiState.savingCandidateId = nil
                uiState.savedCandidateIds.insert(candidate.candidateId)
                uiState.transientMessage = "Added to your trip."
            case .failure:
                uiState.savingCandidateId = nil
                uiState.transientMessage = "Couldn't add that event — try again."
            }
        }
    }

    private static let cachePhaseNanoseconds: UInt64 = 600_000_000
    private static let searchPhaseNanoseconds: UInt64 = 1_800_000_000
    private static let structuringPhaseNanoseconds: UInt64 = 1_600_000_000
}
