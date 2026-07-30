import XCTest
@testable import LocalBuzz

/// Pure-logic tests for Chunk 7 (Detail screens & saved items) — formatters,
/// availability/label mapping, deep-link parsing, saved-list sorting, share
/// text and report-sheet rules. ViewModels stay thin glue over Firebase-backed
/// repositories (the same accepted gap every UI chunk carries).
@MainActor
final class Chunk7DetailTests: XCTestCase {

    private let denver = "America/Denver"
    /// 2023-11-14 22:13:20 UTC == 15:13:20 MST (Tuesday).
    private let base = Date(timeIntervalSince1970: 1_700_000_000)
    private let enUS = Locale(identifier: "en_US")

    // MARK: Fixtures

    private func makeEvent(
        id: String = "event-1", status: EventStatus = .published,
        verification: EventVerificationStatus = .businessVerified, sourceType: SourceType = .business,
        startAt: Date? = nil, timezone: String? = "America/Denver"
    ) -> Event {
        Event(
            id: id, schemaVersion: 1, ownerUid: "owner", businessId: "biz", organizerName: "Demo Cafe",
            title: "Food Truck Friday", normalizedTitle: "food truck friday", description: nil, category: .food, imageUrl: nil,
            venueName: "Demo Park", address: nil, geo: nil, geohash: nil, city: "Denver", state: "CO",
            country: "US", timezone: timezone, startAt: startAt ?? base, endAt: nil, recurrence: nil,
            cost: nil, ticketUrl: nil, familyFriendly: nil, ageRestriction: nil, capacity: nil,
            sourceType: sourceType, sourceUrl: "https://example.com/src", sourceName: nil, sourceRetrievedAt: nil, sourceConfidence: nil,
            verificationStatus: verification, status: status, sponsored: false, popularityScore: 0,
            createdAt: nil, updatedAt: nil, publishedAt: nil, cancelledAt: nil
        )
    }

    private func makeSpecial(
        id: String = "special-1", status: SpecialStatus = .published,
        startsAt: Date? = nil, expiresAt: Date? = nil, couponCode: String? = nil
    ) -> Special {
        Special(
            id: id, schemaVersion: 1, ownerUid: "owner", businessId: "biz", title: "Happy Hour", normalizedTitle: "happy hour",
            description: nil, imageUrl: nil, originalPrice: 12, offerPrice: 8, currency: "USD",
            couponCode: couponCode, terms: nil, startsAt: startsAt ?? base.addingTimeInterval(-3600),
            expiresAt: expiresAt ?? base.addingTimeInterval(3600), redemptionUrl: nil,
            redemptionInstructions: nil, inStore: true, online: false, quantityCap: nil, address: nil,
            geo: nil, geohash: nil, city: "Denver", state: "CO", country: "US", timezone: "America/Denver",
            status: status, sponsored: false, popularityScore: 0, createdAt: nil, updatedAt: nil, publishedAt: nil
        )
    }

    private func makeBusiness(name: String = "Coffee House", hours: BusinessHours? = nil) -> Business {
        Business(
            id: "business-1", schemaVersion: 1, ownerUid: "owner", managerUids: [], name: name, normalizedName: name.lowercased(),
            slug: "coffee", category: "Food & Drink", description: nil, email: nil, phone: nil,
            websiteUrl: "https://example.com", socialLinks: SocialLinks(), address: nil, geo: nil, geohash: nil,
            city: "Denver", state: "CO", country: "US", timezone: "America/Denver", hours: hours, logoUrl: nil, coverImageUrl: nil,
            verificationStatus: .verified, verificationMethod: nil, status: .active, profileCompleteness: 80,
            createdAt: nil, updatedAt: nil, publishedAt: nil
        )
    }

    private func makeSaved(_ id: String, type: SavedItemEntityType, createdAt: Date?) -> SavedItem {
        SavedItem(id: id, uid: "u1", schemaVersion: 1, entityType: type, entityId: id, createdAt: createdAt)
    }

