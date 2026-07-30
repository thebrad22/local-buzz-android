import FirebaseFirestore
import Foundation

/// Mirrors Android's `ReportDto`/`Report`'s Firestore document shape.
struct ReportDto: Codable {
    @DocumentID var id: String?
    var schemaVersion: Int?
    var reporterUid: String?
    var entityType: String?
    var entityId: String?
    var reason: String?
    var details: String?
    var status: String?
    var assignedModeratorUid: String?
    var resolution: String?
    @ServerTimestamp var createdAt: Date?
    @ServerTimestamp var updatedAt: Date?
    var resolvedAt: Date?
}

extension ReportDto {
    func toDomain() -> Report? {
        guard let id, let reporterUid, let entityId, let reason else { return nil }
        return Report(
            id: id,
            schemaVersion: schemaVersion ?? 1,
            reporterUid: reporterUid,
            entityType: ReportEntityType.fromValue(entityType),
            entityId: entityId,
            reason: reason,
            details: details,
            status: ReportStatus.fromValue(status),
            assignedModeratorUid: assignedModeratorUid,
            resolution: resolution,
            createdAt: createdAt,
            updatedAt: updatedAt,
            resolvedAt: resolvedAt
        )
    }
}

/// Matches Android's `reportCreateMap` — every field beyond the reporter's
/// own input (`status`, timestamps) is forced to a safe server-controlled
/// default, never taken from client-supplied values.
func reportCreateMap(
    reporterUid: String,
    entityType: ReportEntityType,
    entityId: String,
    reason: String,
    details: String?
) -> [String: Any] {
    var map: [String: Any] = [
        "schemaVersion": 1,
        "reporterUid": reporterUid,
        "entityType": entityType.rawValue,
        "entityId": entityId,
        "reason": String(reason.prefix(Report.maxReasonLength)),
        "status": ReportStatus.pending.rawValue,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
    if let details, !details.isEmpty {
        map["details"] = String(details.prefix(Report.maxDetailsLength))
    }
    return map
}
