import FirebaseFirestore
import Foundation

extension BlockDto {
    func toDomain(uid: String) -> Block? {
        guard let blockedUid else { return nil }
        return Block(uid: uid, blockedUid: blockedUid, schemaVersion: schemaVersion ?? 1, createdAt: createdAt)
    }
}

func blockCreateMap(uid: String, blockedUid: String) -> [String: Any] {
    precondition(uid != blockedUid, "a user cannot block themselves")
    return [
        "schemaVersion": BlockDto.currentSchemaVersion,
        "createdAt": FieldValue.serverTimestamp(),
    ]
}

extension BuzzChannelDto {
    func toDomain() -> BuzzChannel? {
        guard let id else { return nil }
        return BuzzChannel(
            id: id,
            schemaVersion: schemaVersion ?? 1,
            name: name ?? "",
            locationLabel: locationLabel,
            city: city,
            state: state,
            country: country,
            center: center?.toGeoLocation(),
            geohash: geohash,
            radiusMiles: radiusMiles,
            status: BuzzChannelStatus.fromValue(status ?? "active"),
            slowModeSeconds: slowModeSeconds ?? 0,
            minimumAccountAgeHours: minimumAccountAgeHours ?? 0,
            createdAt: createdAt,
            updatedAt: updatedAt
        )
    }
}

extension BuzzMessageDto {
    func toDomain(channelId: String) -> BuzzMessage? {
        guard let id else { return nil }
        return BuzzMessage(
            id: id,
            channelId: channelId,
            schemaVersion: schemaVersion ?? 1,
            authorUid: authorUid ?? "",
            text: text,
            imageUrl: imageUrl,
            replyToMessageId: replyToMessageId,
            reactionCounts: reactionCounts ?? [:],
            moderationStatus: ModerationStatus.fromValue(moderationStatus ?? "approved"),
            moderationLabels: moderationLabels ?? [],
            createdAt: createdAt,
            editedAt: editedAt,
            deletedAt: deletedAt
        )
    }
}

/// Author-as-self create. `moderationStatus`/`moderationLabels`/`reactionCounts`
/// are always forced to safe defaults — never from caller input (SECURITY.md).
/// Throws (Android's `require`) on an empty message or over-length text.
func buzzMessageCreateMap(authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?) throws -> [String: Any] {
    let hasText = !(text?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true)
    guard hasText || imageUrl != nil else { throw BuzzValidationError.message("a message needs text or an image") }
    guard (text?.count ?? 0) <= BuzzMessage.maxTextLength else {
        throw BuzzValidationError.message("text must be at most \(BuzzMessage.maxTextLength) characters")
    }
    return [
        "schemaVersion": BuzzMessageDto.currentSchemaVersion,
        "authorUid": authorUid,
        "text": text as Any? ?? NSNull(),
        "imageUrl": imageUrl as Any? ?? NSNull(),
        "replyToMessageId": replyToMessageId as Any? ?? NSNull(),
        "reactionCounts": [String: Int](),
        "moderationStatus": ModerationStatus.approved.rawValue,
        "moderationLabels": [String](),
        "createdAt": FieldValue.serverTimestamp(),
        "editedAt": NSNull(),
        "deletedAt": NSNull(),
    ]
}

func buzzMessageEditMap(text: String) throws -> [String: Any] {
    guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, text.count <= BuzzMessage.maxTextLength else {
        throw BuzzValidationError.message("text must be 1..\(BuzzMessage.maxTextLength) characters")
    }
    return ["text": text, "editedAt": FieldValue.serverTimestamp()]
}

/// Soft-delete — retains author/timestamps for thread continuity, clears the body.
func buzzMessageSoftDeleteMap() -> [String: Any] {
    ["text": NSNull(), "imageUrl": NSNull(), "deletedAt": FieldValue.serverTimestamp()]
}

/// The doc ID is the reacting user's uid by construction, so it's read directly.
func buzzReaction(from snapshot: DocumentSnapshot) -> BuzzReaction? {
    guard let emoji = BuzzReactionEmoji.fromEmoji(snapshot.data()?["emoji"] as? String) else { return nil }
    return BuzzReaction(uid: snapshot.documentID, emoji: emoji, createdAt: (snapshot.data()?["createdAt"] as? Timestamp)?.dateValue())
}

func buzzReactionCreateMap(emoji: BuzzReactionEmoji) -> [String: Any] {
    ["emoji": emoji.emoji, "createdAt": FieldValue.serverTimestamp()]
}

enum BuzzValidationError: Error, Equatable {
    case message(String)
}
