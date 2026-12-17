import FirebaseAuth
import Foundation

/// Calls Gemini **directly from the app** instead of the never-deployed
/// `discoverExternalBusinesses` Cloud Function — same accepted trade-off as
/// Android's `ExternalBusinessDiscoveryRepositoryImpl` and iOS's
/// `ExternalEventDiscoveryRepositoryImpl` (the Gemini key ships in the
/// app; quota enforcement is soft/client-side).
///
/// Same pipeline order as Android: validate -> service-configured check ->
/// quota peek/consume -> grounded search -> structured extraction ->
/// validate candidates -> exclude already-registered businesses ->
/// auto-publish each candidate as an `active` Business -> trigger event
/// discovery for the same destination (best-effort) -> read back from
/// Firestore -> build result. No shared cache, no pagination (same two
/// simplifications as Android).
final class ExternalBusinessDiscoveryRepositoryImpl: ExternalBusinessDiscoveryRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let auth: () -> Auth
    private let searchProvider: GroundedBusinessSearchProvider
    private let extractionProvider: BusinessExtractionProvider
    private let candidateValidator: BusinessDiscoveryCandidateValidator
    private let registeredExclusion: BusinessDiscoveryRegisteredExclusion
    private let quotaClient: BusinessDiscoveryQuotaClient
    private let businessRepository: BusinessRepository
    private let locationService: OnboardingLocationService
    private let eventDiscoveryRepository: ExternalEventDiscoveryRepository

    init(
        firebaseAvailability: FirebaseAvailability,
        auth: @escaping () -> Auth = { Auth.auth() },
        searchProvider: GroundedBusinessSearchProvider = GeminiGroundedBusinessSearchProvider(),
        extractionProvider: BusinessExtractionProvider = GeminiBusinessExtractionProvider(),
        candidateValidator: BusinessDiscoveryCandidateValidator = BusinessDiscoveryCandidateValidator(),
        registeredExclusion: BusinessDiscoveryRegisteredExclusion = BusinessDiscoveryRegisteredExclusion(),
        quotaClient: BusinessDiscoveryQuotaClient,
        businessRepository: BusinessRepository,
        locationService: OnboardingLocationService = DefaultOnboardingLocationService(),
        eventDiscoveryRepository: ExternalEventDiscoveryRepository
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.auth = auth
        self.searchProvider = searchProvider
        self.extractionProvider = extractionProvider
        self.candidateValidator = candidateValidator
        self.registeredExclusion = registeredExclusion
        self.quotaClient = quotaClient
        self.businessRepository = businessRepository
        self.locationService = locationService
        self.eventDiscoveryRepository = eventDiscoveryRepository
    }

    func searchBusinesses(request: BusinessDiscoverySearchRequest) async -> DomainResult<BusinessDiscoverySearchResult> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let uid = auth().currentUser?.uid else { return .failure(.notAuthenticated) }
        if let message = Self.validationMessage(for: request) { return .failure(.validation(message: message)) }

        guard searchProvider.isConfigured else {
            return .success(BusinessDiscoverySearchResult(
                status: .serviceNotConfigured, candidates: [], message: "External business search isn't set up yet.",
                quota: await quotaClient.peek(uid: uid), fromCache: false, nextCacheCursor: nil
            ))
        }

        let quotaPeek = await quotaClient.peek(uid: uid)
        guard quotaPeek.remaining > 0 else { return .failure(.quotaExceeded) }
        let consumed = await quotaClient.tryConsume(uid: uid)
        guard consumed.allowed else { return .failure(.quotaExceeded) }

        guard let grounded = await searchProvider.search(request: request) else {
            return .success(Self.emptyResult(quota: consumed.state))
        }

        let rawBusinesses = await extractionProvider.extract(grounded: grounded, request: request)
        let validated = candidateValidator.validate(rawBusinesses: rawBusinesses, request: request)
        let finalCandidates = await registeredExclusion.exclude(
            candidates: validated.candidates,
            destinationLatitude: request.destinationGeo.latitude,
            destinationLongitude: request.destinationGeo.longitude,
            radiusMiles: request.radiusMiles
        )
        let rejectedCount = validated.rejectedCount + (validated.candidates.count - finalCandidates.count)

        await publishDiscoveredBusinesses(uid: uid, candidates: finalCandidates, request: request)
        await triggerEventDiscovery(request: request)

        let reconciledCandidates = await reconcileWithFirestore(candidates: finalCandidates, request: request)

        let status: BusinessDiscoveryResultStatus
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
            message = rawBusinesses.isEmpty
                ? "No businesses were found for this search."
                : "Search found information, but nothing could be verified as a real, unregistered business."
        case .partial:
            message = "Some results couldn't be fully verified, or were already on LocalBuzz, and were excluded."
        default:
            message = nil
        }

        return .success(BusinessDiscoverySearchResult(
            status: status, candidates: reconciledCandidates, message: message,
            quota: consumed.state, fromCache: false, nextCacheCursor: nil
        ))
    }

    /// Reads the just-published candidates back from Firestore's geohash-indexed
    /// nearby query (matched on normalized name) so every candidate shown is
    /// confirmed to exist right now, ordered nearest-first. Falls back to the
    /// unreconciled `candidates` if the readback itself fails.
    private func reconcileWithFirestore(
        candidates: [DiscoveredBusinessCandidate], request: BusinessDiscoverySearchRequest
    ) async -> [DiscoveredBusinessCandidate] {
        guard !candidates.isEmpty else { return candidates }

        let readback = await businessRepository.queryActiveBusinessesNear(
            centerLatitude: request.destinationGeo.latitude, centerLongitude: request.destinationGeo.longitude,
            radiusMiles: request.radiusMiles, category: nil, limit: Self.reconcileQueryLimit
        )
        guard case let .success(page) = readback else {
            NSLog("[\(Self.TAG)] reconcileWithFirestore: readback failed -- falling back to unreconciled candidates")
            return candidates
        }

        let byNormalizedName = Dictionary(
            candidates.map { ($0.name.trimmingCharacters(in: .whitespaces).lowercased(), $0) },
            uniquingKeysWith: { first, _ in first }
        )
        return page.matches.compactMap { byNormalizedName[$0.item.normalizedName] }
    }

    /// Auto-publishes each validated candidate as a live, `active` Business
    /// doc so it shows up in Home/Explore immediately. Best-effort: one
    /// candidate failing to write never fails the search. Candidates with
    /// neither coordinates nor a geocodable address are skipped.
    private func publishDiscoveredBusinesses(
        uid: String, candidates: [DiscoveredBusinessCandidate], request: BusinessDiscoverySearchRequest
    ) async {
        for candidate in candidates {
            guard let located = await resolveLocation(candidate: candidate, request: request) else {
                NSLog("[\(Self.TAG)] publishDiscoveredBusinesses: skipping '\(candidate.name)' -- no coordinates and geocoding found none")
                continue
            }
            let normalizedName = candidate.name.trimmingCharacters(in: .whitespaces).lowercased()
            let slug = normalizedName
                .replacingOccurrences(of: "[^a-z0-9]+", with: "-", options: .regularExpression)
                .trimmingCharacters(in: CharacterSet(charactersIn: "-"))
            let result = await businessRepository.createDiscoveredBusiness(
                ownerUid: uid, name: candidate.name, normalizedName: normalizedName, slug: slug,
                category: candidate.category ?? "other", description: candidate.description,
                email: candidate.email, phone: candidate.phone, websiteUrl: candidate.websiteUrl,
                geo: located.geo, geohash: located.geohash, city: located.city, state: located.state, country: located.country,
                sourceUrl: candidate.sourceUrl, sourceName: candidate.sourceName, confidence: candidate.confidence,
                hours: Self.toBusinessHours(candidate.hours)
            )
            switch result {
            case let .success(businessId): NSLog("[\(Self.TAG)] publishDiscoveredBusinesses: published '\(candidate.name)' as \(businessId)")
            case let .failure(error): NSLog("[\(Self.TAG)] publishDiscoveredBusinesses: failed for '\(candidate.name)' -- \(error)")
            }
        }
    }

    /// Gemini's source text states hours in local wall-clock time with no
    /// reliable timezone signal -- the device's own zone is the same lossy
    /// stand-in Android uses. `nil` when the candidate has no hours at all.
    private static func toBusinessHours(_ hours: DiscoveredBusinessHours?) -> BusinessHours? {
        guard let hours, !hours.weekly.isEmpty else { return nil }
        return BusinessHours(
            timezone: TimeZone.current.identifier,
            weekly: hours.weekly.mapValues { day in
                DayHours(closed: day.closed, intervals: day.intervals.map { OpeningInterval(opensAt: $0.opensAt, closesAt: $0.closesAt) })
            }
        )
    }

    /// "Discover businesses" also discovers/auto-publishes local events for
    /// the same destination (separate quota). Best-effort: a failure here is
    /// only logged, never surfaced to the business search's caller.
    private func triggerEventDiscovery(request: BusinessDiscoverySearchRequest) async {
        let today = CalendarDate.from(date: Date(), zone: TimeZone.current)
        let eventRequest = EventDiscoverySearchRequest(
            tripId: "", destinationLabel: request.destinationLabel, destinationGeo: request.destinationGeo,
            destinationTimezone: "UTC", startDate: today, endDate: today.adding(days: Self.eventSearchWindowDays),
            radiusMiles: request.radiusMiles
        )
        if case let .failure(error) = await eventDiscoveryRepository.searchEvents(request: eventRequest) {
            NSLog("[\(Self.TAG)] triggerEventDiscovery: failed -- \(error)")
        }
    }

    private struct ResolvedLocation {
        let geo: GeoLocation
        let geohash: String
        let city: String?
        let state: String?
        let country: String?
    }

    /// Prefers Gemini's own coordinates (rare); otherwise forward-geocodes
    /// the address text qualified with the destination label.
    private func resolveLocation(candidate: DiscoveredBusinessCandidate, request: BusinessDiscoverySearchRequest) async -> ResolvedLocation? {
        if let latitude = candidate.latitude, let longitude = candidate.longitude {
            return ResolvedLocation(
                geo: GeoLocation(latitude: latitude, longitude: longitude),
                geohash: Geohash.encode(latitude: latitude, longitude: longitude),
                city: nil, state: nil, country: nil
            )
        }
        guard let address = candidate.address, !address.trimmingCharacters(in: .whitespaces).isEmpty else { return nil }
        let query = "\(address), \(request.destinationLabel)"
        guard case let .success(matches) = await locationService.searchByQuery(query),
              let match = matches.first(where: { $0.geo != nil }),
              let geo = match.geo
        else { return nil }
        return ResolvedLocation(
            geo: geo, geohash: match.geohash ?? Geohash.encode(latitude: geo.latitude, longitude: geo.longitude),
            city: match.city, state: match.state, country: match.country
        )
    }

    private static func emptyResult(quota: BusinessDiscoveryQuotaState) -> BusinessDiscoverySearchResult {
        BusinessDiscoverySearchResult(
            status: .empty, candidates: [], message: "No businesses were found for this search.",
            quota: quota, fromCache: false, nextCacheCursor: nil
        )
    }

    /// Mirrors `DiscoverExternalBusinessesRequestSchema`'s bounds; `nil` means valid.
    private static func validationMessage(for request: BusinessDiscoverySearchRequest) -> String? {
        if request.destinationLabel.trimmingCharacters(in: .whitespaces).isEmpty || request.destinationLabel.count > 200 { return "Destination is required." }
        if !GeoLocation.isValidLatitude(request.destinationGeo.latitude) { return "Invalid destination latitude." }
        if !GeoLocation.isValidLongitude(request.destinationGeo.longitude) { return "Invalid destination longitude." }
        if request.radiusMiles < 1.0 || request.radiusMiles > 200.0 { return "Search radius must be between 1 and 200 miles." }
        return nil
    }

    private static let TAG = "ExternalBusinessDiscovery"
    private static let eventSearchWindowDays = 30
    /// Comfortably above the 50-candidate search cap so many pre-existing active businesses can't push a just-published candidate off the readback page.
    private static let reconcileQueryLimit = 150
}
