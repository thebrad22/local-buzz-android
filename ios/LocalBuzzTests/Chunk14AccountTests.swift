import XCTest
@testable import LocalBuzz

final class Chunk14AccountTests: XCTestCase {
    func testPlanBadgeMapping() {
        XCTAssertEqual(PlanBadge.from(EntitlementStatus(isProActive: true, configurationState: .configured)), .pro)
        XCTAssertEqual(PlanBadge.from(EntitlementStatus(isProActive: false, configurationState: .configured)), .free)
        XCTAssertEqual(PlanBadge.from(EntitlementStatus(isProActive: false, configurationState: .notConfigured)), .unknown)
        XCTAssertEqual(PlanBadge.pro.label, "LocalBuzz Pro")
        XCTAssertEqual(PlanBadge.free.label, "Free plan")
        XCTAssertEqual(PlanBadge.unknown.label, "")
    }

    func testDisplayNameFallback() {
        XCTAssertEqual(AccountLogic.displayName(nil), "LocalBuzz member")
        XCTAssertEqual(AccountLogic.displayName("  "), "LocalBuzz member")
        XCTAssertEqual(AccountLogic.displayName(" Sam "), "Sam")
    }

    func testProfileValidation() {
        XCTAssertNil(AccountLogic.displayNameError(String(repeating: "a", count: 60)))
        XCTAssertEqual(AccountLogic.displayNameError(String(repeating: "a", count: 61)), "Keep it under 60 characters.")
        XCTAssertNil(AccountLogic.bioError(String(repeating: "a", count: 280)))
        XCTAssertEqual(AccountLogic.bioError(String(repeating: "a", count: 281)), "Keep it under 280 characters.")
        XCTAssertTrue(AccountLogic.canSaveProfile(isSaving: false, displayName: "Sam", bio: ""))
        XCTAssertFalse(AccountLogic.canSaveProfile(isSaving: true, displayName: "Sam", bio: ""))
        XCTAssertFalse(AccountLogic.canSaveProfile(isSaving: false, displayName: "  ", bio: ""))
    }

    func testGenderMapping() {
        XCTAssertNil(AccountLogic.parseGender(nil).option)
        XCTAssertEqual(AccountLogic.parseGender("woman").option, .woman)
        let custom = AccountLogic.parseGender("Agender")
        XCTAssertEqual(custom.option, .custom)
        XCTAssertEqual(custom.custom, "Agender")
        XCTAssertNil(AccountLogic.genderToStore(option: nil, custom: "x"))
        XCTAssertEqual(AccountLogic.genderToStore(option: .nonBinary, custom: ""), "non_binary")
        XCTAssertEqual(AccountLogic.genderToStore(option: .custom, custom: " Agender "), "Agender")
        XCTAssertNil(AccountLogic.genderToStore(option: .custom, custom: " "))
    }

    func testIsoDateRoundTrip() {
        let date = AccountLogic.parseIsoDate("1990-04-07")
        XCTAssertNotNil(date)
        XCTAssertEqual(AccountLogic.isoDate(date!), "1990-04-07")
        XCTAssertNil(AccountLogic.parseIsoDate("nonsense"))
    }

    func testInterestToggleAndSelectAll() {
        var s = AccountLogic.toggled([], id: "sports")
        XCTAssertEqual(s, ["sports"])
        s = AccountLogic.toggled(s, id: "sports")
        XCTAssertTrue(s.isEmpty)
        XCTAssertEqual(AccountLogic.allInterestIds.count, InterestCategory.allCases.count)
    }

    func testRadiusClampAndRecents() {
        XCTAssertEqual(AccountLogic.clampRadius(0), 1)
        XCTAssertEqual(AccountLogic.clampRadius(500), 100)
        XCTAssertEqual(AccountLogic.clampRadius(25), 25)
        XCTAssertEqual(AccountLogic.appendRecent("B", to: ["A", "B", "C"]), ["B", "A", "C"])
        let many = (0..<10).map { "L\($0)" }
        let next = AccountLogic.appendRecent("new", to: many)
        XCTAssertEqual(next.count, PrivateProfile.maxRecentLocations)
        XCTAssertEqual(next.first, "new")
    }
}

final class Chunk14bAccountTests: XCTestCase {
    func testDeletionValidationRequiresSubscriptionAck() {
        XCTAssertEqual(
            InitiateAccountDeletion.validate(ownedBusinesses: [], businessDispositions: [], acknowledgedSubscriptionWarning: false),
            "Acknowledge subscription handling before continuing."
        )
        XCTAssertNil(InitiateAccountDeletion.validate(ownedBusinesses: [], businessDispositions: [], acknowledgedSubscriptionWarning: true))
    }

    func testFinalConfirmationIsCaseSensitive() {
        var s = AccountDeletionUiState()
        s.finalConfirmationText = "delete"
        XCTAssertFalse(s.canConfirmFinalDeletion)
        s.finalConfirmationText = " DELETE "
        XCTAssertTrue(s.canConfirmFinalDeletion)
        s.isSubmitting = true
        XCTAssertFalse(s.canConfirmFinalDeletion)
    }

    func testStepNavigationSkipsBusinessesWhenNone() {
        var s = AccountDeletionUiState()
        XCTAssertEqual(s.stepAfterSubscription, .reauthentication)
        s.currentStep = .reauthentication
        XCTAssertEqual(s.stepBefore, .subscription)
        s.currentStep = .finalConfirmation
        XCTAssertEqual(s.stepBefore, .reauthentication)
    }

    func testSignInMethodPriority() {
        XCTAssertEqual(SignInMethod.primary(of: [.email, .google]), .google)
        XCTAssertEqual(SignInMethod.primary(of: [.email]), .email)
        XCTAssertEqual(SignInMethod.primary(of: []), .unknown)
    }

    func testDispositionWriteMap() {
        let d = BusinessDisposition(businessId: "b1", choice: .requestSupportReview, transferToUid: nil)
        XCTAssertEqual(d.writeMap["choice"] as? String, "request_support_review")
        XCTAssertTrue(d.writeMap["transferToUid"] is NSNull)
    }

    func testExportCanRequestGating() {
        var s = DataExportUiState()
        XCTAssertTrue(s.canRequestExport)
        s.requests = [DataExportRequest(id: "1", uid: "u", status: .processing, failureReason: nil, requestedAt: nil, processedAt: nil, expiresAt: nil)]
        XCTAssertFalse(s.canRequestExport)
        s.requests = [DataExportRequest(id: "1", uid: "u", status: .ready, failureReason: nil, requestedAt: nil, processedAt: nil, expiresAt: nil)]
        XCTAssertTrue(s.canRequestExport)
        XCTAssertEqual(DataExportStatus.fromValue("bogus"), .unknown)
        XCTAssertEqual(DataExportStatus.ready.displayLabel, "Ready to download")
    }

    func testFeedbackCanSubmit() {
        var s = FeedbackUiState()
        XCTAssertFalse(s.canSubmit)
        s.subject = "Hi"; s.details = "  "
        XCTAssertFalse(s.canSubmit)
        s.details = "Body"
        XCTAssertTrue(s.canSubmit)
        XCTAssertEqual(FeedbackCategory.bugReport.rawValue, "bug_report")
    }
}
