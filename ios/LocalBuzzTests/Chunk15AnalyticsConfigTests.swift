import XCTest
@testable import LocalBuzz

private final class RecordingLogger: AnalyticsLogger {
    var events: [(String, [String: String])] = []
    func logEvent(_ name: String, params: [String: String]) { events.append((name, params)) }
}

final class Chunk15AnalyticsConfigTests: XCTestCase {
    private func store() -> UserDefaultsConsentStore {
        UserDefaultsConsentStore(defaults: UserDefaults(suiteName: "c15.\(UUID().uuidString)")!)
    }

    func testNineteenEventsWithMatchingNames() {
        XCTAssertEqual(AnalyticsEvent.allNames.count, 19)
        XCTAssertEqual(Set(AnalyticsEvent.allNames).count, 19)
        let samples: [AnalyticsEvent] = [
            .onboardingCompleted, .locationSelected(method: "gps"), .feedItemViewed(entityType: "event", category: nil, sponsored: false),
            .eventSaved(entityType: "event"), .eventShared(entityType: "event"), .directionsOpened(entityType: "event", distanceBucket: nil),
            .specialOfferOpened, .searchSubmitted(category: nil, resultCount: 0), .tripCreated, .externalEventSaved(source: "x"),
            .optimizationAccepted, .businessRegistered, .contentPublished(entityType: "event"), .buzzMessageSent,
            .paywallViewed(screen: nil), .purchaseOutcome(outcome: "ok"), .notificationOpened(category: nil),
            .dataExportRequested, .accountDeletionRequested,
        ]
        XCTAssertEqual(samples.map(\.name), AnalyticsEvent.allNames)
    }

    func testParamsIncludeOnlyDeclaredFields() {
        XCTAssertEqual(AnalyticsEvent.feedItemViewed(entityType: "special", category: "food", sponsored: true).params(),
                       ["entityType": "special", "category": "food", "sponsored": "true"])
        XCTAssertEqual(AnalyticsEvent.feedItemViewed(entityType: "special", category: nil, sponsored: false).params(),
                       ["entityType": "special", "sponsored": "false"])
        XCTAssertEqual(AnalyticsEvent.searchSubmitted(category: nil, resultCount: 3).params(), ["resultCount": "3"])
        XCTAssertEqual(AnalyticsEvent.paywallViewed(screen: nil).params(), [:])
        XCTAssertEqual(AnalyticsEvent.onboardingCompleted.params(), [:])
    }

    func testSensitiveKeyGuard() {
        for key in ["email", "userPhone", "homeAddress", "DOB", "latitude", "lng", "authToken", "couponCode", "displayName", "password"] {
            XCTAssertTrue(SensitiveParamGuard.isSensitiveParamKey(key), key)
        }
        for key in ["entityType", "category", "sponsored", "distanceBucket", "resultCount", "screen", "outcome", "method", "source"] {
            XCTAssertFalse(SensitiveParamGuard.isSensitiveParamKey(key), key)
        }
    }

    func testConsentDefaultsAndPersistence() {
        let consent = store()
        XCTAssertEqual(consent.current(), ConsentState(analyticsEnabled: true, crashReportingEnabled: true, marketingConsent: false))
        consent.setAnalyticsEnabled(false)
        consent.setMarketingConsent(true)
        XCTAssertEqual(consent.current(), ConsentState(analyticsEnabled: false, crashReportingEnabled: true, marketingConsent: true))
    }

    func testLoggerForwardsAndRespectsConsent() {
        let raw = RecordingLogger()
        let consent = store()
        let logger = DefaultPrivacyAnalyticsLogger(analyticsLogger: raw, consentStore: consent)
        logger.logEvent(.eventSaved(entityType: "event"))
        XCTAssertEqual(raw.events.count, 1)
        XCTAssertEqual(raw.events[0].0, "event_saved")
        consent.setAnalyticsEnabled(false)
        logger.logEvent(.tripCreated)
        XCTAssertEqual(raw.events.count, 1)
    }

    func testClampNumeric() {
        XCTAssertEqual(AppConfigContract.clampNumeric(AppConfigContract.maximumSearchRadius, 9999), 200)
        XCTAssertEqual(AppConfigContract.clampNumeric(AppConfigContract.maximumSearchRadius, -5), 1)
        XCTAssertEqual(AppConfigContract.clampNumeric(AppConfigContract.buzzMessageLength, 500), 500)
        XCTAssertEqual(AppConfigContract.clampNumeric("unknownKey", 12345), 12345)
        XCTAssertEqual(AppConfigContract.clampNumeric(AppConfigContract.geminiDiscoveryModel, 42), 42)
    }

    func testLocalDefaultsMatchContract() {
        let defaults = AppConfigSnapshot.localDefaults()
        XCTAssertEqual(AppConfigContract.specs.count, 24) // 25 keys incl. searchRadiusOptions, which is kept separate
        XCTAssertEqual(defaults.freeDiscoveryQuota, 5)
        XCTAssertEqual(defaults.proOptimizationQuota, 20)
        XCTAssertEqual(defaults.searchRadiusOptions, [5, 10, 25, 50])
        XCTAssertFalse(defaults.featureBuzzEnabled)
        XCTAssertFalse(defaults.maintenanceEnabled)
        XCTAssertEqual(defaults.minimumSupportedVersion, AppConfigContract.currentVersion)
    }

    func testMaintenanceGateAdminBypass() {
        var snapshot = AppConfigSnapshot.localDefaults()
        XCTAssertFalse(MaintenanceGate.shouldBlock(snapshot, isAdmin: false))
        snapshot.maintenanceEnabled = true
        XCTAssertTrue(MaintenanceGate.shouldBlock(snapshot, isAdmin: false))
        XCTAssertFalse(MaintenanceGate.shouldBlock(snapshot, isAdmin: true))
    }

    func testSemanticVersionParsing() {
        XCTAssertEqual(SemanticVersion.parse("1.2.3"), SemanticVersion(major: 1, minor: 2, patch: 3))
        XCTAssertEqual(SemanticVersion.parse("2"), SemanticVersion(major: 2, minor: 0, patch: 0))
        XCTAssertEqual(SemanticVersion.parse("1.2.3-beta+5"), SemanticVersion(major: 1, minor: 2, patch: 3))
        XCTAssertNil(SemanticVersion.parse("1.x"))
        XCTAssertNil(SemanticVersion.parse("1.2.3.4"))
        XCTAssertNil(SemanticVersion.parse(""))
        XCTAssertTrue(SemanticVersion.parse("1.9.0")! < SemanticVersion.parse("1.10.0")!)
    }

    func testVersionGate() {
        var snapshot = AppConfigSnapshot.localDefaults()
        snapshot.minimumSupportedVersion = "1.2.0"
        snapshot.recommendedVersion = "1.4.0"
        XCTAssertEqual(VersionGate.evaluate(currentVersion: "1.1.9", snapshot: snapshot), .requiredUpdate)
        XCTAssertEqual(VersionGate.evaluate(currentVersion: "1.3.0", snapshot: snapshot), .recommendedUpdate)
        XCTAssertEqual(VersionGate.evaluate(currentVersion: "1.4.0", snapshot: snapshot), .supported)
        snapshot.minimumSupportedVersion = "garbage"
        XCTAssertEqual(VersionGate.evaluate(currentVersion: "0.0.1", snapshot: snapshot), .recommendedUpdate)
        XCTAssertEqual(VersionGate.evaluate(currentVersion: "not a version", snapshot: snapshot), .supported)
    }
}
