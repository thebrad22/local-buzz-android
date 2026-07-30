import FirebaseFirestore
import Foundation

/// Mirrors Android's `BusinessRepositoryImpl`.
final class BusinessRepositoryImpl: BusinessRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let eventRepository: EventRepository
    private let specialRepository: SpecialRepository

    init(
        firebaseAvailability: FirebaseAvailability,
        eventRepository: EventRepository,
        specialRepository: SpecialRepository,
        firestore: @escaping () -> Firestore = { Firestore.firestore() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.eventRepository = eventRepository
        self.specialRepository = specialRepository
        self.firestore = firestore
    }

    func getBusiness(businessId: String) async -> DomainResult<Business> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.businessDoc(businessId)).getDocument()
            return try snapshot.data(as: BusinessDto.self).toDomain()
        }
    }

    func observeBusiness(businessId: String) -> AsyncStream<DomainResult<CachedValue<Business>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.businessDoc(businessId)).snapshotStream() {
                            let business = try snapshot.data(as: BusinessDto.self).toDomain()
                            continuation.yield(CachedValue(value: business, isFromCache: snapshot.metadata.isFromCache))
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

    func createBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String,
        description: String?, email: String?, phone: String?, websiteUrl: String?, socialLinks: SocialLinks,
        address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?,
        timezone: String?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = businessCreateMap(
                ownerUid: ownerUid, name: name, normalizedName: normalizedName, slug: slug, category: category,
                description: description, email: email, phone: phone, websiteUrl: websiteUrl, socialLinks: socialLinks,
                address: address, geo: geo, geohash: geohash, city: city, state: state, country: country, timezone: timezone
            )
            let reference = self.firestore().collection(FirestorePaths.businesses).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func createDiscoveredBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String,
        description: String?, email: String?, phone: String?, websiteUrl: String?, geo: GeoLocation, geohash: String,
        city: String?, state: String?, country: String?, sourceUrl: String, sourceName: String, confidence: Double,
        hours: BusinessHours?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = businessDiscoveryCreateMap(
                ownerUid: ownerUid, name: name, normalizedName: normalizedName, slug: slug, category: category,
                description: description, email: email, phone: phone, websiteUrl: websiteUrl, geo: geo,
                geohash: geohash, city: city, state: state, country: country, sourceUrl: sourceUrl,
                sourceName: sourceName, confidence: confidence, hours: hours
            )
            let reference = self.firestore().collection(FirestorePaths.businesses).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?, websiteUrl: String?,
        socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = businessProfileUpdateMap(
                name: name, description: description, email: email, phone: phone, websiteUrl: websiteUrl,
                socialLinks: socialLinks, address: address, logoUrl: logoUrl, coverImageUrl: coverImageUrl
            )
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(map)
        }
    }

    func queryActiveBusinessesNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: String?, limit: Int
    ) async -> DomainResult<NearbyQueryPage<Business>> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.businesses)
            let applyFilters: (Query) -> Query = { query in
                let statusFiltered = query.whereField("status", isEqualTo: BusinessStatus.active.rawValue)
                return category.map { statusFiltered.whereField("category", isEqualTo: $0) } ?? statusFiltered
            }
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection, applyFilters: applyFilters, centerLatitude: centerLatitude,
                centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: limit
            )
            let matches = page.matches.compactMap { match -> NearbyMatch<Business>? in
                guard let business = try? match.document.data(as: BusinessDto.self).toDomain() else { return nil }
                return NearbyMatch(item: business, distanceMiles: match.distanceMiles)
            }
            return NearbyQueryPage(matches: matches, isFromCache: page.isFromCache)
        }
    }

    func submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod, businessEmail: String?,
        businessPhone: String?, evidenceStoragePath: String?, notes: String?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = businessVerificationRequestCreateMap(
                businessId: businessId, requesterUid: requesterUid, method: method, businessEmail: businessEmail,
                businessPhone: businessPhone, evidenceStoragePath: evidenceStoragePath, notes: notes
            )
            let reference = self.firestore().collection(FirestorePaths.businessVerificationRequests).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func getActiveEventsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Event]> {
        await firestoreCall(firebaseAvailability) {
            let now = Date()
            let published = await self.eventRepository.getPublishedEventsForBusiness(businessId: businessId, limit: limit).value ?? []
            return published.filter { ($0.endAt ?? $0.startAt) > now }
        }
    }

    func getActiveSpecialsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Special]> {
        await firestoreCall(firebaseAvailability) {
            let now = Date()
            let published = await self.specialRepository.getPublishedSpecialsForBusiness(businessId: businessId, limit: limit).value ?? []
            return published.filter { $0.expiresAt > now }
        }
    }
}
