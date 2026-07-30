import Foundation

/// Mirrors Android's `SavedItemEntityType`.
enum SavedItemEntityType: String {
    case event, special, business, unknown

    static func fromValue(_ value: String?) -> SavedItemEntityType {
        SavedItemEntityType(rawValue: value ?? "") ?? .unknown
    }
}

/// `users/{uid}/savedItems/{savedItemId}` — owner-only. `id` follows the
/// deterministic `{entityType}_{entityId}` scheme (`FirestorePaths.savedItemId`)
/// so re-saving the same item is idempotent instead of creating a duplicate.
/// Mirrors Android's `SavedItem`.
struct SavedItem: Identifiable {
    let id: String
    let uid: String
    let schemaVersion: Int
    let entityType: SavedItemEntityType
    let entityId: String
    let createdAt: Date?
}
