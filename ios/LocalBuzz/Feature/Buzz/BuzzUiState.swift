import Foundation
import SwiftUI

enum ConnectionState: Equatable { case online, offline, reconnecting }

struct BuzzRejectionNotice: Equatable {
    let messageId: String
    let reason: String
}

/// Everything shown once a channel is resolved. The orthogonal concerns
/// (paging, sending, editing, replying, moderation, offline) are plain
/// fields, matching Android's `BuzzUiState.Content`.
struct BuzzContent {
    var channel: BuzzChannel
    var myUid: String?
    var isModerator = false
    var messages: [BuzzMessage] = []
    /// Looked up on demand per unique `authorUid` — never a message-doc field.
    var authorProfiles: [String: PublicProfile] = [:]
    var isGuidelinesBannerDismissed = false
    var connection: ConnectionState = .online
    var isLoadingOlderMessages = false
    var hasMoreOlderMessages = true
    var newMessageIndicatorVisible = false
    var composerText = ""
    var isSending = false
    var pendingImageURL: URL?
    var isUploadingImage = false
    var editingMessageId: String?
    var replyTarget: BuzzMessage?
    var slowModeRemainingSeconds = 0
    var pendingModerationMessageIds: Set<String> = []
    var lastRejection: BuzzRejectionNotice?

    var canSend: Bool {
        !isSending && slowModeRemainingSeconds <= 0
            && (!composerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || pendingImageURL != nil)
            && composerText.count <= BuzzMessage.maxTextLength
    }
}

/// Top-level states are genuinely mutually exclusive, so they're enum cases.
enum BuzzUiState {
    case entitlementLoading
    case subscriptionRequired(isRestoring: Bool, errorMessage: String?)
    case channelLoading
    /// Honest empty state — no `buzzChannels` doc within radius. Never fabricated.
    case noChannelNearby
    case channelError(String)
    case content(BuzzContent)
}

/// Navigation requests the screens consume (Android's `BuzzUiEffect.Navigate*`).
enum BuzzRoute: Hashable {
    case thread(channelId: String, messageId: String)
    case report(channelId: String, messageId: String)
    case guidelines
    case paywall
}

enum BuzzReportReasons {
    static let spam = "Spam"
    static let harassment = "Harassment"
    static let scam = "Scam"
    static let explicitContent = "Explicit content"
    static let personalInformation = "Personal information"
    static let violence = "Violence"
    static let other = "Other"
    static let all = [spam, harassment, scam, explicitContent, personalInformation, violence, other]
}

/// M3 baseline tertiary (Android's scheme doesn't override it).
enum BuzzColors {
    static let tertiary = Color(light: Color(hex: 0x7D5260), dark: Color(hex: 0xEFB8C8))
}

/// Pure helpers, split out for testing.
enum BuzzLogic {
    static func isWithinEditWindow(_ message: BuzzMessage, now: Date = Date()) -> Bool {
        guard let createdAt = message.createdAt else { return false }
        return now.timeIntervalSince(createdAt) / 60 < Double(BuzzMessage.editWindowMinutes)
    }

    /// Remaining slow-mode seconds after the user's last own, non-deleted message.
    static func slowModeRemaining(slowModeSeconds: Int, lastOwnMessageAt: Date?, now: Date = Date()) -> Int {
        guard slowModeSeconds > 0, let lastOwnMessageAt else { return 0 }
        let elapsed = Int(now.timeIntervalSince(lastOwnMessageAt))
        return max(0, slowModeSeconds - elapsed)
    }

    static func lastOwnMessageDate(_ messages: [BuzzMessage], uid: String) -> Date? {
        messages.last(where: { $0.authorUid == uid && $0.deletedAt == nil })?.createdAt
    }

    static func headerLabel(_ channel: BuzzChannel) -> String {
        if let label = channel.locationLabel { return label }
        let joined = [channel.city, channel.state].compactMap { $0 }.joined(separator: ", ")
        return joined.isEmpty ? channel.name : joined
    }

    static func timestamp(_ message: BuzzMessage, locale: Locale = .current, timeZone: TimeZone = .current) -> String {
        guard let createdAt = message.createdAt else { return "" }
        let formatter = DateFormatter()
        formatter.locale = locale
        formatter.timeZone = timeZone
        formatter.dateFormat = "h:mm a"
        return formatter.string(from: createdAt)
    }
}