    private func weekdayHours(_ intervals: [(String, String)], closed: Bool = false) -> DayHours {
        DayHours(closed: closed, intervals: intervals.map { OpeningInterval(opensAt: $0.0, closesAt: $0.1) })
    }

    // MARK: EventTimeFormatter

    func testEventTimeIsRenderedInTheEventsOwnZoneWithViewerNote() {
        let display = EventTimeFormatter.format(
            startAt: base, endAt: nil, eventTimezoneId: denver,
            viewerZone: TimeZone(identifier: "UTC")!, locale: enUS
        )
        XCTAssertEqual(display.startDateText, "Tuesday, November 14, 2023")
        XCTAssertEqual(display.startTimeText, "3:13 PM")
        XCTAssertNil(display.endTimeText)
        XCTAssertNil(display.endDateText)
        XCTAssertTrue(display.isViewerInDifferentZone)
        XCTAssertEqual(display.viewerZoneNote?.hasPrefix("Your local time: 10:13 PM"), true)
    }

    func testNoViewerNoteWhenViewerIsInTheSameZone() {
        let display = EventTimeFormatter.format(
            startAt: base, endAt: nil, eventTimezoneId: denver,
            viewerZone: TimeZone(identifier: denver)!, locale: enUS
        )
        XCTAssertFalse(display.isViewerInDifferentZone)
        XCTAssertNil(display.viewerZoneNote)
    }

    func testOvernightEventShowsEndDateOnlyWhenItCrossesMidnightInEventZone() {
        let sameDay = EventTimeFormatter.format(
            startAt: base, endAt: base.addingTimeInterval(3 * 3600), eventTimezoneId: denver,
            viewerZone: TimeZone(identifier: denver)!, locale: enUS
        )
        XCTAssertNil(sameDay.endDateText)
        XCTAssertEqual(sameDay.endTimeText, "6:13 PM")

        let overnight = EventTimeFormatter.format(
            startAt: base, endAt: base.addingTimeInterval(10 * 3600), eventTimezoneId: denver,
            viewerZone: TimeZone(identifier: denver)!, locale: enUS
        )
        XCTAssertEqual(overnight.endDateText, "Wednesday, November 15, 2023")
    }

    func testMissingOrInvalidEventTimezoneFallsBackToViewerZone() {
        let viewer = TimeZone(identifier: "America/New_York")!
        for tz in [nil, "not_a_zone"] as [String?] {
            let display = EventTimeFormatter.format(startAt: base, endAt: nil, eventTimezoneId: tz, viewerZone: viewer, locale: enUS)
            XCTAssertEqual(display.startTimeText, "5:13 PM")
            XCTAssertFalse(display.isViewerInDifferentZone)
        }
    }

    func testTimeRangeTextAppendsEndAndZoneLabel() {
        let display = EventTimeFormatter.EventTimeDisplay(
            startDateText: "d", startTimeText: "7:00 PM", endTimeText: "9:00 PM", endDateText: nil,
            timezoneLabel: "MST", isViewerInDifferentZone: false, viewerZoneNote: nil
        )
        XCTAssertEqual(EventDetailScreen.timeRangeText(display), "7:00 PM – 9:00 PM MST")
    }

    // MARK: SpecialExpirationFormatter

    func testSpecialExpirationIsCalendarDayRelative() {
        let zone = TimeZone(identifier: denver)!
        XCTAssertEqual(SpecialExpirationFormatter.format(expiresAt: base.addingTimeInterval(3600), now: base, zone: zone), "Ends today")
        XCTAssertEqual(SpecialExpirationFormatter.format(expiresAt: base.addingTimeInterval(24 * 3600), now: base, zone: zone), "Ends tomorrow")
        XCTAssertEqual(SpecialExpirationFormatter.format(expiresAt: base.addingTimeInterval(72 * 3600), now: base, zone: zone), "3 days remaining")
        XCTAssertEqual(SpecialExpirationFormatter.format(expiresAt: base.addingTimeInterval(-1), now: base, zone: zone), "Expired")
    }

    // MARK: BusinessOpenStatusFormatter

