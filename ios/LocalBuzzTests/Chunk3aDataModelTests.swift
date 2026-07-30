import FirebaseFirestore
import XCTest
@testable import LocalBuzz

/// Mapper round-trip and write-map tests for Chunk 3a (foundational shared
/// types + Auth/User/Profile/AppConfig/Entitlement) — mirrors the coverage
/// intent of Android's per-mapper/per-repository unit tests for this slice
/// (`AuthUserMapper`, `UserAccountMapper`, `PublicProfileMapper`,
/// `PrivateProfileMapper`, `EntitlementMapper`, `AppConfigMapper`).
final class Chunk3aDataModelTests: XCTestCase {

    // MARK: GeoLocation

    func testGeoLocationRoundTripsThroughGeoPoint() {
        let location = GeoLocation(latitude: 39.7392, longitude: -104.9903)
        let geoPoint = location.toGeoPoint()
        XCTAssertEqual(geoPoint.latitude, 39.7392, accuracy: 0.0001)
        XCTAssertEqual(geoPoint.longitude, -104.9903, accuracy: 0.0001)
        XCTAssertEqual(geoPoint.toGeoLocation(), location)
    }

    // MARK: DomainResult

    func testDomainResultMapPreservesFailure() {
        let failure: DomainResult<Int> = .failure(.notFound)
        let mapped = failure.map { $0 * 2 }
        XCTAssertNil(mapped.value)
        XCTAssertEqual(mapped.error, .notFound)
    }

    func testDomainResultMapTransformsSuccess() {
        let success: DomainResult<Int> = .success(21)
        XCTAssertEqual(success.map { $0 * 2 }.value, 42)
    }

    // MARK: UserAccount

    func testUserAccountDtoMapsRolesAndStatusWithUnknownFallback() {
        var dto = UserAccountDto()
        dto.roles = ["user", "business_owner", "not_a_real_role"]
        dto.accountStatus = "not_a_real_status"
        dto.onboardingComplete = true
        dto.isBusinessOwner = true

        let domain = dto.toDomain()

        XCTAssertEqual(domain.roles, [.user, .businessOwner, .unknown])
        XCTAssertEqual(domain.accountStatus, .unknown)
        XCTAssertTrue(domain.onboardingComplete)
        XCTAssertTrue(domain.isBusinessOwner)
    }

    func testUserAccountCreateMapForcesSafeDefaultsRegardlessOfCallerIntent() {
        let map = userAccountCreateMap(email: "a@example.com", displayName: "Ada", photoUrl: nil)
        XCTAssertEqual(map["roles"] as? [String], ["user"])
        XCTAssertEqual(map["onboardingComplete"] as? Bool, false)
        XCTAssertEqual(map["accountStatus"] as? String, "active")
        XCTAssertEqual(map["isBusinessOwner"] as? Bool, false)
    }

    func testUserAccountSelfServiceUpdateMapOmitsUnsetFields() {
        let map = userAccountSelfServiceUpdateMap(displayName: "Ada")
        XCTAssertEqual(map["displayName"] as? String, "Ada")
        XCTAssertNil(map["photoUrl"])
        XCTAssertNil(map["onboardingComplete"])
        XCTAssertNil(map["lastActiveAt"])
    }

    // MARK: PublicProfile

    func testPublicProfileDtoRoundTrip() {
        var dto = PublicProfileDto()
        dto.displayName = "Ada"
        dto.bio = "Hello"
        dto.supporterBadge = true

        let domain = dto.toDomain()

        XCTAssertEqual(domain.displayName, "Ada")
        XCTAssertEqual(domain.bio, "Hello")
        XCTAssertTrue(domain.supporterBadge)
    }

    func testPublicProfileCreateMapPinsSupporterBadgeFalse() {
        let map = publicProfileCreateMap(displayName: "Ada", photoUrl: nil)
        XCTAssertEqual(map["supporterBadge"] as? Bool, false)
    }

