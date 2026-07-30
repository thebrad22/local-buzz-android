import Foundation

/// Lists saved events plus events published near the trip's destination, and
/// adds a chosen one as a `.localEvent` itinerary item. Timezone conversion
/// (`Event.startAt`, an `Instant`/`Date`) into the `TripItem`'s date-only
/// `CalendarDate` + `HH:mm` fields happens here, in the event's own timezone
/// if known — the concrete instance of "timezone-aware" scheduling this
/// chunk's brief calls for. Wires the real, already-shipped
/// `GeminiExternalEventDiscoveryService` (Chunk 10a) rather than Trips
/// Core's own `.notConfigured` stub — see `GeminiExternalEventDiscoveryService`'s
/// own doc comment, which asked this exact call site to do so once it
/// existed. Mirrors Android's `AddEventViewModel`.
@MainActor
final class AddEventViewModel: ObservableObject {
    @Published private(set) var uiState = AddEventUiState()

    private let tripId: String
    private let tripRepository: TripRepository
    private let eventRepository: EventRepository
    private let savedItemRepository: SavedItemRepository
    private let uid: String?
    private let discoveryService: ExternalEventDiscoveryService

    private var trip: Trip?
    private var nextSortOrder = 0

    private static let nearbyRadiusMiles = 25.0
    private static let nearbyLimit = 30

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        self.eventRepository = dependencies.eventRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.discoveryService = GeminiExternalEventDiscoveryService(repository: dependencies.externalEventDiscoveryRepository)
        load()
    }

    func onAction(_ action: AddEventUiAction) {
        switch action {
        case .addEvent(let event): addEvent(event)
        case .retry: load()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.error = nil
        Task {
            guard case .success(let loadedTrip) = await tripRepository.getTrip(tripId: tripId) else {
                uiState.isLoading = false
                return
            }
            trip = loadedTrip
            let items = (await tripRepository.getTripItems(tripId: tripId)).value ?? []
            nextSortOrder = items.count
            let addedIds = Set(items.compactMap { $0.eventId })

            var nearby: [Event] = []
            if let geo = loadedTrip.destinationGeo {
                let result = await eventRepository.queryPublishedEventsNear(
                    centerLatitude: geo.latitude, centerLongitude: geo.longitude, radiusMiles: Self.nearbyRadiusMiles, category: nil, limit: Self.nearbyLimit
                )
                nearby = result.value?.matches.map { $0.item } ?? []
            }

            let saved = await loadSavedEvents()
            let discovery = await discoveryService.discover(request: ExternalEventDiscoveryRequest(
                tripId: tripId, destinationLabel: loadedTrip.destinationLabel, destinationGeo: loadedTrip.destinationGeo,
                startDate: loadedTrip.startDate, endDate: loadedTrip.endDate, interests: loadedTrip.interests
            ))

            uiState.isLoading = false
            uiState.destinationLabel = loadedTrip.destinationLabel
            uiState.destinationConfigured = loadedTrip.destinationGeo != nil
            uiState.tripStartDate = loadedTrip.startDate
            uiState.tripEndDate = loadedTrip.endDate
            uiState.tripInterests = loadedTrip.interests
            uiState.discoveryResult = discovery
            uiState.savedEvents = saved
            uiState.nearbyEvents = nearby
            uiState.addedEventIds = addedIds
        }
    }

    private func loadSavedEvents() async -> [Event] {
        guard let uid else { return [] }
        var savedItems: [SavedItem] = []
        for await result in savedItemRepository.observeSavedItems(uid: uid) {
            savedItems = result.value ?? []
            break
        }
        let eventIds = savedItems.filter { $0.entityType == .event }.map { $0.entityId }
        let repository = eventRepository
        return await withTaskGroup(of: Event?.self) { group in
            for id in eventIds {
                group.addTask { (await repository.getEvent(eventId: id)).value }
            }
            var events: [Event] = []
            for await event in group { if let event { events.append(event) } }
            return events
        }
    }

    private func addEvent(_ event: Event) {
        guard let currentTrip = trip, !uiState.addedEventIds.contains(event.id) else { return }
        uiState.addingEventId = event.id
        Task {
            let zone = event.timezone.flatMap { TimeZone(identifier: $0) }
                ?? currentTrip.timezone.flatMap { TimeZone(identifier: $0) }
                ?? .current
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = zone
            let startComponents = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: event.startAt)
            let startDate = CalendarDate(year: startComponents.year ?? 1970, month: startComponents.month ?? 1, day: startComponents.day ?? 1)
            let startTime = String(format: "%02d:%02d", startComponents.hour ?? 0, startComponents.minute ?? 0)
            let endTime: String? = event.endAt.map { endAt in
                let endComponents = calendar.dateComponents([.hour, .minute], from: endAt)
                return String(format: "%02d:%02d", endComponents.hour ?? 0, endComponents.minute ?? 0)
            }

            let result = await tripRepository.createTripItem(
                tripId: tripId, type: .localEvent, eventId: event.id, externalEventSnapshot: nil,
                title: event.title, date: startDate, startTime: startTime, endTime: endTime, timezone: zone.identifier,
                venueName: event.venueName, address: event.address, geo: event.geo, costLabel: event.cost?.toLabel(),
                sourceType: event.sourceType == .unknown ? .business : event.sourceType,
                sourceUrl: nil, sourceName: nil, notes: nil, sortOrder: nextSortOrder, isFixed: false
            )
            switch result {
            case .success:
                nextSortOrder += 1
                uiState.addingEventId = nil
                uiState.addedEventIds.insert(event.id)
                uiState.transientMessage = "Added to your trip."
            case .failure:
                uiState.addingEventId = nil
                uiState.transientMessage = "Couldn't add that event — try again."
            }
        }
    }
}

/// Not `private` — kept unit-testable (`Chunk9bTripsTests`) the way Chunk
/// 6's own pure formatting/filter logic is, rather than only exercised
/// indirectly through `AddEventViewModel`.
extension Cost {
    func toLabel() -> String? {
        switch type {
        case .free: return "Free"
        case .fixed: return minAmount.map { Self.formatAmount($0, currency) }
        case .range:
            if let minAmount, let maxAmount { return "\(Self.formatAmount(minAmount, currency))–\(Self.formatAmount(maxAmount, currency))" }
            return displayLabel
        case .unknown: return displayLabel
        }
    }

    private static func formatAmount(_ amount: Double, _ currency: String?) -> String {
        let symbol = (currency?.isEmpty ?? true) || currency == "USD" ? "$" : "\(currency!) "
        return amount == amount.rounded() ? "\(symbol)\(Int(amount))" : "\(symbol)\(amount)"
    }
}
