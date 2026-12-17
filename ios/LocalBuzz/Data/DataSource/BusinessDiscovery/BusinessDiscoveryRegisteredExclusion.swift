import FirebaseFirestore
import Foundation

/// Drops any discovered candidate that actually matches a business already
/// registered on LocalBuzz. Port of Android's
/// `BusinessDiscoveryRegisteredExclusion.kt` (a bounded geo query over
/// active businesses, matched on normalized name + proximity).
final class BusinessDiscoveryRegisteredExclusion {
    private let firestore: () -> Firestore

    init(firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firestore = firestore
    }

    func exclude(
        candidates: [DiscoveredBusinessCandidate],
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double
    ) async -> [DiscoveredBusinessCandidate] {
        guard !candidates.isEmpty else { return candidates }

        let registered = await fetchNearbyActiveBusinesses(
            destinationLatitude: destinationLatitude, destinationLongitude: destinationLongitude, radiusMiles: radiusMiles
        )
        guard !registered.isEmpty else { return candidates }

        return candidates.filter { candidate in
            let candidateName = Self.normalizeName(candidate.name)
            let matchesExisting = registered.contains { business in
                guard business.normalizedName == candidateName else { return false }
                if let candidateLatitude = candidate.latitude, let candidateLongitude = candidate.longitude,
                   let businessLatitude = business.latitude, let businessLongitude = business.longitude {
                    return GeoDistance.haversineDistanceMiles(
                        latitude1: candidateLatitude, longitude1: candidateLongitude,
                        latitude2: businessLatitude, longitude2: businessLongitude
                    ) <= Self.samePlaceDistanceMiles
                }
                // Coordinates missing on one side -- a matching name is still a meaningful signal.
                return true
            }
            return !matchesExisting
        }
    }

    private struct RegisteredBusinessSummary {
        let normalizedName: String
        let latitude: Double?
        let longitude: Double?
    }

    private func fetchNearbyActiveBusinesses(
        destinationLatitude: Double, destinationLongitude: Double, radiusMiles: Double
    ) async -> [RegisteredBusinessSummary] {
        let collection = firestore().collection(FirestorePaths.businesses)
        guard let page = try? await GeoQueryExecutor.queryWithinRadius(
            collection: collection,
            applyFilters: { $0.whereField("status", isEqualTo: "active") },
            centerLatitude: destinationLatitude,
            centerLongitude: destinationLongitude,
            radiusMiles: radiusMiles + Self.fetchBufferMiles,
            limit: Self.maxActiveBusinessesScanned
        ) else { return [] }

        return page.matches.map { match in
            let doc = match.document
            let normalizedName = (doc.get("normalizedName") as? String) ?? Self.normalizeName((doc.get("name") as? String) ?? "")
            let geoPoint = doc.get("geo") as? GeoPoint
            return RegisteredBusinessSummary(normalizedName: normalizedName, latitude: geoPoint?.latitude, longitude: geoPoint?.longitude)
        }
    }

    private static func normalizeName(_ value: String) -> String {
        value.lowercased()
            .replacingOccurrences(of: "[^a-z0-9]+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespaces)
    }

    private static let samePlaceDistanceMiles = 0.25
    private static let fetchBufferMiles = 5.0
    private static let maxActiveBusinessesScanned = 500
}
