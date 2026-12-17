import Foundation

/// `blocks/{uid}/blockedUsers/{blockedUid}` — owner-only. Mirrors Android's `Block`.
struct Block: Equatable {
    let uid: String
    let blockedUid: String
    var schemaVersion: Int = 1
    var createdAt: Date?
}

enum BuzzChannelStatus: String {
    case active, readOnly = "read_only", archived, suspended, unknown

    static func fromValue(_ value: String?) -> BuzzChannelStatus {
        value.flatMap(BuzzChannelStatus.init(rawValue:)) ?? .unknown
    }
}

/// `buzzChannels/{channelId}` — read-only from the client. Mirrors Android's `BuzzChannel`.
struct BuzzChannel: Equatable, Identifiable {
    let id: String
    var schemaVersion: Int = 1
    let name: String
    var locationLabel: String?
    var city: String?
    var state: String?
    var country: String?
    var center: GeoLocation?
    var geohash: String?
    var radiusMiles: Int?
    var status: BuzzChannelStatus = .active
    var slowModeSeconds: Int = 0
    var minimumAccountAgeHours: Int = 0
    var createdAt: Date?
    var updatedAt: Date?
}

enum ModerationStatus: String {
    case pending, approved, rejected, hidden, removed, unknown

    static func fromValue(_ value: String?) -> ModerationStatus {
        value.flatMap(ModerationStatus.init(rawValue:)) ?? .unknown
    }
}

/// `buzzChannels/{channelId}/messages/{messageId}`. Mirrors Android's `BuzzMessage`.
struct BuzzMessage: Equatable, Identifiable {
    static let maxTextLength = 1000
    static let editWindowMinutes = 15

    let id: String
    let channelId: String
    var schemaVersion: Int = 1
    let authorUid: String
    var text: String?
    var imageUrl: String?
    var replyToMessageId: String?
    var reactionCounts: [String: Int] = [:]
    var moderationStatus: ModerationStatus = .approved
    var moderationLabels: [String] = []
    var createdAt: Date?
    var editedAt: Date?
    var deletedAt: Date?
}

/// A real-time message batch plus Firestore's cache-vs-server signal.
struct BuzzMessagePage: Equatable {
    let messages: [BuzzMessage]
    let isFromCache: Bool
}

/// Response of the `moderateBuzzMessage` callable.
struct BuzzModerationCheckResult: Equatable {
    let status: ModerationStatus
    let labels: [String]
    let rejectionReason: String?
}

/// The closed reaction set (BUZZ.md §2).
enum BuzzReactionEmoji: String, CaseIterable {
    case thumbsUp = "👍"
    case heart = "❤️"
    case laugh = "😂"
    case wow = "😮"
    case sad = "😢"
    case celebrate = "🎉"

    var emoji: String { rawValue }

    static func fromEmoji(_ value: String?) -> BuzzReactionEmoji? {
        value.flatMap(BuzzReactionEmoji.init(rawValue:))
    }
}

/// `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}` — doc ID is the uid.
struct BuzzReaction: Equatable {
    let uid: String
    let emoji: BuzzReactionEmoji
    var createdAt: Date?
}

struct BuzzReactionSummary: Equatable {
    let emoji: BuzzReactionEmoji
    let count: Int
    let reactedByMe: Bool
}

extension Array where Element == BuzzReaction {
    /// Count per emoji, most-reacted first. Ties keep first-seen order (Android's
    /// `sortedByDescending` is stable, so tie order follows `groupBy` insertion order).
    func summarize(myUid: String?) -> [BuzzReactionSummary] {
        var order: [BuzzReactionEmoji] = []
        var groups: [BuzzReactionEmoji: [BuzzReaction]] = [:]
        for reaction in self {
            if groups[reaction.emoji] == nil { order.append(reaction.emoji) }
            groups[reaction.emoji, default: []].append(reaction)
        }
        let summaries = order.map { emoji -> BuzzReactionSummary in
            let reactions = groups[emoji] ?? []
            return BuzzReactionSummary(
                emoji: emoji,
                count: reactions.count,
                reactedByMe: myUid != nil && reactions.contains { $0.uid == myUid }
            )
        }
        // Stable sort by descending count.
        return summaries.enumerated()
            .sorted { lhs, rhs in lhs.element.count != rhs.element.count ? lhs.element.count > rhs.element.count : lhs.offset < rhs.offset }
            .map(\.element)
    }
}
