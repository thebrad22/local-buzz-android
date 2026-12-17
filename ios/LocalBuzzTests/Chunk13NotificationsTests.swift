import XCTest
@testable import LocalBuzz

final class Chunk13NotificationsTests: XCTestCase {
    // MARK: Destination resolver

    func testEventTypesResolveToEvent() {
        for type in [NotificationTypes.eventReminder, NotificationTypes.eventUpdated, NotificationTypes.eventCancelled] {
            XCTAssertEqual(resolveNotificationDestination(type: type, data: ["eventId": "e1"]), .event(eventId: "e1"))
            XCTAssertEqual(resolveNotificationDestination(type: type, data: ["eventId": "  "]), .unresolvable)
            XCTAssertEqual(resolveNotificationDestination(type: type, data: [:]), .unresolvable)
        }
    }

    func testSpecialBusinessTripAndAccountDestinations() {
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.specialExpiring, data: ["specialId": "s1"]), .special(specialId: "s1"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.businessVerification, data: ["businessId": "b1"]), .business(businessId: "b1"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.businessPostExpiring, data: ["businessId": "b1"]), .business(businessId: "b1"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.tripReminder, data: ["tripId": "t1"]), .trip(tripId: "t1"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.dataExportReady, data: [:]), .accountArea)
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.accountDeletionUpdate, data: [:]), .accountArea)
    }

    func testWeekendRecommendationPrefersEventThenSpecial() {
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.weekendRecommendation, data: ["eventId": "e", "specialId": "s"]), .event(eventId: "e"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.weekendRecommendation, data: ["specialId": "s"]), .special(specialId: "s"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.weekendRecommendation, data: [:]), .unresolvable)
    }

    func testBuzzRequiresBothIds() {
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.buzzReply, data: ["channelId": "c", "messageId": "m"]), .buzzThread(channelId: "c", messageId: "m"))
        XCTAssertEqual(resolveNotificationDestination(type: NotificationTypes.buzzReaction, data: ["channelId": "c"]), .unresolvable)
    }

    func testUnknownTypeAndRawDeepLinkNeverResolve() {
        XCTAssertEqual(resolveNotificationDestination(type: "mystery", data: ["deepLink": "https://evil.example", "eventId": "e"]), .unresolvable)
    }

    // MARK: Time formatter

    func testRelativeTimes() {
        let now = Date(timeIntervalSince1970: 1_000_000)
        func fmt(_ secondsAgo: TimeInterval) -> String { NotificationTimeFormatter.format(now.addingTimeInterval(-secondsAgo), now: now) }
        XCTAssertEqual(fmt(10), "Just now")
        XCTAssertEqual(fmt(-30), "Just now")
        XCTAssertEqual(fmt(5 * 60), "5m ago")
        XCTAssertEqual(fmt(3 * 3600), "3h ago")
        XCTAssertEqual(fmt(2 * 86400), "2d ago")
        XCTAssertFalse(fmt(10 * 86400).hasSuffix("ago"))
        XCTAssertEqual(NotificationTimeFormatter.format(nil), "")
    }

    // MARK: Token id

    func testTokenIdIsStable32CharHexPrefixOfSha256() {
        // SHA-256("abc") = ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad
        XCTAssertEqual(deriveFcmTokenId(deviceId: "abc"), "ba7816bf8f01cfea414140de5dae2223")
        XCTAssertEqual(deriveFcmTokenId(deviceId: "abc").count, 32)
    }

    func testDeviceIdPersists() {
        let defaults = UserDefaults(suiteName: "chunk13.\(UUID().uuidString)")!
        let store = UserDefaultsDeviceIdentifierStore(defaults: defaults)
        XCTAssertEqual(store.getOrCreateDeviceId(), store.getOrCreateDeviceId())
    }

    func testPendingStoreConsumesOnce() {
        let defaults = UserDefaults(suiteName: "chunk13.\(UUID().uuidString)")!
        let store = PendingNotificationDeepLinkStore(defaults: defaults)
        store.save(type: "event_reminder", data: ["eventId": "e1"])
        let first = store.consume()
        XCTAssertEqual(first?.type, "event_reminder")
        XCTAssertEqual(first?.data["eventId"], "e1")
        XCTAssertNil(store.consume())
    }

    // MARK: Preferences toggles

    func testEachToggleChangesOnlyItsOwnField() {
        let base = NotificationPreferences()
        for toggle in NotificationToggle.allCases {
            let flipped = toggle.setting(!toggle.value(in: base), in: base)
            XCTAssertNotEqual(flipped, base, "\(toggle)")
            XCTAssertEqual(toggle.setting(toggle.value(in: base), in: flipped), base, "\(toggle)")
        }
        XCTAssertEqual(NotificationToggle.allCases.count, 9)
    }

    func testPermissionMapping() {
        XCTAssertEqual(NotificationPermissionStatus.from(.notDetermined), .notRequested)
        XCTAssertEqual(NotificationPermissionStatus.from(.denied), .permanentlyDenied)
        XCTAssertEqual(NotificationPermissionStatus.from(.authorized), .granted)
        XCTAssertEqual(NotificationPermissionStatus.from(.provisional), .granted)
    }

    // MARK: Feed overlay

    func testDismissAndLocalUnreadOverlay() {
        let read = AppNotification(id: "a", uid: "u", type: "x", title: "A", readAt: Date())
        let unread = AppNotification(id: "b", uid: "u", type: "x", title: "B")
        XCTAssertEqual(NotificationFeedLogic.visible([read, unread], dismissedIds: ["a"]).map(\.id), ["b"])
        XCTAssertFalse(NotificationFeedLogic.isUnread(read, locallyMarkedUnreadIds: []))
        XCTAssertTrue(NotificationFeedLogic.isUnread(read, locallyMarkedUnreadIds: ["a"]))
        XCTAssertFalse(NotificationFeedLogic.hasUnread([read], locallyMarkedUnreadIds: []))
        XCTAssertTrue(NotificationFeedLogic.hasUnread([read, unread], locallyMarkedUnreadIds: []))
    }

    func testLoadMoreOnlyWhenLastFetchFilledLimit() {
        XCTAssertTrue(NotificationFeedLogic.canLoadMore(lastFetchSize: 20, limit: 20))
        XCTAssertFalse(NotificationFeedLogic.canLoadMore(lastFetchSize: 19, limit: 20))
    }

    func testDetailOpenButtonHiddenForNonNavigatingDestinations() {
        var state = NotificationDetailUiState(isLoading: false)
        state.notification = AppNotification(id: "1", uid: "u", type: NotificationTypes.dataExportReady, title: "t")
        XCTAssertFalse(state.showsOpenButton)
        state.notification = AppNotification(id: "1", uid: "u", type: NotificationTypes.eventReminder, title: "t", data: ["eventId": "e"])
        XCTAssertTrue(state.showsOpenButton)
        state.notification = AppNotification(id: "1", uid: "u", type: "unknown", title: "t")
        XCTAssertFalse(state.showsOpenButton)
    }
}