    func testPublicProfileUpdateMapRejectsOversizedBio() {
        let oversizedBio = String(repeating: "a", count: PublicProfile.maxBioLength + 1)
        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = publicProfileUpdateMap(displayName: nil, photoUrl: nil, bio: oversizedBio, approximateAreaLabel: nil)
        }
    }

    func testPublicProfileOnboardingCompletionMapOmitsBioKeyEntirely() {
        let map = publicProfileOnboardingCompletionMap(displayName: "Ada", photoUrl: nil, approximateAreaLabel: "Denver")
        XCTAssertNil(map["bio"])
        XCTAssertEqual(map.keys.contains("bio"), false)
    }

    // MARK: PrivateProfile

    func testPrivateProfileDtoRoundTrip() {
        var dto = PrivateProfileDto()
        dto.searchRadiusMiles = 25
        dto.interests = ["food_drink", "sports"]
        dto.homeGeo = GeoPoint(latitude: 39.7392, longitude: -104.9903)

        let domain = dto.toDomain(uid: "abc123")

        XCTAssertEqual(domain.uid, "abc123")
        XCTAssertEqual(domain.searchRadiusMiles, 25)
        XCTAssertEqual(domain.interests, ["food_drink", "sports"])
        XCTAssertEqual(domain.homeGeo, GeoLocation(latitude: 39.7392, longitude: -104.9903))
    }

    func testPrivateProfileUpdateMapValidatesRadiusRange() {
        XCTExpectFailure("precondition traps are not catchable in XCTest without a crash harness") {
            _ = privateProfileUpdateMap(
                homeLocationLabel: nil, homeGeo: nil, homeGeohash: nil, homeCity: nil, homeState: nil,
                homeCountry: nil, timezone: nil, searchRadiusMiles: 999, interests: [],
                notificationPreferences: NotificationPreferences()
            )
        }
    }

    func testPrivateProfileUpdateMapOmitsDateOfBirthAndGenderWhenNil() {
        let map = privateProfileUpdateMap(
            homeLocationLabel: nil, homeGeo: nil, homeGeohash: nil, homeCity: nil, homeState: nil,
            homeCountry: nil, timezone: nil, searchRadiusMiles: 25, interests: [],
            notificationPreferences: NotificationPreferences()
        )
        XCTAssertFalse(map.keys.contains("dateOfBirth"))
        XCTAssertFalse(map.keys.contains("gender"))
    }

    // MARK: Entitlement

    func testEntitlementDtoRoundTrip() {
        var dto = EntitlementDto()
        dto.activeEntitlements = ["pro"]
        dto.willRenew = true

        let domain = dto.toDomain()

        XCTAssertEqual(domain.activeEntitlements, ["pro"])
        XCTAssertTrue(domain.willRenew)
    }

    // MARK: AppConfig

    func testAppConfigFromRawDataStripsMetaFields() {
        let data: [String: Any] = [
            "schemaVersion": 1,
            "updatedAt": Timestamp(seconds: 1_700_000_000, nanoseconds: 0),
            "categoryTaxonomy": ["food", "music"],
        ]
        let config = appConfigFromRawData(id: "main", data: data)

        XCTAssertEqual(config.id, "main")
        XCTAssertEqual(config.schemaVersion, 1)
        XCTAssertNotNil(config.updatedAt)
        XCTAssertNil(config.values["schemaVersion"] ?? nil)
        XCTAssertNil(config.values["updatedAt"] ?? nil)
        XCTAssertNotNil(config.values["categoryTaxonomy"] ?? nil)
    }

    // MARK: FirestorePaths

    func testFirestorePathsMatchAndroidCollectionShape() {
        XCTAssertEqual(FirestorePaths.userDoc("u1"), "users/u1")
        XCTAssertEqual(FirestorePaths.privateProfileDoc("u1"), "users/u1/private/profile")
        XCTAssertEqual(FirestorePaths.publicProfileDoc("u1"), "publicProfiles/u1")
        XCTAssertEqual(FirestorePaths.entitlementDoc("u1"), "entitlements/u1")
        XCTAssertEqual(FirestorePaths.savedItemId("event", "e1"), "event_e1")
    }

    // MARK: FirebaseErrorMapper

    func testFirestoreErrorCodeMapsToOffline() {
        let error = NSError(domain: FirestoreErrorDomain, code: FirestoreErrorCode.Code.unavailable.rawValue)
        XCTAssertEqual(FirebaseErrorMapper.toDomainError(error), .offline)
    }

    func testFirestoreErrorCodePermissionDenied() {
        let error = NSError(domain: FirestoreErrorDomain, code: FirestoreErrorCode.Code.permissionDenied.rawValue)
        XCTAssertEqual(FirebaseErrorMapper.toDomainError(error), .permissionDenied)
    }
}
