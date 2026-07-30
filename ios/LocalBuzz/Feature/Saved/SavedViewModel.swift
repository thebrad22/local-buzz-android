import Foundation

/// Resolves every saved `SavedItem` into a real entity (`SavedEntry`) so the
/// list renders cards instead of bare references — a small, bounded
/// concurrent fan-out per saved-list change (`TaskGroup`, matching Android's
/// `coroutineScope { async }`), not a paginated query. Owns its `uid` at
/// construction, and its route creates a *fresh* instance every navigation
/// (`DetailRoute.saved`'s container), which is what makes "no previous user's
/// saved content after sign-out" hold. Mirrors Android's `SavedViewModel`.
@MainActor
final class SavedViewModel: ObservableObject {
    @Published private(set) var uiState = SavedUiState()

    private let uid: String?
    private let savedItemRepository: SavedItemRepository
    private let eventRepository: EventRepository
    private let specialRepository: SpecialRepository
    private let businessRepository: BusinessRepository
    private let homeLocationStore: HomeLocationStore
    private var subscriptionTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.savedItemRepository = dependencies.savedItemRepository
        self.eventRepository = dependencies.eventRepository
        self.specialRepository = dependencies.specialRepository
        self.businessRepository = dependencies.businessRepository
        self.homeLocationStore = dependencies.homeLocationStore
        if let uid {
            subscribe(uid)
        } else {
            uiState.isLoading = false
            uiState.errorMessage = "Sign in to see your saved items."
        }
    }

    deinit { subscriptionTask?.cancel() }

    func onAction(_ action: SavedUiAction) {
        switch action {
        case .selectTab(let tab): uiState.selectedTab = tab
        case .changeEventSort(let sort):
            uiState.eventSort = sort
            uiState.events = Self.sortEvents(uiState.events, by: sort)
        case .changeSpecialSort(let sort):
            uiState.specialSort = sort
            uiState.specials = Self.sortSpecials(uiState.specials, by: sort)
        case .changeBusinessSort(let sort):
            uiState.businessSort = sort
            uiState.businesses = Self.sortBusinesses(uiState.businesses, by: sort)
        case .unsave(let entry): unsave(entry)
        case .retry: if let uid { subscribe(uid) }
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func subscribe(_ currentUid: String) {
        subscriptionTask?.cancel()
        let stream = savedItemRepository.observeSavedItems(uid: currentUid)
        subscriptionTask = Task { [weak self] in
            for await result in stream {
                guard let self, !Task.isCancelled else { return }
                switch result {
                case .success(let items): await self.resolveAndApply(items)
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = "Couldn't load your saved items."
                }
            }
        }
    }

    private func resolveAndApply(_ items: [SavedItem]) async {
        uiState.isLoading = true
        let center = await homeLocationStore.loadActiveLocation()?.geo
        let eventRepository = eventRepository
        let specialRepository = specialRepository
        let businessRepository = businessRepository

        // Concurrent fan-out, results re-keyed by saved-item id so order is
        // restored deterministically before sorting.
        var resolved: [String: SavedEntry] = [:]
        await withTaskGroup(of: (String, SavedEntry).self) { group in
            for item in items {
                group.addTask {
                    switch item.entityType {
                    case .event:
                        switch await eventRepository.getEvent(eventId: item.entityId) {
                        case .success(let event):
                            return (item.id, .event(savedItem: item, event: event, distanceMiles: DetailSupport.distanceMiles(
                                center: center, latitude: event.geo?.latitude, longitude: event.geo?.longitude)))
                        case .failure: return (item.id, .unavailable(savedItem: item))
                        }
                    case .special:
                        switch await specialRepository.getSpecial(specialId: item.entityId) {
                        case .success(let special):
                            let businessName = await businessRepository.getBusiness(businessId: special.businessId).value?.name
                            return (item.id, .special(savedItem: item, special: special, businessName: businessName,
                                distanceMiles: DetailSupport.distanceMiles(
                                    center: center, latitude: special.geo?.latitude, longitude: special.geo?.longitude)))
                        case .failure: return (item.id, .unavailable(savedItem: item))
                        }
                    case .business:
                        switch await businessRepository.getBusiness(businessId: item.entityId) {
                        case .success(let business):
                            return (item.id, .business(savedItem: item, business: business, distanceMiles: DetailSupport.distanceMiles(
                                center: center, latitude: business.geo?.latitude, longitude: business.geo?.longitude)))
                        case .failure: return (item.id, .unavailable(savedItem: item))
                        }
                    case .unknown:
                        return (item.id, .unavailable(savedItem: item))
                    }
                }
            }
            for await (id, entry) in group { resolved[id] = entry }
        }

        let entries = items.compactMap { resolved[$0.id] }
        uiState.events = Self.sortEvents(entries.filter { $0.savedItem.entityType == .event }, by: uiState.eventSort)
        uiState.specials = Self.sortSpecials(entries.filter { $0.savedItem.entityType == .special }, by: uiState.specialSort)
        uiState.businesses = Self.sortBusinesses(entries.filter { $0.savedItem.entityType == .business }, by: uiState.businessSort)
        uiState.isLoading = false
        uiState.errorMessage = nil
    }

    private func unsave(_ entry: SavedEntry) {
        guard let uid else { return }
        let id = entry.savedItem.id
        guard !uiState.pendingUnsaveIds.contains(id) else { return }
        uiState.pendingUnsaveIds.insert(id)
        let repository = savedItemRepository
        let item = entry.savedItem
        Task { [weak self] in
            let result = await repository.unsaveItem(uid: uid, entityType: item.entityType, entityId: item.entityId)
            guard let self else { return }
            self.uiState.pendingUnsaveIds.remove(id)
            switch result {
            case .success:
                self.uiState.events.removeAll { $0.savedItem.id == id }
                self.uiState.specials.removeAll { $0.savedItem.id == id }
                self.uiState.businesses.removeAll { $0.savedItem.id == id }
            case .failure:
                self.uiState.transientMessage = "Couldn't remove — try again."
            }
        }
    }

    // MARK: Sorting (pure; unit-tested in Chunk7DetailTests)

    static func sortEvents(_ entries: [SavedEntry], by sort: EventSortOption) -> [SavedEntry] {
        switch sort {
        case .soonest:
            return entries.sorted { startAt($0) < startAt($1) }
        case .recentlySaved:
            return entries.sorted { savedAt($0) > savedAt($1) }
        case .nearest:
            return entries.sorted { ($0.distanceMiles ?? .greatestFiniteMagnitude) < ($1.distanceMiles ?? .greatestFiniteMagnitude) }
        }
    }

    static func sortSpecials(_ entries: [SavedEntry], by sort: SpecialSortOption) -> [SavedEntry] {
        switch sort {
        case .expiringSoon:
            return entries.sorted { expiresAt($0) < expiresAt($1) }
        case .recentlySaved:
            return entries.sorted { savedAt($0) > savedAt($1) }
        case .nearest:
            return entries.sorted { ($0.distanceMiles ?? .greatestFiniteMagnitude) < ($1.distanceMiles ?? .greatestFiniteMagnitude) }
        }
    }

    static func sortBusinesses(_ entries: [SavedEntry], by sort: BusinessSortOption) -> [SavedEntry] {
        switch sort {
        case .recentlySaved:
            return entries.sorted { savedAt($0) > savedAt($1) }
        case .nearest:
            return entries.sorted { ($0.distanceMiles ?? .greatestFiniteMagnitude) < ($1.distanceMiles ?? .greatestFiniteMagnitude) }
        case .name:
            return entries.sorted { businessName($0) < businessName($1) }
        }
    }

    private static func startAt(_ entry: SavedEntry) -> Date {
        if case .event(_, let event, _) = entry { return event.startAt }
        return .distantFuture
    }

    private static func expiresAt(_ entry: SavedEntry) -> Date {
        if case .special(_, let special, _, _) = entry { return special.expiresAt }
        return .distantFuture
    }

    private static func savedAt(_ entry: SavedEntry) -> Date {
        entry.savedItem.createdAt ?? .distantPast
    }

    private static func businessName(_ entry: SavedEntry) -> String {
        if case .business(_, let business, _) = entry { return business.name }
        return ""
    }
}
