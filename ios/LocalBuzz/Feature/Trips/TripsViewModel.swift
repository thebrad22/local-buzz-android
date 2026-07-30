import Foundation

/// Per-trip item counts/next-activity/conflict indicators are computed with a
/// bounded concurrent fan-out of one-shot `TripRepository.getTripItems`
/// calls rather than one live Firestore listener per trip card — a user's
/// trip count is small and this only re-runs when the trips list itself
/// changes, not on every item edit inside an already-open trip (Trip detail
/// owns its own live `TripRepository.observeTripItems` listener for that).
/// Mirrors Android's `TripsViewModel`.
@MainActor
final class TripsViewModel: ObservableObject {
    @Published private(set) var uiState: TripsUiState

    private let tripRepository: TripRepository
    private let uid: String?
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        self.tripRepository = dependencies.tripRepository
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.uiState = TripsUiState(isSignedOut: uid == nil)
        observeTrips()
    }

    func onAction(_ action: TripsUiAction) {
        switch action {
        case .tabSelected(let tab): uiState.selectedTab = tab
        case .retry: observeTrips()
        }
    }

    private func observeTrips() {
        guard let uid else { return }
        uiState.isLoading = true
        uiState.error = nil
        observeTask?.cancel()
        let repository = tripRepository
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in repository.observeUserTrips(uid: uid) {
                switch result {
                case .success(let cached):
                    let trips = cached.value.filter { $0.status != .deleted }
                    let cards = await Self.buildCards(trips: trips, isFromCache: cached.isFromCache, repository: repository)
                    let today = CalendarDate.from(date: Date(), zone: .current)
                    let archived = cards.filter { $0.trip.status == .archived }
                    let active = cards.filter { $0.trip.status != .archived }
                    let past = active.filter { $0.trip.endDate < today }
                    let upcoming = active.filter { !($0.trip.endDate < today) }
                    self.uiState.isLoading = false
                    self.uiState.error = nil
                    self.uiState.isOffline = cached.isFromCache
                    self.uiState.upcoming = upcoming.sorted { $0.trip.startDate < $1.trip.startDate }
                    self.uiState.past = past.sorted { $0.trip.startDate > $1.trip.startDate }
                    self.uiState.archived = archived.sorted { $0.trip.startDate > $1.trip.startDate }
                case .failure(let error):
                    let hasAnyTrips = !self.uiState.upcoming.isEmpty || !self.uiState.past.isEmpty || !self.uiState.archived.isEmpty
                    if !hasAnyTrips {
                        self.uiState.isLoading = false
                        self.uiState.error = error
                    }
                }
            }
        }
    }

    private static func buildCards(trips: [Trip], isFromCache: Bool, repository: TripRepository) async -> [TripCardUiModel] {
        await withTaskGroup(of: TripCardUiModel.self) { group in
            for trip in trips {
                group.addTask {
                    let items = (await repository.getTripItems(tripId: trip.id)).value ?? []
                    let hasConflict = ConflictDetector.detectConflicts(trip: trip, items: items).contains { $0.severity != .info }
                    let plannedDays = Set(items.compactMap { $0.date }).count
                    let totalDays = trip.startDate.daysUntil(trip.endDate) + 1
                    let today = CalendarDate.from(date: Date(), zone: .current)
                    let next = items
                        .filter { $0.date != nil && !($0.date! < today) }
                        .min { lhs, rhs in
                            if lhs.date! != rhs.date! { return lhs.date! < rhs.date! }
                            return (lhs.startTime ?? "24:00") < (rhs.startTime ?? "24:00")
                        }
                    return TripCardUiModel(
                        trip: trip,
                        itemCount: items.count,
                        plannedDayCount: plannedDays,
                        totalDayCount: max(totalDays, 0),
                        nextActivityLabel: next?.title,
                        hasConflict: hasConflict,
                        isFromCache: isFromCache
                    )
                }
            }
            var results: [TripCardUiModel] = []
            for await card in group { results.append(card) }
            return results
        }
    }
}
