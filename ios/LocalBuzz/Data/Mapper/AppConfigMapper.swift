import FirebaseFirestore
import Foundation

/// `AppConfig` deliberately has no DTO/`Codable` class — its shape is a
/// generic bag of server-defined values (see the domain model's doc
/// comment), which doesn't fit a fixed `Codable` mapping. This reads
/// directly from a `DocumentSnapshot`'s raw `data()` dictionary instead.
/// Mirrors Android's `AppConfigMapper.kt`.
func appConfigFromRawData(id: String, data: [String: Any]) -> AppConfig {
    let schemaVersion = (data["schemaVersion"] as? Int) ?? 1
    let updatedAt = (data["updatedAt"] as? Timestamp)?.dateValue()
    var values = data
    values.removeValue(forKey: "schemaVersion")
    values.removeValue(forKey: "updatedAt")
    return AppConfig(id: id, schemaVersion: schemaVersion, values: values, updatedAt: updatedAt)
}
