import XCTest
@testable import LocalBuzz

/// Pure-logic tests for Chunk 8b (business management UI) — lifecycle rules,
/// completeness scoring, form validators, tab/status mapping, labels and the
/// per-screen validation helpers. ViewModels stay thin glue over the 8a
/// repository (the same accepted gap every UI chunk carries).
final class Chunk8bBusinessUITests: XCTestCase {

    // MARK: Fixtures

    private func makeBusiness(
        name: String = "Coffee House", category: String = "food", description: String? = nil,
        email: String? = nil, phone: String? = nil, websiteUrl: String? = nil,
        address: Address? = nil, hours: BusinessHours? = nil, logoUrl: String? = nil, coverImageUrl: String? = nil
    ) -> Business {
        Business(
            id: "b1", schemaVersion: 1, ownerUid: "owner", managerUids: [], name: name, normalizedName: name.lowercased(),
            slug: "coffee", category: category, description: description, email: email, phone: phone,
            websiteUrl: websiteUrl, socialLinks: SocialLinks(), address: address, geo: nil, geohash: nil,
            city: nil, state: nil, country: nil, timezone: nil, hours: hours, logoUrl: logoUrl, coverImageUrl: coverImageUrl,
            verificationStatus: .unverified, verificationMethod: nil, status: .draft, profileCompleteness: 0,
            createdAt: nil, updatedAt: nil, publishedAt: nil
        )
    }

    private let address = Address(line1: "1 Main", line2: nil, city: "Denver", state: "CO", postalCode: "80202", country: "US")

    private func week(openOn day: String) -> [String: DayHours] {
        var weekly = BusinessHoursValidation.emptyWeek()
        weekly[day] = DayHours(closed: false, intervals: [OpeningInterval(opensAt: "09:00", closesAt: "17:00")])
        return weekly
    }

    // MARK: ContentLifecycle

    func testEventLifecycleRules() {
        XCTAssertTrue(ContentLifecycle.canPublishEvent(.draft))
        XCTAssertTrue(ContentLifecycle.canPublishEvent(.unpublished))
        XCTAssertFalse(ContentLifecycle.canPublishEvent(.published))
        XCTAssertFalse(ContentLifecycle.canPublishEvent(.removed))
        XCTAssertTrue(ContentLifecycle.canUnpublishEvent(.published))
        XCTAssertFalse(ContentLifecycle.canUnpublishEvent(.draft))
        for status in [EventStatus.draft, .published, .expired, .cancelled, .unpublished] {
            XCTAssertTrue(ContentLifecycle.canDuplicateEvent(status))
            XCTAssertTrue(ContentLifecycle.canDeleteEvent(status))
            XCTAssertTrue(ContentLifecycle.canEditEvent(status))
        }
        XCTAssertFalse(ContentLifecycle.canDuplicateEvent(.removed))
        XCTAssertFalse(ContentLifecycle.canDeleteEvent(.removed))
        XCTAssertFalse(ContentLifecycle.canEditEvent(.removed))
    }

    func testSpecialAndBusinessLifecycleRules() {
        XCTAssertTrue(ContentLifecycle.canPublishSpecial(.draft))
        XCTAssertTrue(ContentLifecycle.canPublishSpecial(.unpublished))
        XCTAssertFalse(ContentLifecycle.canPublishSpecial(.expired))
        XCTAssertTrue(ContentLifecycle.canUnpublishSpecial(.published))
        XCTAssertFalse(ContentLifecycle.canDeleteSpecial(.removed))
        XCTAssertTrue(ContentLifecycle.canDuplicateSpecial(.expired))
        XCTAssertTrue(ContentLifecycle.canPublishBusiness(.draft))
        XCTAssertTrue(ContentLifecycle.canPublishBusiness(.inactive))
        XCTAssertFalse(ContentLifecycle.canPublishBusiness(.active))
        XCTAssertTrue(ContentLifecycle.canDeactivateBusiness(.active))
        XCTAssertFalse(ContentLifecycle.canDeactivateBusiness(.suspended))
    }

