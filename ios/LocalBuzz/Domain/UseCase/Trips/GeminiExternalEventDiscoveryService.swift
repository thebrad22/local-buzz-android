import Foundation

/// The real `ExternalEventDiscoveryService` implementation Trips Core's own
/// forward-looking doc comment (`ExternalEventDiscoveryService.swift`) asked
/// for -- a drop-in replacement for `NotConfiguredExternalEventDiscoveryService`,
/// backed by this chunk's real `ExternalEventDiscoveryRepository`. Mirrors
/// Android's `GeminiExternalEventDiscoveryService.kt`.
///
/// Adapts between Trips Core's simpler, non-paginated, non-quota-aware
/// contract (`TripGeminiContracts.swift`) and this chunk's richer
/// `EventDiscoverySearchRequest`/`EventDiscoverySearchResult` (categories,
/// filters, quota, pagination). Two fields are always lossy in this
/// direction, deliberately rather than by omission:
/// - `ExternalEventCandidate.imageUrl` is always `nil` -- this chunk's
///   discovery pipeline never extracts an image, so there is nothing
///   honest to put there.
/// - `ExternalEventCandidate.address` is always `nil` -- a discovered
///   candidate only ever carries a single free-text address line
///   (`DiscoveredEventCandidate.address`), and splitting that into
///   `Address`'s structured fields would mean guessing at a split point,
///   which is exactly the kind of invented-fact this feature's factuality
///   rules forbid.
///
/// Not wired into any Trips UI yet -- Trips Core's own screens (Chunk 9b)
/// are unwritten on iOS, so there is no call site to swap onto this the way
/// Android's `AddEventViewModel` will eventually be. Available for that
/// future chunk to construct via `ExternalEventDiscoveryRepository`.
final class GeminiExternalEventDiscoveryService: ExternalEventDiscoveryService {
    private let repository: ExternalEventDiscoveryRepository

    init(repository: ExternalEventDiscoveryRepository) {
        self.repository = repository
    }

    func discover(request: ExternalEventDiscoveryRequest) async -> ExternalEventDiscoveryResult {
        guard let destinationGeo = request.destinationGeo,
              let destinationLabel = request.destinationLabel,
              !destinationLabel.isEmpty
        else {
            return ExternalEventDiscoveryResult(
                status: .notConfigured, candidates: [], message: "Set a trip destination first to search for events."
            )
        }

        var seenCategories = Set<EventCategory>()
        let categories = request.interests
            .compactMap(Self.mapInterestToEventCategory)
            .filter { seenCategories.insert($0).inserted }

        let bridgedRequest = EventDiscoverySearchRequest(
            tripId: request.tripId,
            destinationLabel: destinationLabel,
            destinationGeo: destinationGeo,
            // Trips Core's own contract doesn't carry a resolved timezone --
            // the device's own zone is a reasonable stand-in for "roughly
            // when local events happen," never presented to the user as the
            // destination's actual timezone.
            destinationTimezone: TimeZone.current.identifier,
            startDate: request.startDate,
            endDate: request.endDate,
            categories: categories
        )

        switch await repository.searchEvents(request: bridgedRequest) {
        case let .success(result):
            return result.toTripGeminiResult(maxResults: request.maxResults)
        case .failure:
            return ExternalEventDiscoveryResult(
                status: .failed, candidates: [], message: "Couldn't search for events right now. Try again shortly."
            )
        }
    }

    private static func mapInterestToEventCategory(_ interestId: String) -> EventCategory? {
        switch InterestCategory.fromId(interestId) {
        case .foodAndDrink: return .food
        case .liveMusic: return .liveMusic
        case .nightlife: return .nightlife
        case .sports: return .sports
        case .family: return .family
        case .outdoors: return .outdoors
        case .artsCulture: return .artsCulture
        case .shopping: return .shopping
        case .community: return .community
        case .festivals: return .festival
        case .wellness: return .wellness
        case .travel: return .travel
        case nil: return nil
        }
    }
}

private extension EventDiscoverySearchResult {
    func toTripGeminiResult(maxResults: Int) -> ExternalEventDiscoveryResult {
        let status: ExternalEventDiscoveryStatus
        switch self.status {
        case .ok, .empty: status = .ok
        case .partial: status = .partial
        case .serviceNotConfigured: status = .notConfigured
        case .unknown: status = .failed
        }
        return ExternalEventDiscoveryResult(
            status: status,
            candidates: candidates.prefix(maxResults).map { $0.toTripGeminiCandidate() },
            message: message
        )
    }
}

private extension DiscoveredEventCandidate {
    func toTripGeminiCandidate() -> ExternalEventCandidate {
        let zone = timezone.flatMap { TimeZone(identifier: $0) } ?? TimeZone.current
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let components = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: startAt)

        let startDateValue = CalendarDate(year: components.year ?? 1970, month: components.month ?? 1, day: components.day ?? 1)
        let startTimeValue = String(format: "%02d:%02d", components.hour ?? 0, components.minute ?? 0)
        let geo: GeoLocation? = (latitude != nil && longitude != nil) ? GeoLocation(latitude: latitude!, longitude: longitude!) : nil

        return ExternalEventCandidate(
            title: title,
            description: description,
            imageUrl: nil,
            startDate: startDateValue,
            startTime: startTimeValue,
            venueName: venueName,
            address: nil,
            geo: geo,
            costLabel: displayCost,
            sourceUrl: sourceUrl,
            sourceName: sourceName,
            sourceConfidence: confidence
        )
    }
}
