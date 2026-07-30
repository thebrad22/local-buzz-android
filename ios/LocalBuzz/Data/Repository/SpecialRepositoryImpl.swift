import FirebaseFirestore
import Foundation

/// Mirrors Android's `SpecialRepositoryImpl`.
final class SpecialRepositoryImpl: SpecialRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getSpecial(specialId: String) async -> DomainResult<Special> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.specialDoc(specialId)).getDocument()
            return try snapshot.data(as: SpecialDto.self).toDomain()
        }
    }

    func observeSpecial(specialId: String) -> AsyncStream<DomainResult<CachedValue<Special>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.specialDoc(specialId)).snapshotStream() {
                            let special = try snapshot.data(as: SpecialDto.self).toDomain()
                            continuation.yield(CachedValue(value: special, isFromCache: snapshot.metadata.isFromCache))
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func createSpecial(
        ownerUid: String, businessId: String, title: String, normalizedTitle: String, description: String?,
        imageUrl: String?, originalPrice: Double?, offerPrice: Double?, currency: String?, couponCode: String?,
        terms: String?, startsAt: Date, expiresAt: Date, redemptionUrl: String?, redemptionInstructions: String?,
        inStore: Bool, online: Bool, quantityCap: Int?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = specialCreateMap(
                ownerUid: ownerUid, businessId: businessId, title: title, normalizedTitle: normalizedTitle,
                description: description, imageUrl: imageUrl, originalPrice: originalPrice, offerPrice: offerPrice,
                currency: currency, couponCode: couponCode, terms: terms, startsAt: startsAt, expiresAt: expiresAt,
                redemptionUrl: redemptionUrl, redemptionInstructions: redemptionInstructions, inStore: inStore,
                online: online, quantityCap: quantityCap, address: address, geo: geo, geohash: geohash, city: city,
                state: state, country: country, timezone: timezone
            )
            let reference = self.firestore().collection(FirestorePaths.specials).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func publishSpecial(specialId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).updateData(specialPublishMap())
        }
    }

    func queryPublishedSpecialsNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int
    ) async -> DomainResult<NearbyQueryPage<Special>> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.specials)
            let applyFilters: (Query) -> Query = { query in query.whereField("status", isEqualTo: SpecialStatus.published.rawValue) }
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection, applyFilters: applyFilters, centerLatitude: centerLatitude,
                centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: limit
            )
            let matches = page.matches.compactMap { match -> NearbyMatch<Special>? in
                guard let special = try? match.document.data(as: SpecialDto.self).toDomain() else { return nil }
                return NearbyMatch(item: special, distanceMiles: match.distanceMiles)
            }
            return NearbyQueryPage(matches: matches, isFromCache: page.isFromCache)
        }
    }

    func getSimilarSpecials(
        specialId: String, centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int
    ) async -> DomainResult<[NearbyMatch<Special>]> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.specials)
            let applyFilters: (Query) -> Query = { query in query.whereField("status", isEqualTo: SpecialStatus.published.rawValue) }
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection, applyFilters: applyFilters, centerLatitude: centerLatitude,
                centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: limit + 1
            )
            let now = Date()
            return page.matches
                .filter { $0.document.documentID != specialId }
                .compactMap { match -> NearbyMatch<Special>? in
                    guard let special = try? match.document.data(as: SpecialDto.self).toDomain() else { return nil }
                    return NearbyMatch(item: special, distanceMiles: match.distanceMiles)
                }
                .filter { $0.item.expiresAt > now }
                .prefix(limit)
                .map { $0 }
        }
    }

    func getPublishedSpecialsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Special]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().collection(FirestorePaths.specials)
                .whereField("businessId", isEqualTo: businessId)
                .whereField("status", isEqualTo: SpecialStatus.published.rawValue)
                .order(by: "expiresAt")
                .limit(to: limit)
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: SpecialDto.self).toDomain() }
        }
    }
}