    // MARK: ProfileCompleteness

    func testCompletenessWeightsSumTo100() {
        let full = makeBusiness(
            description: "Great coffee", email: "a@b.co", address: address,
            hours: BusinessHours(timezone: "UTC", weekly: week(openOn: "monday")),
            logoUrl: "https://x/logo.png", coverImageUrl: "https://x/cover.png"
        )
        XCTAssertEqual(ProfileCompleteness.calculate(full), 100)
    }

    func testCompletenessPartialScores() {
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness()), 20) // name + category
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(description: "  ")), 20) // blank description scores nothing
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(description: "d")), 35)
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(phone: "555")), 35) // any one contact field
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(address: address)), 35)
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(name: " ", category: "")), 0)
    }

    func testCompletenessHoursNeedAtLeastOneOpenDayWithIntervals() {
        let allClosed = BusinessHours(timezone: "UTC", weekly: BusinessHoursValidation.emptyWeek())
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(hours: allClosed)), 20)
        var openNoIntervals = BusinessHoursValidation.emptyWeek()
        openNoIntervals["tuesday"] = DayHours(closed: false, intervals: [])
        XCTAssertEqual(ProfileCompleteness.calculate(makeBusiness(hours: BusinessHours(timezone: "UTC", weekly: openNoIntervals))), 20)
        XCTAssertEqual(
            ProfileCompleteness.calculate(makeBusiness(hours: BusinessHours(timezone: "UTC", weekly: week(openOn: "friday")))), 35
        )
    }

    // MARK: BusinessCategory

    func testCategoryValuesMatchEventCategoryVocabulary() {
        for category in BusinessCategory.allCases {
            XCTAssertNotEqual(EventCategory.fromValue(category.value), .unknown, "\(category.value) must be an EventCategory value")
        }
        XCTAssertEqual(BusinessCategory.allCases.count, 13)
        XCTAssertEqual(BusinessCategory.fromValue("live_music"), .liveMusic)
        XCTAssertEqual(BusinessCategory.liveMusic.displayName, "Live Music")
        XCTAssertNil(BusinessCategory.fromValue("Food & Drink"))
        XCTAssertNil(BusinessCategory.fromValue(nil))
    }

    // MARK: BusinessProfileValidation

    func testNameValidation() {
        XCTAssertEqual(BusinessProfileValidation.validateName("  "), "Business name is required.")
        XCTAssertNil(BusinessProfileValidation.validateName("Cafe"))
        XCTAssertEqual(
            BusinessProfileValidation.validateName(String(repeating: "a", count: Business.maxNameLength + 1)),
            "Business name must be \(Business.maxNameLength) characters or fewer."
        )
    }

    func testOptionalFieldValidation() {
        XCTAssertNil(BusinessProfileValidation.validateEmail(nil))
        XCTAssertNil(BusinessProfileValidation.validateEmail("  "))
        XCTAssertNil(BusinessProfileValidation.validateEmail(" a@b.co "))
        XCTAssertEqual(BusinessProfileValidation.validateEmail("nope"), "Enter a valid email address.")
        XCTAssertNil(BusinessProfileValidation.validatePhone("+1 (303) 555-0100"))
        XCTAssertEqual(BusinessProfileValidation.validatePhone("12"), "Enter a valid phone number.")
        XCTAssertEqual(BusinessProfileValidation.validatePhone("call me"), "Enter a valid phone number.")
        XCTAssertNil(BusinessProfileValidation.validateUrl("HTTPS://example.com", fieldLabel: "Website"))
        XCTAssertEqual(
            BusinessProfileValidation.validateUrl("example.com", fieldLabel: "Website"),
            "Website must start with http:// or https://."
        )
        XCTAssertEqual(BusinessProfileValidation.validateUrl("ftp://x"), "URL must start with http:// or https://.")
        XCTAssertEqual(BusinessProfileValidation.validateCategory(nil), "Choose a category.")
        XCTAssertNil(BusinessProfileValidation.validateCategory("food"))
        XCTAssertNil(BusinessProfileValidation.validateDescription(nil))
        XCTAssertNotNil(BusinessProfileValidation.validateDescription(String(repeating: "x", count: Business.maxDescriptionLength + 1)))
    }

    func testAddressValidationReportsEveryMissingField() {
        let empty = Address(line1: "", line2: nil, city: " ", state: "", postalCode: "", country: "")
        XCTAssertEqual(BusinessProfileValidation.validateAddress(empty), [
            "Street address is required.", "City is required.", "State or region is required.",
            "Postal code is required.", "Country is required.",
        ])
        XCTAssertTrue(BusinessProfileValidation.validateAddress(address).isEmpty)
    }

    // MARK: BusinessHoursValidation

    func testTimeFormatValidation() {
        XCTAssertNil(BusinessHoursValidation.validateTimeFormat("09:00"))
        XCTAssertNil(BusinessHoursValidation.validateTimeFormat("23:59"))
        XCTAssertNotNil(BusinessHoursValidation.validateTimeFormat("24:00"))
        XCTAssertNotNil(BusinessHoursValidation.validateTimeFormat("9:00"))
        XCTAssertNotNil(BusinessHoursValidation.validateTimeFormat("09:60"))
    }

    func testDayValidation() {
        XCTAssertTrue(BusinessHoursValidation.validateDay(DayHours(closed: true)).isEmpty)
        XCTAssertEqual(
            BusinessHoursValidation.validateDay(DayHours(closed: false, intervals: [])),
            ["Add at least one interval, or mark this day closed."]
        )
        let same = DayHours(closed: false, intervals: [OpeningInterval(opensAt: "09:00", closesAt: "09:00")])
        XCTAssertEqual(BusinessHoursValidation.validateDay(same), ["Opening and closing time cannot be the same."])
        let overnight = DayHours(closed: false, intervals: [OpeningInterval(opensAt: "22:00", closesAt: "02:00")])
        XCTAssertTrue(BusinessHoursValidation.validateDay(overnight).isEmpty)
    }

    func testOverlapDetection() {
        let overlapping = DayHours(closed: false, intervals: [
            OpeningInterval(opensAt: "09:00", closesAt: "12:00"), OpeningInterval(opensAt: "11:00", closesAt: "15:00"),
        ])
        XCTAssertEqual(BusinessHoursValidation.validateDay(overlapping), ["Intervals 09:00–12:00 and 11:00–15:00 overlap."])
        let adjacent = DayHours(closed: false, intervals: [
            OpeningInterval(opensAt: "09:00", closesAt: "12:00"), OpeningInterval(opensAt: "12:00", closesAt: "15:00"),
        ])
        XCTAssertTrue(BusinessHoursValidation.validateDay(adjacent).isEmpty)
        let overnightOverlap = DayHours(closed: false, intervals: [
            OpeningInterval(opensAt: "22:00", closesAt: "02:00"), OpeningInterval(opensAt: "23:00", closesAt: "23:30"),
        ])
        XCTAssertEqual(BusinessHoursValidation.validateDay(overnightOverlap).count, 1)
    }

    func testWeekValidationAndCopy() {
        let emptyWeek = BusinessHoursValidation.emptyWeek()
        XCTAssertEqual(emptyWeek.count, 7)
        XCTAssertTrue(emptyWeek.values.allSatisfy { $0.closed })
        XCTAssertTrue(BusinessHoursValidation.isValid(BusinessHours(timezone: "UTC", weekly: emptyWeek)))

        var bad = emptyWeek
        bad["wednesday"] = DayHours(closed: false, intervals: [])
        let errors = BusinessHoursValidation.validate(BusinessHours(timezone: "UTC", weekly: bad))
        XCTAssertEqual(Array(errors.keys), ["wednesday"])

        let source = week(openOn: "monday")
        let copied = BusinessHoursValidation.copyToOtherDays(source, source: "monday", targetDays: ["tuesday", "sunday"])
        XCTAssertFalse(copied["tuesday"]!.closed)
        XCTAssertEqual(copied["sunday"]!.intervals.count, 1)
        XCTAssertTrue(copied["wednesday"]!.closed)
        XCTAssertEqual(BusinessHoursValidation.copyToOtherDays(emptyWeek, source: "nonday", targetDays: ["monday"]).count, 7)
    }

    // MARK: Dashboard tabs

    func testDashboardTabStatusMapping() {
        XCTAssertEqual(ContentTab.draft.eventStatuses, [.draft])
        XCTAssertEqual(ContentTab.published.eventStatuses, [.published])
        XCTAssertEqual(Set(ContentTab.expired.eventStatuses), [.expired, .cancelled, .unpublished, .removed])
        XCTAssertEqual(ContentTab.draft.specialStatuses, [.draft])
        XCTAssertEqual(ContentTab.published.specialStatuses, [.published])
        XCTAssertEqual(Set(ContentTab.expired.specialStatuses), [.expired, .unpublished, .removed])
        XCTAssertEqual(ContentTab.allCases.map(\.label), ["Draft", "Published", "Expired"])
    }

    // MARK: Labels

    func testVerificationLabelsMatchAndroidStrings() {
        XCTAssertEqual(BusinessFormatting.cardVerificationLabel(.pending), "Verification pending")
        XCTAssertEqual(BusinessFormatting.cardVerificationLabel(.rejected), "Verification rejected")
        XCTAssertEqual(BusinessFormatting.cardVerificationLabel(.unknown), "Unknown")
        XCTAssertEqual(BusinessFormatting.dashboardVerificationText(.verified), "Verified business.")
        XCTAssertEqual(
            BusinessFormatting.dashboardVerificationText(.unverified),
            "Unverified — submit verification to build trust with customers."
        )
        XCTAssertEqual(BusinessFormatting.verificationScreenLabel(.pending), "Pending review")
        XCTAssertEqual(BusinessFormatting.verificationScreenLabel(.rejected), "Rejected — you may resubmit")
        XCTAssertEqual(BusinessRole.owner.label, "Owner")
        XCTAssertEqual(BusinessRole.manager.label, "Manager")
        XCTAssertEqual(AnalyticsEntityType.event.cardCaption, "Event · last 30 days")
        XCTAssertEqual(AnalyticsEntityType.special.wireValue, "special")
    }

    // MARK: String / social helpers

    func testStringHelpersMirrorKotlin() {
        XCTAssertNil("   ".trimmedOrNil)
        XCTAssertEqual("  hi ".trimmedOrNil, "hi")
        XCTAssertNil("".blankToNil)
        XCTAssertEqual("  hi ".blankToNil, "  hi ")
        XCTAssertEqual("monday".firstUppercased, "Monday")
        XCTAssertEqual("".firstUppercased, "")
    }

    func testSocialLinkUpdatesClearOnBlank() {
        var links = SocialLinks()
        links = links.with(.instagram, "https://instagram.com/x")
        XCTAssertEqual(links.instagram, "https://instagram.com/x")
        XCTAssertNil(links.facebook)
        links = links.with(.instagram, "   ")
        XCTAssertNil(links.instagram)
        XCTAssertEqual(SocialLinks().with(.linkedin, "l").linkedin, "l")
    }

    // MARK: Register stepper validation

    func testRegisterStepValidation() {
        var state = RegisterBusinessUiState()
        XCTAssertEqual(
            RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepIdentity, state),
            ["Business name is required.", "Choose a category."]
        )
        state.name = "Cafe"
        state.category = .food
        XCTAssertTrue(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepIdentity, state).isEmpty)

        state.email = "bad"
        state.websiteUrl = "nope"
        XCTAssertEqual(
            RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepContact, state),
            ["Enter a valid email address.", "Website must start with http:// or https://."]
        )

        XCTAssertEqual(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepLocation, state).count, 5)
        XCTAssertTrue(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepHours, state).isEmpty)
        state.weeklyHours["monday"] = DayHours(closed: false, intervals: [])
        XCTAssertEqual(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepHours, state).count, 1)
        XCTAssertTrue(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepImages, state).isEmpty)
        XCTAssertTrue(RegisterBusinessViewModel.validateStep(RegisterBusinessUiState.stepReview, state).isEmpty)
        XCTAssertEqual(RegisterBusinessUiState.stepCount, 6)
    }

    // MARK: Edit business validation

    func testEditBusinessValidationOrder() {
        var state = EditBusinessUiState()
        let initial = EditBusinessViewModel.validationErrors(state)
        XCTAssertEqual(initial.first, "Business name is required.")
        XCTAssertEqual(initial[1], "Choose a category.")
        XCTAssertTrue(initial.contains("Street address is required."))

        state.name = "Cafe"
        state.category = .food
        state.addressLine1 = "1 Main"
        state.city = "Denver"
        state.state = "CO"
        state.postalCode = "80202"
        state.country = "US"
        XCTAssertTrue(EditBusinessViewModel.validationErrors(state).isEmpty)

        state.weeklyHours["friday"] = DayHours(closed: false, intervals: [])
        XCTAssertEqual(EditBusinessViewModel.validationErrors(state), ["Add at least one interval, or mark this day closed."])
    }

    // MARK: Verification validation

    func testVerificationValidationPerMethod() {
        var state = BusinessVerificationUiState()
        XCTAssertTrue(BusinessVerificationViewModel.validationErrors(state).isEmpty) // manual
        state.selectedMethod = .domainEmail
        XCTAssertEqual(BusinessVerificationViewModel.validationErrors(state), ["Enter your business email."])
        state.selectedMethod = .phone
        XCTAssertEqual(BusinessVerificationViewModel.validationErrors(state), ["Enter your business phone number."])
        state.selectedMethod = .document
        XCTAssertEqual(BusinessVerificationViewModel.validationErrors(state), ["Attach a proof document."])
        state.documentLocalURL = URL(fileURLWithPath: "/tmp/doc.pdf")
        XCTAssertTrue(BusinessVerificationViewModel.validationErrors(state).isEmpty)
        state.notes = String(repeating: "n", count: BusinessVerificationRequest.maxNotesLength + 1)
        XCTAssertEqual(
            BusinessVerificationViewModel.validationErrors(state),
            ["Notes must be \(BusinessVerificationRequest.maxNotesLength) characters or fewer."]
        )
    }

    // MARK: Event editor helpers

    func testEventCostBuilding() {
        var state = EventEditorUiState()
        XCTAssertEqual(EventEditorViewModel.buildCost(state)?.type, .free)
        state.costType = .fixed
        state.minPrice = "12.5"
        XCTAssertEqual(EventEditorViewModel.buildCost(state)?.minAmount, 12.5)
        state.costType = .range
        state.maxPrice = "20"
        state.currency = "  "
        let range = EventEditorViewModel.buildCost(state)
        XCTAssertEqual(range?.maxAmount, 20)
        XCTAssertNil(range?.currency)
        state.currency = "USD"
        XCTAssertEqual(EventEditorViewModel.buildCost(state)?.currency, "USD")
        state.costType = .unknown
        XCTAssertNil(EventEditorViewModel.buildCost(state))
        XCTAssertEqual(EventEditorScreen.selectableCostTypes, [.free, .fixed, .range])
    }

    func testEventValidationUsesNowWhenStartMissing() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        var state = EventEditorUiState()
        state.title = "Trivia Night"
        XCTAssertTrue(EventEditorViewModel.validationErrors(state, now: now).isEmpty)
        state.title = ""
        XCTAssertFalse(EventEditorViewModel.validationErrors(state, now: now).isEmpty)
        state.title = "Trivia"
        state.startAtEpochSeconds = 1_700_000_000
        state.endAtEpochSeconds = 1_699_990_000
        XCTAssertFalse(EventEditorViewModel.validationErrors(state, now: now).isEmpty) // end before start
    }

    // MARK: Special editor helpers

    func testSpecialWindowFallbacks() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        var state = SpecialEditorUiState()
        let window = SpecialEditorViewModel.resolvedWindow(state, now: now)
        XCTAssertEqual(window.startsAt, now)
        XCTAssertEqual(window.expiresAt, now.addingTimeInterval(3600))

        state.startsAtEpochSeconds = 1_700_001_000
        let fromStart = SpecialEditorViewModel.resolvedWindow(state, now: now)
        XCTAssertEqual(fromStart.expiresAt, Date(timeIntervalSince1970: 1_700_001_000 + 3600))

        state.expiresAtEpochSeconds = 1_700_009_000
        XCTAssertEqual(SpecialEditorViewModel.resolvedWindow(state, now: now).expiresAt, Date(timeIntervalSince1970: 1_700_009_000))
    }

    func testSpecialValidation() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        var state = SpecialEditorUiState()
        state.title = "Half-off"
        XCTAssertTrue(SpecialEditorViewModel.validationErrors(state, now: now).isEmpty)
        state.inStore = false
        state.online = false
        XCTAssertEqual(
            SpecialEditorViewModel.validationErrors(state, now: now),
            ["Choose at least one redemption channel (in-store or online)."]
        )
    }

    // MARK: Formatting helpers

    func testEpochAndPriceHelpers() {
        XCTAssertEqual(BusinessFormatting.epochSeconds(Date(timeIntervalSince1970: 1_700_000_000.9)), 1_700_000_000)
        XCTAssertEqual(BusinessFormatting.epochDate(5), Date(timeIntervalSince1970: 5))
        XCTAssertEqual(BusinessFormatting.priceText(5), "5.0")
        XCTAssertEqual(BusinessFormatting.priceText(nil), "")
    }

    // MARK: Analytics rows

    func testAnalyticsRowKeyIsTypeAndId() {
        let row = AnalyticsRow(entityType: .event, entityId: "e1", title: "T", summary: nil)
        XCTAssertEqual(row.key, "event_e1")
    }

    // MARK: Registration pointer store

    func testRegistrationPointerStoreRoundTrip() {
        let suite = "Chunk8b-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defer { defaults.removePersistentDomain(forName: suite) }
        let store = UserDefaultsBusinessRegistrationPointerStore(defaults: defaults)

        XCTAssertNil(store.load(uid: "u1"))
        store.save(uid: "u1", businessId: "b9", step: 3)
        XCTAssertEqual(store.load(uid: "u1"), BusinessRegistrationPointer(businessId: "b9", step: 3))
        XCTAssertNil(store.load(uid: "u2"), "pointers are per-uid")
        store.clear(uid: "u1")
        XCTAssertNil(store.load(uid: "u1"))
    }

    // MARK: Navigation routes

    func testRoutesAreDistinctAndHashable() {
        let routes: Set<BusinessManagementRoute> = [
            .list, .register, .dashboard(businessId: "b"), .edit(businessId: "b"), .verification(businessId: "b"),
            .createEvent(businessId: "b"), .editEvent(businessId: "b", eventId: "e"), .createSpecial(businessId: "b"),
            .editSpecial(businessId: "b", specialId: "s"), .analytics(businessId: "b"),
        ]
        XCTAssertEqual(routes.count, 10)
        XCTAssertNotEqual(
            BusinessManagementRoute.editEvent(businessId: "b", eventId: "e1"),
            BusinessManagementRoute.editEvent(businessId: "b", eventId: "e2")
        )
    }
}