    private var weekdayBusinessHours: BusinessHours {
        BusinessHours(timezone: denver, weekly: [
            "tuesday": weekdayHours([("09:00", "17:00")]),
            "wednesday": weekdayHours([("10:00", "18:00")])
        ])
    }

    func testOpenBusinessShowsClosingTime() {
        XCTAssertEqual(BusinessOpenStatusFormatter.statusText(hours: weekdayBusinessHours, now: base, locale: enUS), "Closes at 5:00 PM")
    }

    func testClosedBeforeOpeningShowsTodaysOpeningTime() {
        let sevenAm = Date(timeIntervalSince1970: 1_699_970_400)
        XCTAssertEqual(BusinessOpenStatusFormatter.statusText(hours: weekdayBusinessHours, now: sevenAm, locale: enUS), "Opens at 9:00 AM")
    }

    func testClosedAfterHoursShowsNextDaysOpeningWithShortDay() {
        let sixPm = Date(timeIntervalSince1970: 1_700_010_000)
        XCTAssertEqual(BusinessOpenStatusFormatter.statusText(hours: weekdayBusinessHours, now: sixPm, locale: enUS), "Opens Wed at 10:00 AM")
    }

    func testMissingHoursNeverReadAsClosed() {
        XCTAssertEqual(BusinessOpenStatusFormatter.statusText(hours: nil, now: base, locale: enUS), "Hours unavailable")
    }

