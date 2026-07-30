import FirebaseAuth
import Foundation

/// Calls Gemini **directly from the app** instead of the never-deployed
/// `discoverExternalEvents` Cloud Function -- this project stays on the
/// free Firebase Spark plan, which cannot host any Cloud Function at all
/// (`GEMINI_EVENT_DISCOVERY.md` describes the originally-designed
/// Cloud-Function architecture; Android's own shipped implementation
/// deviates from that doc for exactly this reason -- see
/// `ExternalEventDiscoveryRepositoryImpl.kt`'s doc comment, which this
/// mirrors). Preserves `ExternalEventDiscoveryRepository`'s interface
/// exactly, so a future Trips UI chunk's call site needs no changes.
///
/// Beyond a trip-scoped search, `searchEvents` also auto-publishes every
/// validated candidate straight into Firestore as a live `published`
/// `Event` doc (`publishDiscoveredEvents`), including a `CLGeocoder`
/// fallback (via `OnboardingLocationService`) for candidates Gemini didn't
/// give raw coordinates for.
final class ExternalEventDiscoveryRepositoryImpl: ExternalEventDiscoveryRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let auth: () -> Auth
    private let searchProvider: GroundedEventSearchProvider
    private let extractionProvider: EventExtractionProvider
    private let candidateValidator: EventDiscoveryCandidateValidator
    private let registeredExclusion: EventDiscoveryRegisteredExclusion
    private let quotaClient: EventDiscoveryQuotaClient
    private let eventRepository: EventRepository
    private let locationService: OnboardingLocationService

    init(
        firebaseAvailability: FirebaseAvailability,
        auth: @escaping () -> Auth = { Auth.auth() },
        searchProvider: GroundedEventSearchProvider = GeminiGroundedEventSearchProvider(),
        extractionProvider: EventExtractionProvider = GeminiEventExtractionProvider(),
        candidateValidator: EventDiscoveryCandidateValidator = EventDiscoveryCandidateValidator(),
        registeredExclusion: EventDiscoveryRegisteredExclusion = EventDiscoveryRegisteredExclusion(),
        quotaClient: EventDiscoveryQuotaClient,
        eventRepository: EventRepository,
        locationService: OnboardingLocationService = DefaultOnboardingLocationService()
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.auth = auth
        self.searchProvider = searchProvider
        self.extractionProvider = extractionProvider
        self.candidateValidator = candidateValidator
        self.registeredExclusion = registeredExclusion
        self.quotaClient = quotaClient
        self.eventRepository = eventRepository
        self.locationService = locationService
    }

    func peekQuota() async -> DomainResult<EventDiscoveryQuotaState> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let uid = auth().currentUser?.uid else { return .failure(.notAuthenticated) }
        return .success(await quotaClient.peek(uid: uid))
    }

    func searchEvents(request: EventDiscoverySearchRequest) async -> DomainResult<EventDiscoverySearchResult> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let uid = auth().currentUser?.uid else { return .failure(.notAuthenticated) }
        if let message = Self.validationMessage(for: request) { return .failure(.validation(message: message)) }

        guard searchProvider.isConfigured else {
            let quotaPeek = await quotaClient.peek(uid: uid)
            return .success(EventDiscoverySearchResult(
                status: .serviceNotConfigured, candidates: [], message: "External event search isn't set up yet.",
                quota: quotaPeek, fromCache: false, nextCacheCursor: nil
            ))
        }

        let quotaPeek = await quotaClient.peek(uid: uid)
        guard quotaPeek.remaining > 0 else { return .failure(.quotaExceeded) }
        let consumed = await quotaClient.tryConsume(uid: uid)
        guard consumed.allowed else { return .failure(.quotaExceeded) }

        guard let grounded = await searchProvider.search(request: request) else {
            return .success(Self.emptyResult(quota: consumed.state))
        }

        let rawEvents = await extractionProvider.extract(grounded: grounded, request: request)
        let validated = candidateValidator.validate(rawEvents: rawEvents, request: request)
        let finalCandidates = await registeredExclusion.exclude(
            candidates: validated.candidates,
            destinationLatitude: request.destinationGeo.latitude,
            destinationLongitude: request.destinationGeo.longitude,
            radiusMiles: request.radiusMiles
        )
        let rejectedCount = validated.rejectedCount + (validated.candidates.count - finalCandidates.count)

        await publishDiscoveredEvents(uid: uid, candidates: finalCandidates, request: request)

        let reconciledCandidates = await reconcileWithFirestore(candidates: finalCandidates, request: request)

        let status: EventDiscoveryResultStatus
        if reconciledCandidates.isEmpty {
            status = .empty
        } else if rejectedCount > 0 || reconciledCandidates.count < finalCandidates.count {
            status = .partial
        } else {
            status = .ok
        }
        let message: String?
        switch status {
        case .empty:
            message = rawEvents.isEmpty
                ? "No events were found for this search."
                : "Search found information, but nothing could be verified as a real, dated event."
        case .partial:
            message = "Some results couldn't be fully verified, or were already on LocalBuzz, and were excluded."
        default:
            message = nil
        }

        return .success(EventDiscoverySearchResult(
            status: status, candidates: reconciledCandidates, message: message,
            quota: consumed.state, fromCache: false, nextCacheCursor: nil
        ))
    }

    /// Reads the just-published candidates back from Firestore's own
    /// geohash-indexed nearby query instead of trusting Gemini's in-memory
    /// response as the results' source of truth -- matched by
    /// `sourceUrl` since `Event` carries that but not the discovery-only
    /// fields a name match would need. Falls back to the unreconciled
    /// `candidates` if the readback query itself fails.
    private func reconcileWithFirestore(
        candidates: [DiscoveredEventCandidate], request: EventDiscoverySearchRequest
    ) async -> [DiscoveredEventCandidate] {
        guard !candidates.isEmpty else { return candidates }

        let readback = await eventRepository.queryPublishedEventsNear(
            centerLatitude: request.destinationGeo.latitude, centerLongitude: request.destinationGeo.longitude,
            radiusMiles: request.radiusMiles, category: nil, limit: Self.reconcileQueryLimit
        )
        guard case let .success(page) = readback else {
            NSLog("[\(Self.TAG)] reconcileWithFirestore: readback failed -- falling back to unreconciled candidates")
            return candidates
        }

        let bySourceUrl = Dictionary(candidates.map { ($0.sourceUrl, $0) }, uniquingKeysWith: { first, _ in first })
        return page.matches.compactMap { match in
            match.item.sourceUrl.flatMap { bySourceUrl[$0] }
        }
    }

    private func publishDiscoveredEvents(uid: String, candidates: [DiscoveredEventCandidate], request: EventDiscoverySearchRequest) async {
        for candidate in candidates {
            guard let located = await resolveLocation(candidate: candidate, request: request) else {
                NSLog("[\(Self.TAG)] publishDiscoveredEvents: skipping '\(candidate.title)' -- no coordinates and geocoding found none")
                continue
            }
            let normalizedTitle = candidate.title.trimmingCharacters(in: .whitespaces).lowercased()
            let result = await eventRepository.createDiscoveredEvent(
                ownerUid: uid, title: candidate.title, normalizedTitle: normalizedTitle, description: candidate.description,
                category: candidate.category ?? .other, organizerName: candidate.organizerName, venueName: candidate.venueName,
                geo: located.geo, geohash: located.geohash, city: located.city, state: located.state, country: located.country,
                startAt: candidate.startAt, endAt: candidate.endAt, cost: Self.toCost(candidate), ticketUrl: candidate.ticketUrl,
                sourceUrl: candidate.sourceUrl, sourceName: candidate.sourceName, confidence: candidate.confidence
            )
            switch result {
            case let .success(eventId): NSLog("[\(Self.TAG)] publishDiscoveredEvents: published '\(candidate.title)' as \(eventId)")
            case let .failure(error): NSLog("[\(Self.TAG)] publishDiscoveredEvents: failed for '\(candidate.title)' -- \(error)")
            }
        }
    }

    private struct ResolvedLocation {
        let geo: GeoLocation
        let geohash: String
        let city: String?
        let state: String?
        let country: String?
    }

    /// Prefers Gemini's own coordinates when present (rare); otherwise
    /// forward-geocodes the candidate's venue/address text, qualified with
    /// the search destination. `nil` when there's nothing to geocode or the
    /// geocoder finds nothing.
    private func resolveLocation(candidate: DiscoveredEventCandidate, request: EventDiscoverySearchRequest) async -> ResolvedLocation? {
        if let latitude = candidate.latitude, let longitude = candidate.longitude {
            return ResolvedLocation(
                geo: GeoLocation(latitude: latitude, longitude: longitude),
                geohash: Geohash.encode(latitude: latitude, longitude: longitude),
                city: nil, state: nil, country: nil
            )
        }

        let locationText = [candidate.venueName, candidate.address].compactMap { $0 }.joined(separator: ", ")
        guard !locationText.isEmpty else { return nil }
        let query = "\(locationText), \(request.destinationLabel)"

        guard case let .success(matches) = await locationService.searchByQuery(query),
              let match = matches.first(where: { $0.geo != nil }),
              let geo = match.geo
        else { return nil }

        return ResolvedLocation(
            geo: geo, geohash: match.geohash ?? Geohash.encode(latitude: geo.latitude, longitude: geo.longitude),
            city: match.city, state: match.state, country: match.country
        )
    }

    private static func toCost(_ candidate: DiscoveredEventCandidate) -> Cost? {
        let type: CostType
        switch candidate.costType {
        case .free: type = .free
        case .fixed: type = .fixed
        case .range: type = .range
        case .unknown, nil: return nil
        }
        return Cost(type: type, minAmount: candidate.minimumCost, maxAmount: candidate.maximumCost, currency: candidate.currency)
    }

    private static func emptyResult(quota: EventDiscoveryQuotaState) -> EventDiscoverySearchResult {
        EventDiscoverySearchResult(
            status: .empty, candidates: [], message: "No events were found for this search.",
            quota: quota, fromCache: false, nextCacheCursor: nil
        )
    }

    /// Mirrors `DiscoverExternalEventsRequestSchema`'s bounds; `nil` means valid.
    private static func validationMessage(for request: EventDiscoverySearchRequest) -> String? {
        if request.destinationLabel.isEmpty || request.destinationLabel.count > 200 { return "Destination is required." }
        if !GeoLocation.isValidLatitude(request.destinationGeo.latitude) { return "Invalid destination latitude." }
        if !GeoLocation.isValidLongitude(request.destinationGeo.longitude) { return "Invalid destination longitude." }
        if request.radiusMiles < 1.0 || request.radiusMiles > 200.0 { return "Search radius must be between 1 and 200 miles." }
        if request.endDate < request.startDate { return "End date must be on or after start date." }
        return nil
    }

    private static let TAG = "ExternalEventDiscovery"
    /// Comfortably above the 50-candidate search cap so an area with many pre-existing published events can't push a just-published candidate off the readback page before it's found.
    private static let reconcileQueryLimit = 150
}
