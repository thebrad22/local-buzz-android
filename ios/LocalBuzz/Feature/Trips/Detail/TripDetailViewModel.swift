import Foundation

@MainActor
final class TripDetailViewModel: ObservableObject {
    @Published private(set) var uiState = TripDetailUiState()

    let tripId: String
    private let tripRepository: TripRepository
    private let reorderTripItemsUseCase: ReorderTripItemsUseCase

    private var latestTrip: Trip?
    private var latestItems: [TripItem] = []
    private var observeTask: Task<Void, Never>?
    private var lastTripResult: DomainResult<CachedValue<Trip>>?
    private var lastItemsResult: DomainResult<CachedValue<[TripItem]>>?

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        self.reorderTripItemsUseCase = ReorderTripItemsUseCase(tripRepository: dependencies.tripRepository)
        observe()
    }

    func onAction(_ action: TripDetailUiAction) {
        switch action {
        case .retry: observe()
        case .moveItemUp(let itemId): move(itemId: itemId, delta: -1)
        case .moveItemDown(let itemId): move(itemId: itemId, delta: 1)
        case .requestDeleteItem(let itemId): uiState.pendingDeleteItemId = itemId
        case .dismissDeleteItem: uiState.pendingDeleteItemId = nil
        case .confirmDeleteItem: deletePendingItem()
        case .transientMessageShown: uiState.transientMessage = nil
        }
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
        latestTrip = trip
        let itemsCached = lastItemsResult?.value
        latestItems = itemsCached?.value ?? []
        let isOffline = cachedTrip.isFromCache || (itemsCached?.isFromCache ?? false)

        let conflicts = ConflictDetector.detectConflicts(trip: trip, items: latestItems)
        let days = DayGrouper.groupByDay(trip: trip, items: latestItems).map { day -> DayUiModel in
            let distances = ItineraryDistanceCalculator.computeDaySegments(dayItemsInOrder: day.items)
            let items = day.items.enumerated().map { index, item -> ItineraryItemUiModel in
                ItineraryItemUiModel(
                    item: item,
                    conflicts: conflicts.filter { $0.itemIds.contains(item.id) },
                    distanceFromPreviousMiles: index == 0 ? nil : distances[safe: index - 1]?.distanceMiles
                )
            }
            return DayUiModel(date: day.date, items: items)
        }
        let unscheduled = DayGrouper.unscheduledItems(latestItems).map { item in
            ItineraryItemUiModel(item: item, conflicts: conflicts.filter { $0.itemIds.contains(item.id) }, distanceFromPreviousMiles: nil)
        }

        uiState.isLoading = false
        uiState.trip = trip
        uiState.days = days
        uiState.unscheduledItems = unscheduled
        uiState.hasBlockingConflicts = conflicts.contains { $0.severity == .blocking }
        uiState.isOffline = isOffline
        uiState.error = nil
    }

    private func move(itemId: String, delta: Int) {
        guard let trip = latestTrip, let item = latestItems.first(where: { $0.id == itemId }) else { return }
        let dayItems: [TripItem]
        if let date = item.date {
            dayItems = DayGrouper.groupByDay(trip: trip, items: latestItems).first { $0.date == date }?.items ?? []
        } else {
            dayItems = DayGrouper.unscheduledItems(latestItems)
        }
        guard let currentIndex = dayItems.firstIndex(where: { $0.id == itemId }) else { return }
        let targetIndex = currentIndex + delta
        guard dayItems.indices.contains(targetIndex) else { return }
        var reordered = dayItems
        let moved = reordered.remove(at: currentIndex)
        reordered.insert(moved, at: targetIndex)
        Task {
            let result = await reorderTripItemsUseCase(tripId: tripId, orderedItemIds: reordered.map { $0.id })
            if case .failure = result {
                uiState.transientMessage = "Couldn't reorder — try again."
            }
        }
    }

    private func deletePendingItem() {
        guard let itemId = uiState.pendingDeleteItemId else { return }
        uiState.pendingDeleteItemId = nil
        Task {
            let result = await tripRepository.deleteTripItem(tripId: tripId, itemId: itemId)
            if case .failure = result {
                uiState.transientMessage = "Couldn't remove that item — try again."
            }
        }
    }
}

private extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}