    func testWeeklyRowsAreMondayFirstAndFlagToday() {
        let rows = weekdayBusinessHours.toWeeklyRows(todayIndex: 1, locale: enUS)
        XCTAssertEqual(rows.map(\.dayLabel), ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"])
        XCTAssertEqual(rows.map(\.isToday), [false, true, false, false, false, false, false])
        XCTAssertTrue(rows[0].dayHours.closed, "A day missing from the schedule renders as closed")
        XCTAssertEqual(weekdayBusinessHours.todayIndex(now: base), 1)
    }

    func testHoursTextRendersClosedOrIntervals() {
        XCTAssertEqual(BusinessDetailScreen.hoursText(DayHours(closed: true, intervals: [])), "Closed")
        XCTAssertEqual(BusinessDetailScreen.hoursText(weekdayHours([("09:00", "12:00"), ("13:00", "17:00")])), "09:00–12:00, 13:00–17:00")
    }

    // MARK: Availability + banner wording

    func testEventAvailabilityAndBannerText() {
        func state(_ status: EventStatus, verification: EventVerificationStatus = .businessVerified) -> EventDetailUiState {
            var s = EventDetailUiState(); s.event = makeEvent(status: status, verification: verification); return s
        }
        XCTAssertEqual(EventDetailScreen.statusBannerText(state(.cancelled)), "This event has been cancelled")
        XCTAssertEqual(EventDetailScreen.statusBannerText(state(.expired)), "This event has ended")
        XCTAssertEqual(EventDetailScreen.statusBannerText(state(.unpublished)), "This listing is no longer public")
        XCTAssertEqual(EventDetailScreen.statusBannerText(state(.draft)), "This listing is no longer public")
        XCTAssertEqual(EventDetailScreen.statusBannerText(state(.published, verification: .sourceBacked)),
                       "Source-backed listing — information may have changed")
        XCTAssertNil(EventDetailScreen.statusBannerText(state(.published)))
        XCTAssertNil(EventDetailScreen.statusBannerText(EventDetailUiState()), "No event yet → active, no banner")
    }

    func testSpecialAvailabilityIsTimeAware() {
        func availability(_ special: Special) -> SpecialAvailability {
            var s = SpecialDetailUiState(); s.special = special; return s.availability(now: base)
        }
        XCTAssertEqual(availability(makeSpecial()), .active)
        XCTAssertEqual(availability(makeSpecial(startsAt: base.addingTimeInterval(60))), .startsSoon)
        XCTAssertEqual(availability(makeSpecial(expiresAt: base.addingTimeInterval(-60))), .expired,
                       "A still-published special past its expiresAt reads as expired")
        XCTAssertEqual(availability(makeSpecial(status: .expired)), .expired)
        XCTAssertEqual(availability(makeSpecial(status: .removed)), .unpublished)
        XCTAssertEqual(SpecialDetailScreen.statusBannerText(.expired), "This offer has expired")
        XCTAssertEqual(SpecialDetailScreen.statusBannerText(.startsSoon), "This offer hasn't started yet")
        XCTAssertEqual(SpecialDetailScreen.statusBannerText(.unpublished), "This offer is no longer available")
        XCTAssertNil(SpecialDetailScreen.statusBannerText(.active))
    }

    func testVerificationWordingNeverExposesAScore() {
        XCTAssertEqual(EventDetailScreen.verificationLabel(.businessVerified), "Verified by business")
        XCTAssertEqual(EventDetailScreen.verificationLabel(.adminVerified), "Verified by LocalBuzz")
        XCTAssertEqual(EventDetailScreen.verificationLabel(.sourceBacked), "Information from source")
        XCTAssertEqual(EventDetailScreen.verificationLabel(.rejected), "Not yet verified")
        XCTAssertTrue(EventDetailScreen.isEventVerified(.adminVerified))
        XCTAssertFalse(EventDetailScreen.isEventVerified(.sourceBacked))
        XCTAssertEqual(BusinessDetailScreen.verificationLabel(.verified), "Verified business")
        XCTAssertEqual(BusinessDetailScreen.verificationLabel(.pending), "Pending verification")
        XCTAssertEqual(BusinessDetailScreen.verificationLabel(.suspended), "Unverified business")
        XCTAssertEqual(BusinessDetailScreen.verificationExplanation(.pending), "The owner has submitted verification information.")
    }

    func testSocialUrlsKeepAndroidOrderAndDropUnsafeOnes() {
        let links = SocialLinks(
            facebook: "https://facebook.com/a", instagram: "ftp://insecure.example.com", x: "x.com/b",
            tiktok: nil, youtube: "https://youtube.com/c", linkedin: nil
        )
        XCTAssertEqual(BusinessDetailScreen.socialUrls(links), ["https://facebook.com/a", "https://x.com/b", "https://youtube.com/c"])
    }

    // MARK: Error mapping

    func testOnlyNotFoundAndPermissionDeniedArePermanentlyUnavailable() {
        XCTAssertTrue(DomainError.notFound.isPermanentlyUnavailable)
        XCTAssertTrue(DomainError.permissionDenied.isPermanentlyUnavailable)
        XCTAssertFalse(DomainError.network.isPermanentlyUnavailable)
        XCTAssertFalse(DomainError.offline.isPermanentlyUnavailable)
        XCTAssertFalse(DomainError.backendUnavailable.isPermanentlyUnavailable)
        XCTAssertEqual(DomainError.offline.toDetailErrorMessage(), "You're offline and this item isn't saved for offline viewing.")
        XCTAssertEqual(DomainError.unknown(message: "index missing").debugDetailsOrNull(), "index missing")
        XCTAssertNil(DomainError.network.debugDetailsOrNull())
    }

    // MARK: Deep links + share text

    func testDeepLinkBuildersAndRoundTripParsing() {
        XCTAssertEqual(LocalBuzzDeepLinks.eventUrl("e1"), "https://localbuzz.app/events/e1")
        XCTAssertEqual(LocalBuzzDeepLinks.specialUrl("s1"), "https://localbuzz.app/specials/s1")
        XCTAssertEqual(LocalBuzzDeepLinks.businessUrl("b1"), "https://localbuzz.app/businesses/b1")
        XCTAssertEqual(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/events/e1")!), .event(id: "e1"))
        XCTAssertEqual(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/specials/s1")!), .special(id: "s1"))
        XCTAssertEqual(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/businesses/b1")!), .business(id: "b1"))
    }

    func testDeepLinkRejectsForeignHostsWrongSchemeAndUnknownPaths() {
        XCTAssertNil(LocalBuzzDeepLinks.resolve(URL(string: "https://evil.example.com/events/e1")!))
        XCTAssertNil(LocalBuzzDeepLinks.resolve(URL(string: "http://localbuzz.app/events/e1")!))
        XCTAssertNil(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/trips/t1")!))
        XCTAssertNil(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/events")!))
        XCTAssertNil(LocalBuzzDeepLinks.resolve(URL(string: "https://localbuzz.app/events/e1/extra")!))
    }

    func testShareTextCarriesStatusAndOnlyTheControlledLink() {
        let zone = TimeZone(identifier: denver)!
        let cancelled = DetailShareTextBuilder.forEvent(makeEvent(status: .cancelled), zone: zone)
        XCTAssertTrue(cancelled.contains("This event has been cancelled."))
        XCTAssertTrue(cancelled.contains("https://localbuzz.app/events/event-1"))
        XCTAssertTrue(cancelled.hasSuffix("Shared from LocalBuzz"))

        let expired = DetailShareTextBuilder.forSpecial(makeSpecial(couponCode: "SAVE5", expiresAt: base.addingTimeInterval(-60)),
                                                        businessName: "Coffee House", zone: zone, now: base)
        XCTAssertTrue(expired.contains("This offer has expired."))
        XCTAssertTrue(expired.contains("Code: SAVE5"))
        XCTAssertTrue(expired.contains("https://localbuzz.app/specials/special-1"))

        let business = DetailShareTextBuilder.forBusiness(makeBusiness())
        XCTAssertTrue(business.contains("https://localbuzz.app/businesses/business-1"))
    }

    // MARK: Engagement / report support

    func testEngagementWireStringsMatchTheCallableContract() {
        XCTAssertEqual(EngagementActionType.detailView.rawValue, "detail_view")
        XCTAssertEqual(EngagementActionType.calendarOpen.rawValue, "calendar_open")
        XCTAssertEqual(EngagementActionType.couponCopy.rawValue, "coupon_copy")
        XCTAssertEqual(EngagementActionType.reportSubmitted.rawValue, "report_submitted")
    }

    func testDetailViewIdempotencyKeyBucketsByUtcHour() {
        XCTAssertEqual(
            DetailSupport.detailViewIdempotencyKey(uid: "u1", entity: "event", entityId: "e1", now: base),
            "detailview_u1_event_e1_2023111422"
        )
        XCTAssertEqual(
            DetailSupport.detailViewIdempotencyKey(uid: nil, entity: "business", entityId: "b1", now: base.addingTimeInterval(1800)),
            "detailview_anon_business_b1_2023111422"
        )
        XCTAssertEqual(
            DetailSupport.detailViewIdempotencyKey(uid: nil, entity: "business", entityId: "b1", now: base.addingTimeInterval(3600)),
            "detailview_anon_business_b1_2023111423"
        )
    }

    func testReportSheetSubmitRules() {
        var sheet = ReportSheetState(entityType: .event, entityId: "e1")
        XCTAssertFalse(sheet.canSubmit, "No reason chosen yet")
        sheet.selectedReason = DetailReportReasons.spam
        XCTAssertTrue(sheet.canSubmit)
        sheet.cooldownActive = true
        XCTAssertFalse(sheet.canSubmit, "Cooldown blocks resubmission")
        sheet.cooldownActive = false
        sheet.didSubmit = true
        XCTAssertFalse(sheet.canSubmit)
        XCTAssertEqual(DetailReportReasons.all.count, 8)
        XCTAssertTrue(DetailReportReasons.all.contains("Business closed"))
        XCTAssertEqual(ReportContentSheet.entityLabel(.buzzMessage), "buzz message")
    }

    func testReportCooldownIsOneMinute() {
        XCTAssertFalse(DetailSupport.isOnCooldown(lastSubmittedAt: nil, now: base))
        XCTAssertTrue(DetailSupport.isOnCooldown(lastSubmittedAt: base.addingTimeInterval(-30), now: base))
        XCTAssertFalse(DetailSupport.isOnCooldown(lastSubmittedAt: base.addingTimeInterval(-61), now: base))
    }

    func testStandaloneReportMapsOnlyContentEntitiesToEngagement() {
        XCTAssertEqual(ReportViewModel.savedItemEntityType(.event), .event)
        XCTAssertEqual(ReportViewModel.savedItemEntityType(.special), .special)
        XCTAssertEqual(ReportViewModel.savedItemEntityType(.business), .business)
        XCTAssertNil(ReportViewModel.savedItemEntityType(.user))
        XCTAssertNil(ReportViewModel.savedItemEntityType(.buzzMessage))
    }

    // MARK: Saved items

    func testSavedEventSortsBySoonestRecentAndNearest() {
        let a = SavedEntry.event(savedItem: makeSaved("a", type: .event, createdAt: Date(timeIntervalSince1970: 100)),
                                 event: makeEvent(id: "a", startAt: base.addingTimeInterval(200)), distanceMiles: 5)
        let b = SavedEntry.event(savedItem: makeSaved("b", type: .event, createdAt: Date(timeIntervalSince1970: 300)),
                                 event: makeEvent(id: "b", startAt: base.addingTimeInterval(100)), distanceMiles: nil)
        let c = SavedEntry.event(savedItem: makeSaved("c", type: .event, createdAt: Date(timeIntervalSince1970: 200)),
                                 event: makeEvent(id: "c", startAt: base.addingTimeInterval(300)), distanceMiles: 1)
        let unavailable = SavedEntry.unavailable(savedItem: makeSaved("z", type: .event, createdAt: nil))
        let all = [a, b, c, unavailable]

        XCTAssertEqual(SavedViewModel.sortEvents(all, by: .soonest).map { $0.savedItem.id }, ["b", "a", "c", "z"])
        XCTAssertEqual(SavedViewModel.sortEvents(all, by: .recentlySaved).map { $0.savedItem.id }, ["b", "c", "a", "z"])
        XCTAssertEqual(Array(SavedViewModel.sortEvents(all, by: .nearest).map { $0.savedItem.id }.prefix(2)), ["c", "a"])
    }

    func testSavedSpecialAndBusinessSorts() {
        let soon = SavedEntry.special(savedItem: makeSaved("s1", type: .special, createdAt: nil),
                                      special: makeSpecial(id: "s1", expiresAt: base.addingTimeInterval(10)), businessName: nil, distanceMiles: nil)
        let later = SavedEntry.special(savedItem: makeSaved("s2", type: .special, createdAt: nil),
                                       special: makeSpecial(id: "s2", expiresAt: base.addingTimeInterval(99)), businessName: nil, distanceMiles: nil)
        XCTAssertEqual(SavedViewModel.sortSpecials([later, soon], by: .expiringSoon).map { $0.savedItem.id }, ["s1", "s2"])

        let zed = SavedEntry.business(savedItem: makeSaved("b1", type: .business, createdAt: nil), business: makeBusiness(name: "Zed"), distanceMiles: nil)
        let alpha = SavedEntry.business(savedItem: makeSaved("b2", type: .business, createdAt: nil), business: makeBusiness(name: "Alpha"), distanceMiles: nil)
        XCTAssertEqual(SavedViewModel.sortBusinesses([zed, alpha], by: .name).map { $0.savedItem.id }, ["b2", "b1"])
    }

    func testSavedRowTextHelpers() {
        XCTAssertEqual(SavedItemsScreen.eventDateText(makeEvent()), "2023-11-14")
        XCTAssertEqual(SavedItemsScreen.specialExpirationText(makeSpecial(expiresAt: base.addingTimeInterval(-5)), now: base), "Expired")
        XCTAssertEqual(SavedItemsScreen.specialExpirationText(makeSpecial(expiresAt: base.addingTimeInterval(60)), now: base), "Ends today")
    }

    func testSavedTabAndSortLabelsMatchAndroid() {
        XCTAssertEqual(SavedTab.allCases.map(\.label), ["Events", "Specials", "Businesses"])
        XCTAssertEqual(EventSortOption.allCases.map(\.label), ["Soonest", "Recently saved", "Nearest"])
        XCTAssertEqual(SpecialSortOption.allCases.map(\.label), ["Expiring soon", "Recently saved", "Nearest"])
        XCTAssertEqual(BusinessSortOption.allCases.map(\.label), ["Recently saved", "Nearest", "Name"])
    }
}
