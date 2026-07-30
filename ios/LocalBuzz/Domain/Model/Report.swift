import Foundation

/// Mirrors Android's `ReportEntityType`. Ported here (not a dedicated Chunk
/// 3c session, which hasn't run yet) because Home's report flow needs it — a
/// necessary boundary extension, same category as Chunk 6's `SavedItem` port.
/// A future Chunk 3c session should treat this file as already shipped.
enum ReportEntityType: String {
    case event, special, business
    case buzzMessage = "buzz_message"
    case user, unknown

    static func fromValue(_ value: String?) -> ReportEntityType {
        ReportEntityType(rawValue: value ?? "") ?? .unknown
    }
}

/// First-pass working set — moderator/admin tooling in a later chunk may
/// extend this list. Mirrors Android's `ReportStatus`.
enum ReportStatus: String {
    case pending
    case inReview = "in_review"
    case resolved, dismissed, unknown

    static func fromValue(_ value: String?) -> ReportStatus {
        ReportStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// `reports/{reportId}`. `assignedModeratorUid`/`resolution`/`status`
/// transitions beyond the initial "pending" are moderator/admin-only — the
/// reporter can create and (optionally) read their own report, never triage
/// it (SECURITY.md). Not publicly listable. Mirrors Android's `Report`.
struct Report: Identifiable {
    let id: String
    let schemaVersion: Int
    let reporterUid: String
    let entityType: ReportEntityType
    let entityId: String
    let reason: String
    let details: String?
    let status: ReportStatus
    let assignedModeratorUid: String?
    let resolution: String?
    let createdAt: Date?
    let updatedAt: Date?
    let resolvedAt: Date?

    static let maxReasonLength = 200
    static let maxDetailsLength = 2000
}
