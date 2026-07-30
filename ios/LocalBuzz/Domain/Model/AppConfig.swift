import Foundation

/// `appConfig/{documentId}` — publicly readable only for explicitly safe
/// fields (e.g. category taxonomy); server-write only. Client-tunable
/// feature flags belong in Firebase Remote Config instead — this collection
/// is for structured configuration Remote Config doesn't fit well. `values`
/// is intentionally a generic bag rather than a fixed shape, since no
/// concrete `appConfig` document is defined yet — see `DATA_MODEL.md`.
/// Mirrors Android's `AppConfig`.
struct AppConfig {
    let id: String
    let schemaVersion: Int
    let values: [String: Any?]
    let updatedAt: Date?
}
