import Foundation

protocol BlockRepository {
    func blockUser(uid: String, blockedUid: String) async -> DomainResult<Void>
    func unblockUser(uid: String, blockedUid: String) async -> DomainResult<Void>
    func observeBlockedUsers(uid: String) -> AsyncStream<DomainResult<[Block]>>
}

/// Mirrors Android's `BuzzRepository`.
protocol BuzzRepository {
    func getChannel(channelId: String) async -> DomainResult<BuzzChannel>

    /// Nearest-first; empty on no match, never a fabricated channel.
    func findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) async -> DomainResult<[BuzzChannel]>

    /// Real-time, oldest-first for display. `isFromCache` backs the offline banner.
    func observeMessages(channelId: String, limit: Int) -> AsyncStream<DomainResult<BuzzMessagePage>>

    /// One-shot page older than `beforeCreatedAt`, oldest-first.
    func getOlderMessages(channelId: String, beforeCreatedAt: Date, limit: Int) async -> DomainResult<[BuzzMessage]>

    func getReplies(channelId: String, rootMessageId: String) async -> DomainResult<[BuzzMessage]>
    func getMessage(channelId: String, messageId: String) async -> DomainResult<BuzzMessage>

    func sendMessage(channelId: String, authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?) async -> DomainResult<String>

    /// Uploads `localImageURL` (if any) to `buzz/{channelId}/{uid}/{messageId}/{messageId}.jpg`
    /// *before* creating the message doc under the same client-generated ID.
    /// If the upload fails, no message doc is created.
    func sendMessageWithOptionalImage(
        channelId: String, authorUid: String, text: String?, localImageURL: URL?, replyToMessageId: String?,
        onUploadProgress: @escaping @Sendable (Double) -> Void
    ) async -> DomainResult<String>

    func editMessage(channelId: String, messageId: String, text: String) async -> DomainResult<Void>
    func softDeleteMessage(channelId: String, messageId: String) async -> DomainResult<Void>

    func observeReactions(channelId: String, messageId: String) -> AsyncStream<DomainResult<[BuzzReaction]>>
    func setReaction(channelId: String, messageId: String, uid: String, emoji: BuzzReactionEmoji) async -> DomainResult<Void>
    func removeReaction(channelId: String, messageId: String, uid: String) async -> DomainResult<Void>

    /// Expected to fail with `.backendUnavailable` (Spark plan) — callers must treat that as non-fatal.
    func requestModerationCheck(channelId: String, messageId: String) async -> DomainResult<BuzzModerationCheckResult>
    func setModerationStatus(channelId: String, messageId: String, status: ModerationStatus) async -> DomainResult<Void>
    func addModerationLabel(channelId: String, messageId: String, label: String) async -> DomainResult<Void>
}

extension BuzzRepository {
    func findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double) async -> DomainResult<[BuzzChannel]> {
        await findNearestChannels(centerLatitude: centerLatitude, centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: 5)
    }

    func observeMessages(channelId: String) -> AsyncStream<DomainResult<BuzzMessagePage>> {
        observeMessages(channelId: channelId, limit: 50)
    }

    func getOlderMessages(channelId: String, beforeCreatedAt: Date) async -> DomainResult<[BuzzMessage]> {
        await getOlderMessages(channelId: channelId, beforeCreatedAt: beforeCreatedAt, limit: 50)
    }
}
