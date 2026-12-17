import XCTest
@testable import LocalBuzz

final class Chunk3cBuzzBlocksTests: XCTestCase {
    func testStatusParsingFallsBackToUnknown() {
        XCTAssertEqual(BuzzChannelStatus.fromValue("read_only"), .readOnly)
        XCTAssertEqual(BuzzChannelStatus.fromValue("bogus"), .unknown)
        XCTAssertEqual(BuzzChannelStatus.fromValue(nil), .unknown)
        XCTAssertEqual(ModerationStatus.fromValue("hidden"), .hidden)
        XCTAssertEqual(ModerationStatus.fromValue("x"), .unknown)
    }

    func testReactionEmojiSetIsClosed() {
        XCTAssertEqual(BuzzReactionEmoji.allCases.count, 6)
        XCTAssertEqual(BuzzReactionEmoji.fromEmoji("🎉"), .celebrate)
        XCTAssertNil(BuzzReactionEmoji.fromEmoji("🔥"))
        XCTAssertNil(BuzzReactionEmoji.fromEmoji(nil))
    }

    func testSummarizeCountsSortsAndMarksMine() {
        let reactions = [
            BuzzReaction(uid: "a", emoji: .heart),
            BuzzReaction(uid: "b", emoji: .thumbsUp),
            BuzzReaction(uid: "me", emoji: .thumbsUp),
            BuzzReaction(uid: "c", emoji: .laugh),
        ]
        let summary = reactions.summarize(myUid: "me")
        XCTAssertEqual(summary.map(\.emoji), [.thumbsUp, .heart, .laugh]) // ties keep first-seen order
        XCTAssertEqual(summary.first?.count, 2)
        XCTAssertEqual(summary.first?.reactedByMe, true)
        XCTAssertEqual(summary[1].reactedByMe, false)
        XCTAssertEqual(reactions.summarize(myUid: nil).allSatisfy { !$0.reactedByMe }, true)
    }

    func testMessageCreateMapForcesSafeDefaults() throws {
        let map = try buzzMessageCreateMap(authorUid: "u", text: "hi", imageUrl: nil, replyToMessageId: nil)
        XCTAssertEqual(map["moderationStatus"] as? String, "approved")
        XCTAssertEqual((map["moderationLabels"] as? [String])?.count, 0)
        XCTAssertEqual((map["reactionCounts"] as? [String: Int])?.count, 0)
        XCTAssertEqual(map["authorUid"] as? String, "u")
    }

    func testMessageCreateValidation() {
        XCTAssertThrowsError(try buzzMessageCreateMap(authorUid: "u", text: "   ", imageUrl: nil, replyToMessageId: nil))
        XCTAssertNoThrow(try buzzMessageCreateMap(authorUid: "u", text: nil, imageUrl: "https://x/y.jpg", replyToMessageId: nil))
        let long = String(repeating: "a", count: BuzzMessage.maxTextLength + 1)
        XCTAssertThrowsError(try buzzMessageCreateMap(authorUid: "u", text: long, imageUrl: nil, replyToMessageId: nil))
        XCTAssertThrowsError(try buzzMessageEditMap(text: ""))
        XCTAssertNoThrow(try buzzMessageEditMap(text: "ok"))
    }

    func testSoftDeleteClearsBody() {
        let map = buzzMessageSoftDeleteMap()
        XCTAssertTrue(map["text"] is NSNull)
        XCTAssertTrue(map["imageUrl"] is NSNull)
        XCTAssertNotNil(map["deletedAt"])
    }

    func testDtoMapping() {
        var dto = BuzzMessageDto()
        XCTAssertNil(dto.toDomain(channelId: "c")) // no document id
        dto.authorUid = "u"
        dto.moderationStatus = "removed"
        dto.reactionCounts = ["👍": 2]
        let message = BuzzMessageDto(id: "m", authorUid: "u", reactionCounts: ["👍": 2], moderationStatus: "removed").toDomain(channelId: "c")
        XCTAssertEqual(message?.id, "m")
        XCTAssertEqual(message?.channelId, "c")
        XCTAssertEqual(message?.moderationStatus, .removed)
        XCTAssertEqual(message?.reactionCounts["👍"], 2)

        let channel = BuzzChannelDto(id: "ch", name: "Downtown", status: "read_only", slowModeSeconds: 30).toDomain()
        XCTAssertEqual(channel?.status, .readOnly)
        XCTAssertEqual(channel?.slowModeSeconds, 30)
    }

    func testBlockedMessagesAreFiltered() {
        let page = BuzzMessagePage(messages: [
            BuzzMessage(id: "1", channelId: "c", authorUid: "good"),
            BuzzMessage(id: "2", channelId: "c", authorUid: "bad"),
        ], isFromCache: true)
        let filtered = ObserveVisibleBuzzMessagesUseCase.filter(page, blockedUids: ["bad"])
        XCTAssertEqual(filtered.messages.map(\.id), ["1"])
        XCTAssertTrue(filtered.isFromCache)
    }

    func testBlockedUserSupportingText() {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        formatter.timeZone = TimeZone(identifier: "UTC")
        let date = Date(timeIntervalSince1970: 0)
        XCTAssertEqual(BlockedUserUi(blockedUid: "u", displayName: "n", photoUrl: nil, approximateAreaLabel: "Austin", blockedAt: date)
            .supportingText(formatter: formatter), "Austin · Blocked Jan 1, 1970")
        XCTAssertNil(BlockedUserUi(blockedUid: "u", displayName: "n", photoUrl: nil, approximateAreaLabel: nil, blockedAt: nil)
            .supportingText(formatter: formatter))
    }
}
