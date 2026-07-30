import Foundation

@MainActor
final class TripMapViewModel: ObservableObject {
    @Published private(set) var uiState = TripMapUiState()

    private let tripId: String
    private let tripRepository: TripRepository
    private var latestItems: [TripItem] = []
    private var observeTask: Task<Void, Never>?
    private var lastTripResult: DomainResult<CachedValue<Trip>>?
    private var lastItemsResult: DomainResult<CachedValue<[TripItem]>>?

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        observe()
    }

    func onAction(_ action: TripMapUiAction) {
        switch action {
        case .daySelected(let day):
            uiState.selectedDay = day
            uiState.selectedItemId = nil
            uiState.itemsForSelectedScope = scoped(day)
        case .itemSelected(let itemId): uiState.selectedItemId = itemId
        case .toggleListView: uiState.showList.toggle()
        case .retry: observe()
        }
    }

    private func scoped(_ day: CalendarDate?) -> [TripItem] {
        guard let day else { return latestItems }
        return latestItems.filter { $0.date == day }
    }

    private func observe() {
        uiState.isLoading = true
        uiState.error = nil
        observeTask?.cancel()
        let repository = tripRepository
        let currentTripId = tripId
        observeTask = Task { [weak self] in
            guard let self else { return }
            await withTaskGroup(of: Void.self) { group in
                group.addTask {
                    for await result in repository.observeTrip(tripId: currentTripId) {
                        await self.handleTripResult(result)
                    }
                }
                group.addTask {
                    for await result in repository.observeTripItems(tripId: currentTripId) {
                        await self.handleItemsResult(result)
                    }
                }
            }
        }
    }

    private func handleTripResult(_ result: DomainResult<CachedValue<Trip>>) {
        lastTripResult = result
        applyCombined()
    }

    private func handleItemsResult(_ result: DomainResult<CachedValue<[TripItem]>>) {
        lastItemsResult = result
        applyCombined()
    }

    private func applyCombined() {
        guard let tripResult = lastTripResult else { return }
        guard case .success(let cachedTrip) = tripResult else {
            if uiState.trip == nil {
                uiState.isLoading = false
                uiState.error = tripResult.error
            }
            return
        }
        let trip = cachedTrip.value
        latestItems = lastItemsResult?.value?.value ?? []
        let days = DayGrouper.groupByDay(trip: trip, items: latestItems).filter { !$0.items.isEmpty }.map { $0.date }
        uiState.isLoading = false
        uiState.trip = trip
        uiState.availableDays = days
        uiState.itemsForSelectedScope = scoped(uiState.selectedDay)
        uiState.error = nil
    }
}
