import FirebaseFirestore
import Foundation

/// Mirrors Android's `SavedItemDto`.
struct SavedItemDto: Codable {
    @DocumentID var id: String?
    var schemaVersion: Int?
    var entityType: String?
    var entityId: String?
    @ServerTimestamp var createdAt: Date?
}

extension SavedItemDto {
    func toDomain(uid: String) -> SavedItem? {
        guard let id, let entityId else { return nil }
        return SavedItem(
            id: id,
            uid: uid,
            schemaVersion: schemaVersion ?? 1,
            entityType: SavedItemEntityType.fromValue(entityType),
            entityId: entityId,
            createdAt: createdAt
        )
    }
}

func savedItemCreateMap(entityType: SavedItemEntityType, entityId: String) -> [String: Any] {
    [
        "schemaVersion": 1,
        "entityType": entityType.rawValue,
        "entityId": entityId,
        "createdAt": FieldValue.serverTimestamp(),
    ]
}
