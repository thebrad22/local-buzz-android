import FirebaseFirestore
import Foundation

/// Mirrors Android's `BusinessManagementRepositoryImpl`.
final class BusinessManagementRepositoryImpl: BusinessManagementRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let businessRepository: BusinessRepository
    private let myBusinessesDataSource: MyBusinessesDataSource
    private let businessMediaDataSource: BusinessMediaDataSource
    private let businessAnalyticsDataSource: BusinessAnalyticsDataSource

    init(
        firebaseAvailability: FirebaseAvailability,
        businessRepository: BusinessRepository,
        myBusinessesDataSource: MyBusinessesDataSource,
        businessMediaDataSource: BusinessMediaDataSource,
        businessAnalyticsDataSource: BusinessAnalyticsDataSource,
        firestore: @escaping () -> Firestore = { Firestore.firestore() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.businessRepository = businessRepository
        self.myBusinessesDataSource = myBusinessesDataSource
        self.businessMediaDataSource = businessMediaDataSource
        self.businessAnalyticsDataSource = businessAnalyticsDataSource
        self.firestore = firestore
    }

    // MARK: My Businesses

    func getMyBusinesses(uid: String) async -> DomainResult<[Business]> {
        await myBusinessesDataSource.getBusinessesFor(uid: uid)
    }

    func getEventsForBusiness(businessId: String, statuses: [EventStatus], limit: Int) async -> DomainResult<[Event]> {
        await firestoreCall(firebaseAvailability) {
            if statuses.isEmpty { return [] }
            let snapshot = try await self.firestore().collection(FirestorePaths.events)
                .whereField("businessId", isEqualTo: businessId)
                .whereField("status", in: statuses.map { $0.rawValue })
                .limit(to: limit)
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: EventDto.self).toDomain() }
        }
    }

    func getSpecialsForBusiness(businessId: String, statuses: [SpecialStatus], limit: Int) async -> DomainResult<[Special]> {
        await firestoreCall(firebaseAvailability) {
            if statuses.isEmpty { return [] }
            let snapshot = try await self.firestore().collection(FirestorePaths.specials)
                .whereField("businessId", isEqualTo: businessId)
                .whereField("status", in: statuses.map { $0.rawValue })
                .limit(to: limit)
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: SpecialDto.self).toDomain() }
        }
    }

    // MARK: Business registration / editing

    func registerBusiness(
        ownerUid: String, name: String, category: String, description: String?, email: String?, phone: String?,
        websiteUrl: String?, socialLinks: SocialLinks, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<String> {
        let normalizedName = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let slug = normalizedName
            .replacingOccurrences(of: "[^a-z0-9]+", with: "-", options: .regularExpression)
            .trimmingCharacters(in: CharacterSet(charactersIn: "-"))
        return await businessRepository.createBusiness(
            ownerUid: ownerUid, name: name, normalizedName: normalizedName, slug: slug, category: category,
            description: description, email: email, phone: phone, websiteUrl: websiteUrl, socialLinks: socialLinks,
            address: address, geo: geo, geohash: geohash, city: city, state: state, country: country, timezone: timezone
        )
    }

    func updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?, websiteUrl: String?,
        socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?
    ) async -> DomainResult<Void> {
        await businessRepository.updateBusinessProfile(
            businessId: businessId, name: name, description: description, email: email, phone: phone,
            websiteUrl: websiteUrl, socialLinks: socialLinks, address: address, logoUrl: logoUrl, coverImageUrl: coverImageUrl
        )
    }

    func updateBusinessLocation(
        businessId: String, category: String?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = businessLocationUpdateMap(
                category: category, address: address, geo: geo, geohash: geohash, city: city, state: state,
                country: country, timezone: timezone
            )
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(map)
        }
    }

    func updateBusinessHours(businessId: String, hours: BusinessHours) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(businessHoursUpdateMap(hours: hours))
        }
    }

    func updateProfileCompleteness(businessId: String, score: Int) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(businessProfileCompletenessMap(score: score))
        }
    }

    func removeLogo(businessId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map: [String: Any] = ["logoUrl": NSNull(), "updatedAt": FieldValue.serverTimestamp()]
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(map)
        }
    }

    func removeCover(businessId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map: [String: Any] = ["coverImageUrl": NSNull(), "updatedAt": FieldValue.serverTimestamp()]
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(map)
        }
    }

    func setBusinessStatus(businessId: String, status: BusinessStatus) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.businessDoc(businessId)).updateData(businessStatusTransitionMap(status: status))
        }
    }

    // MARK: Verification

    func submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod, businessEmail: String?,
        businessPhone: String?, evidenceStoragePath: String?, notes: String?
    ) async -> DomainResult<String> {
        await businessRepository.submitVerificationRequest(
            businessId: businessId, requesterUid: requesterUid, method: method, businessEmail: businessEmail,
            businessPhone: businessPhone, evidenceStoragePath: evidenceStoragePath, notes: notes
        )
    }

    // MARK: Media

    func uploadLogo(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await businessMediaDataSource.uploadLogo(businessId: businessId, localImageURL: localImageURL, onProgress: onProgress)
    }

    func uploadCover(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await businessMediaDataSource.uploadCover(businessId: businessId, localImageURL: localImageURL, onProgress: onProgress)
    }

    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await businessMediaDataSource.uploadEventImage(businessId: businessId, eventId: eventId, localImageURL: localImageURL, onProgress: onProgress)
    }

    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await businessMediaDataSource.uploadSpecialImage(businessId: businessId, specialId: specialId, localImageURL: localImageURL, onProgress: onProgress)
    }

    func uploadVerificationDocument(businessId: String, requestId: String, localURL: URL, mimeType: String, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await businessMediaDataSource.uploadVerificationDocument(businessId: businessId, requestId: requestId, localURL: localURL, mimeType: mimeType, onProgress: onProgress)
    }

    func deleteUploadedAsset(downloadURL: String) async -> DomainResult<Void> {
        await businessMediaDataSource.deleteUploadedAsset(downloadURL: downloadURL)
    }

    // MARK: Events

    func createEventDraft(
        eventId: String, ownerUid: String, businessId: String?, organizerName: String?, title: String,
        normalizedTitle: String, description: String?, category: EventCategory, imageUrl: String?, venueName: String?,
        address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?,
        timezone: String?, startAt: Date, endAt: Date?, cost: Cost?, ticketUrl: String?, familyFriendly: Bool?,
        ageRestriction: String?, capacity: Int?
    ) async -> DomainResult<Void> {
        let errors = EventFormValidation.validate(
            title: title, description: description, startAt: startAt, endAt: endAt, cost: cost,
            ticketUrl: ticketUrl, capacity: capacity
        )
        if !errors.isEmpty {
            return .failure(.validation(message: errors.joined(separator: "; ")))
        }

        return await firestoreCall(firebaseAvailability) {
            let map = eventCreateMap(
                ownerUid: ownerUid, businessId: businessId, organizerName: organizerName, title: title,
                normalizedTitle: normalizedTitle, description: description, category: category, imageUrl: imageUrl,
                venueName: venueName, address: address, geo: geo, geohash: geohash, city: city, state: state,
                country: country, timezone: timezone, startAt: startAt, endAt: endAt, cost: cost, ticketUrl: ticketUrl,
                familyFriendly: familyFriendly, ageRestriction: ageRestriction, capacity: capacity
            )
            // Client-generated deterministic ID + setData (not a fresh
            // auto-ID document) is this chunk's idempotency mechanism: a
            // retried call after a network interruption reuses the same
            // eventId and just re-writes identical data, rather than
            // creating a second document. See BUSINESS_MANAGEMENT.md.
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).setData(map as [String: Any])
        }
    }

    func updateEvent(
        eventId: String, organizerName: String?, title: String?, normalizedTitle: String?, description: String?,
        category: EventCategory?, imageUrl: String?, venueName: String?, address: Address?, geo: GeoLocation?,
        geohash: String?, city: String?, state: String?, country: String?, timezone: String?, startAt: Date?,
        endAt: Date?, cost: Cost?, ticketUrl: String?, familyFriendly: Bool?, ageRestriction: String?, capacity: Int?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = eventUpdateMap(
                organizerName: organizerName, title: title, normalizedTitle: normalizedTitle, description: description,
                category: category, imageUrl: imageUrl, venueName: venueName, address: address, geo: geo,
                geohash: geohash, city: city, state: state, country: country, timezone: timezone, startAt: startAt,
                endAt: endAt, cost: cost, ticketUrl: ticketUrl, familyFriendly: familyFriendly,
                ageRestriction: ageRestriction, capacity: capacity
            )
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(map)
        }
    }

    func publishEvent(eventId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(eventPublishMap())
        }
    }

    func unpublishEvent(eventId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(eventUnpublishMap())
        }
    }

    func softDeleteEvent(eventId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(eventSoftDeleteMap())
        }
    }

    func duplicateEvent(newEventId: String, ownerUid: String, source: Event) async -> DomainResult<Void> {
        await createEventDraft(
            eventId: newEventId, ownerUid: ownerUid, businessId: source.businessId, organizerName: source.organizerName,
            title: source.title, normalizedTitle: source.normalizedTitle, description: source.description,
            category: source.category, imageUrl: source.imageUrl, venueName: source.venueName, address: source.address,
            geo: source.geo, geohash: source.geohash, city: source.city, state: source.state, country: source.country,
            timezone: source.timezone, startAt: source.startAt, endAt: source.endAt, cost: source.cost,
            ticketUrl: source.ticketUrl, familyFriendly: source.familyFriendly, ageRestriction: source.ageRestriction,
            capacity: source.capacity
        )
    }

    // MARK: Specials

    func createSpecialDraft(
        specialId: String, ownerUid: String, businessId: String, title: String, normalizedTitle: String,
        description: String?, imageUrl: String?, originalPrice: Double?, offerPrice: Double?, currency: String?,
        couponCode: String?, terms: String?, startsAt: Date, expiresAt: Date, redemptionUrl: String?,
        redemptionInstructions: String?, inStore: Bool, online: Bool, quantityCap: Int?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void> {
        let errors = SpecialFormValidation.validate(
            title: title, description: description, startsAt: startsAt, expiresAt: expiresAt,
            originalPrice: originalPrice, offerPrice: offerPrice, couponCode: couponCode, redemptionUrl: redemptionUrl,
            quantityCap: quantityCap, inStore: inStore, online: online
        )
        if !errors.isEmpty {
            return .failure(.validation(message: errors.joined(separator: "; ")))
        }

        return await firestoreCall(firebaseAvailability) {
            let map = specialCreateMap(
                ownerUid: ownerUid, businessId: businessId, title: title, normalizedTitle: normalizedTitle,
                description: description, imageUrl: imageUrl, originalPrice: originalPrice, offerPrice: offerPrice,
                currency: currency, couponCode: couponCode, terms: terms, startsAt: startsAt, expiresAt: expiresAt,
                redemptionUrl: redemptionUrl, redemptionInstructions: redemptionInstructions, inStore: inStore,
                online: online, quantityCap: quantityCap, address: address, geo: geo, geohash: geohash, city: city,
                state: state, country: country, timezone: timezone
            )
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).setData(map as [String: Any])
        }
    }

    func updateSpecial(
        specialId: String, title: String?, normalizedTitle: String?, description: String?, imageUrl: String?,
        originalPrice: Double?, offerPrice: Double?, currency: String?, couponCode: String?, terms: String?,
        startsAt: Date?, expiresAt: Date?, redemptionUrl: String?, redemptionInstructions: String?, inStore: Bool?,
        online: Bool?, quantityCap: Int?, address: Address?, geo: GeoLocation?, geohash: String?, city: String?,
        state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = specialUpdateMap(
                title: title, normalizedTitle: normalizedTitle, description: description, imageUrl: imageUrl,
                originalPrice: originalPrice, offerPrice: offerPrice, currency: currency, couponCode: couponCode,
                terms: terms, startsAt: startsAt, expiresAt: expiresAt, redemptionUrl: redemptionUrl,
                redemptionInstructions: redemptionInstructions, inStore: inStore, online: online,
                quantityCap: quantityCap, address: address, geo: geo, geohash: geohash, city: city, state: state,
                country: country, timezone: timezone
            )
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).updateData(map)
        }
    }

    func publishSpecial(specialId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).updateData(specialPublishMap())
        }
    }

    func unpublishSpecial(specialId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).updateData(specialUnpublishMap())
        }
    }

    func softDeleteSpecial(specialId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.specialDoc(specialId)).updateData(specialSoftDeleteMap())
        }
    }

    func duplicateSpecial(newSpecialId: String, source: Special) async -> DomainResult<Void> {
        await createSpecialDraft(
            specialId: newSpecialId, ownerUid: source.ownerUid, businessId: source.businessId, title: source.title,
            normalizedTitle: source.normalizedTitle, description: source.description, imageUrl: source.imageUrl,
            originalPrice: source.originalPrice, offerPrice: source.offerPrice, currency: source.currency,
            couponCode: source.couponCode, terms: source.terms, startsAt: source.startsAt, expiresAt: source.expiresAt,
            redemptionUrl: source.redemptionUrl, redemptionInstructions: source.redemptionInstructions,
            inStore: source.inStore, online: source.online, quantityCap: source.quantityCap, address: source.address,
            geo: source.geo, geohash: source.geohash, city: source.city, state: source.state, country: source.country,
            timezone: source.timezone
        )
    }

    // MARK: Analytics

    func getContentAnalytics(entityType: String, entityId: String, now: Date) async -> DomainResult<BusinessContentAnalyticsSummary> {
        await businessAnalyticsDataSource.getSummary(entityType: entityType, entityId: entityId, now: now)
    }
}
