import FirebaseFirestore
import Foundation

/// Drops any discovered candidate that actually matches an event already
/// published on LocalBuzz -- direct port of Android's
/// `EventDiscoveryRegisteredExclusion.kt`, matching on normalized title (+
/// start-time proximity, since two different events can share a
/// venue/name) instead of an exact-ID lookup.
final class EventDiscoveryRegisteredExclusion {
    private let firestore: () -> Firestore

    init(firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firestore = firestore
    }

    func exclude(
        candidates: [DiscoveredEventCandidate],
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double
    ) async -> [DiscoveredEventCandidate] {
        guard !candidates.isEmpty else { return candidates }

        let registered = await fetchNearbyPublishedEvents(
            destinationLatitude: destinationLatitude, destinationLongitude: destinationLongitude, radiusMiles: radiusMiles
        )
        guard !registered.isEmpty else { return candidates }

        return candidates.filter { candidate in
            let candidateTitle = Self.normalizeTitle(candidate.title)
            let matchesExisting = registered.contains { event in
                guard event.normalizedTitle == candidateTitle else { return false }
                guard abs(event.startAt.timeIntervalSince(candidate.startAt)) <= Self.sameEventTimeWindowSeconds else { return false }
                if let candidateLatitude = candidate.latitude, let candidateLongitude = candidate.longitude,
                   let eventLatitude = event.latitude, let eventLongitude = event.longitude {
                    return GeoDistance.haversineDistanceMiles(
                        latitude1: candidateLatitude, longitude1: candidateLongitude,
                        latitude2: eventLatitude, longitude2: eventLongitude
                    ) <= Self.samePlaceDistanceMiles
                }
                // Coordinates missing on one side -- a matching title + close start time is still a meaningful signal.
                return true
            }
            return !matchesExisting
        }
    }

    private struct RegisteredEventSummary {
        let normalizedTitle: String
        let startAt: Date
        let latitude: Double?
        let longitude: Double?
    }

    private func fetchNearbyPublishedEvents(
        destinationLatitude: Double, destinationLongitude: Double, radiusMiles: Double
    ) async -> [RegisteredEventSummary] {
        let collection = firestore().collection(FirestorePaths.events)
        guard let page = try? await GeoQueryExecutor.queryWithinRadius(
            collection: collection,
            applyFilters: { $0.whereField("status", isEqualTo: EventStatus.published.rawValue) },
            centerLatitude: destinationLatitude,
            centerLongitude: destinationLongitude,
            radiusMiles: radiusMiles + Self.fetchBufferMiles,
            limit: Self.maxPublishedEventsScanned
        ) else { return [] }

        return page.matches.compactMap { match in
            let doc = match.document
            guard let startAt = (doc.get("startAt") as? Timestamp)?.dateValue() else { return nil }
            let title: String
            if let normalized = doc.get("normalizedTitle") as? String {
                title = normalized
            } else if let rawTitle = doc.get("title") as? String {
                title = Self.normalizeTitle(rawTitle)
            } else {
                return nil
            }
            let geoPoint = doc.get("geo") as? GeoPoint
            return RegisteredEventSummary(normalizedTitle: title, startAt: startAt, latitude: geoPoint?.latitude, longitude: geoPoint?.longitude)
        }
    }

    private static func normalizeTitle(_ value: String) -> String {
        let lowered = value.lowercased()
        let normalized = lowered.replacingOccurrences(of: "[^a-z0-9]+", with: " ", options: .regularExpression)
        return normalized.trimmingCharacters(in: .whitespaces)
    }

    private static let samePlaceDistanceMiles = 0.25
    private static let fetchBufferMiles = 5.0
    private static let maxPublishedEventsScanned = 500
    private static let sameEventTimeWindowSeconds: TimeInterval = 12 * 3600
}
