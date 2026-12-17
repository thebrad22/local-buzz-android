import XCTest
@testable import LocalBuzz

final class Chunk11BuzzTests: XCTestCase {
    private func message(createdAt: Date?, author: String = "u", deleted: Bool = false) -> BuzzMessage {
        BuzzMessage(id: UUID().uuidString, channelId: "c", authorUid: author, createdAt: createdAt, deletedAt: deleted ? Date() : nil)
    }

    func testEditWindowIs15Minutes() {
        let now = Date()
        XCTAssertTrue(BuzzLogic.isWithinEditWindow(message(createdAt: now.addingTimeInterval(-14 * 60)), now: now))
        XCTAssertFalse(BuzzLogic.isWithinEditWindow(message(createdAt: now.addingTimeInterval(-15 * 60)), now: now))
        XCTAssertFalse(BuzzLogic.isWithinEditWindow(message(createdAt: nil), now: now))
    }

    func testSlowModeRemaining() {
        let now = Date()
        XCTAssertEqual(BuzzLogic.slowModeRemaining(slowModeSeconds: 30, lastOwnMessageAt: now.addingTimeInterval(-10), now: now), 20)
        XCTAssertEqual(BuzzLogic.slowModeRemaining(slowModeSeconds: 30, lastOwnMessageAt: now.addingTimeInterval(-40), now: now), 0)
        XCTAssertEqual(BuzzLogic.slowModeRemaining(slowModeSeconds: 0, lastOwnMessageAt: now, now: now), 0)
        XCTAssertEqual(BuzzLogic.slowModeRemaining(slowModeSeconds: 30, lastOwnMessageAt: nil, now: now), 0)
    }

    func testLastOwnMessageIgnoresDeletedAndOthers() {
        let early = Date(timeIntervalSince1970: 100)
        let late = Date(timeIntervalSince1970: 200)
        let messages = [
            message(createdAt: early, author: "me"),
            message(createdAt: late, author: "other"),
            message(createdAt: late, author: "me", deleted: true),
        ]
        XCTAssertEqual(BuzzLogic.lastOwnMessageDate(messages, uid: "me"), early)
    }

    func testHeaderLabelFallbacks() {
        XCTAssertEqual(BuzzLogic.headerLabel(BuzzChannel(id: "1", name: "Name", locationLabel: "Downtown")), "Downtown")
        XCTAssertEqual(BuzzLogic.headerLabel(BuzzChannel(id: "1", name: "Name", city: "Austin", state: "TX")), "Austin, TX")
        XCTAssertEqual(BuzzLogic.headerLabel(BuzzChannel(id: "1", name: "Name")), "Name")
    }

    func testTimestampFormat() {
        let utc = TimeZone(identifier: "UTC")!
        let msg = message(createdAt: Date(timeIntervalSince1970: 13 * 3600 + 5 * 60))
        XCTAssertEqual(BuzzLogic.timestamp(msg, locale: Locale(identifier: "en_US_POSIX"), timeZone: utc), "1:05 PM")
        XCTAssertEqual(BuzzLogic.timestamp(message(createdAt: nil)), "")
    }

    func testCanSendRules() {
        var content = BuzzContent(channel: BuzzChannel(id: "c", name: "n"))
        XCTAssertFalse(content.canSend)
        content.composerText = "hello"
        XCTAssertTrue(content.canSend)
        content.slowModeRemainingSeconds = 5
        XCTAssertFalse(content.canSend)
        content.slowModeRemainingSeconds = 0
        content.isSending = true
        XCTAssertFalse(content.canSend)
        content.isSending = false
        content.composerText = ""
        content.pendingImageURL = URL(fileURLWithPath: "/tmp/x.jpg")
        XCTAssertTrue(content.canSend)
        content.composerText = String(repeating: "a", count: BuzzMessage.maxTextLength + 1)
        XCTAssertFalse(content.canSend)
    }

    func testThreadCanSend() {
        var state = BuzzThreadUiState()
        XCTAssertFalse(state.canSend)
        state.replyText = "hi"
        XCTAssertTrue(state.canSend)
        state.isSending = true
        XCTAssertFalse(state.canSend)
    }

    func testReportReasonsMatchAndroid() {
        XCTAssertEqual(BuzzReportReasons.all, ["Spam", "Harassment", "Scam", "Explicit content", "Personal information", "Violence", "Other"])
    }

    func testNotificationRouterPublishesBuzzThread() {
        let router = NotificationRouter(deepLinkCoordinator: DeepLinkCoordinator(), pendingStore: PendingNotificationDeepLinkStore(defaults: UserDefaults(suiteName: "c11.\(UUID().uuidString)")!), isSignedIn: { true })
        router.route(.buzzThread(channelId: "c", messageId: "m"))
        XCTAssertEqual(router.pendingBuzzThread, BuzzThreadTarget(channelId: "c", messageId: "m"))
        router.consumeBuzzThread()
        XCTAssertNil(router.pendingBuzzThread)
    }
}
