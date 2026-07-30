import FirebaseFirestore
import Foundation

/// Best-effort "has anyone triggered event discovery for this location in
/// the last week" gate, keyed on a coarse geohash bucket rather than
/// per-user -- whichever signed-in user opens a given location first each
/// week wins a Firestore-transaction race to claim
/// `discoveryRuns/{locationKey}` and pays for that one Gemini call; every
/// other user who opens the same location before the bucket goes stale
/// again just sees the cached results `ExternalEventDiscoveryRepositoryImpl`
/// already published there. Mirrors Android's `LocationDiscoveryTrigger.kt`
/// and satisfies the `LocationDiscoveryTrigger` protocol
/// `HomeViewModel`/`ExploreViewModel` already call against (see that
/// protocol's doc comment: "until Chunk 10 lands and supplies a real
/// implementation via `AppDependencies`").
///
/// Deliberately a client-side transaction, not a scheduled Cloud Function --
/// this project has no deployed Functions (Spark plan). Never surfaces
/// failures to its caller -- a lost claim race, a Firestore error, or Gemini
/// being unavailable are all just "don't discover this time," never
/// something that should block or error the location-open flow that
/// triggers this.
final class DefaultLocationDiscoveryTrigger: LocationDiscoveryTrigger {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let discoveryRepository: ExternalEventDiscoveryRepository

    init(
        firebaseAvailability: FirebaseAvailability,
        firestore: @escaping () -> Firestore = { Firestore.firestore() },
        discoveryRepository: ExternalEventDiscoveryRepository
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
        self.discoveryRepository = discoveryRepository
    }

    func maybeTriggerWeeklyDiscovery(destinationLabel: String, geo: GeoLocation) async {
        guard firebaseAvailability.isConfigured else { return }
        let trimmed = destinationLabel.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty, trimmed.count <= Self.maxLabelLength else { return }

        guard await claimLocation(label: trimmed, geo: geo) else { return }
        await runDiscovery(destinationLabel: trimmed, geo: geo)
    }

    /// `true` when this call won the claim (missing doc, or one older than the staleness window) -- `false` means another user already refreshed this bucket recently, or the transaction itself failed.
    private func claimLocation(label: String, geo: GeoLocation) async -> Bool {
        let ref = firestore().collection(Self.collection).document(Self.locationKey(geo))
        let now = Date()

        let isStale = try? await Self.runTransaction(firestore()) { transaction -> Bool in
            let snapshot = try transaction.getDocument(ref)
            let lastRunAt = (snapshot.get(Self.fieldLastRunAt) as? Timestamp)?.dateValue()
            let stale = lastRunAt == nil || lastRunAt! < now.addingTimeInterval(-Self.staleAfterSeconds)
            if stale {
                transaction.setData(
                    [Self.fieldLastRunAt: FieldValue.serverTimestamp(), Self.fieldLocationLabel: label],
                    forDocument: ref, merge: true
                )
            }
            return stale
        }
        return isStale ?? false
    }

    /// Mirrors Android's request shape (today -> +30 days, blank `tripId` since results publish directly, not to a trip).
    private func runDiscovery(destinationLabel: String, geo: GeoLocation) async {
        let today = CalendarDate.from(date: Date(), zone: TimeZone(identifier: "UTC")!)
        let request = EventDiscoverySearchRequest(
            tripId: "", destinationLabel: destinationLabel, destinationGeo: geo, destinationTimezone: "UTC",
            startDate: today, endDate: today.adding(days: Int(Self.searchWindowDays)), radiusMiles: Self.searchRadiusMiles
        )
        if case let .failure(error) = await discoveryRepository.searchEvents(request: request) {
            NSLog("[\(Self.TAG)] runDiscovery: failed -- \(error)")
        }
    }

    private static func locationKey(_ geo: GeoLocation) -> String {
        Geohash.encode(latitude: geo.latitude, longitude: geo.longitude, precision: locationKeyPrecision)
    }

    private static func runTransaction<T>(_ db: Firestore, _ updateBlock: @escaping (Transaction) throws -> T) async throws -> T {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<T, Error>) in
            db.runTransaction({ transaction, errorPointer -> Any? in
                do {
                    return try updateBlock(transaction)
                } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }, completion: { result, error in
                if let error {
                    continuation.resume(throwing: error)
                } else {
                    continuation.resume(returning: result as! T) // swiftlint:disable:this force_cast
                }
            })
        }
    }

    private static let TAG = "LocationDiscoveryTrigger"
    private static let collection = "discoveryRuns"
    private static let fieldLastRunAt = "lastRunAt"
    private static let fieldLocationLabel = "locationLabel"
    private static let maxLabelLength = 200
    private static let staleAfterSeconds: TimeInterval = 7 * 24 * 3600
    private static let searchWindowDays: Double = 30
    private static let searchRadiusMiles = 25.0
    /// ~0.61km geohash cells -- coarse enough that nearby users share one weekly-discovery bucket instead of each re-triggering for a slightly different point.
    private static let locationKeyPrecision = 6
}
