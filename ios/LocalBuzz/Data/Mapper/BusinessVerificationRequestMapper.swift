import FirebaseFirestore
import Foundation

/// Mirrors Android's `BusinessVerificationRequestMapper.kt`.

extension BusinessVerificationRequestDto {
    func toDomain() -> BusinessVerificationRequest {
        BusinessVerificationRequest(
            id: id ?? "",
            schemaVersion: schemaVersion,
            businessId: businessId,
            requesterUid: requesterUid,
            method: BusinessVerificationRequestMethod.fromValue(method),
            businessEmail: businessEmail,
            businessPhone: businessPhone,
            evidenceStoragePath: evidenceStoragePath,
            notes: notes,
            status: BusinessVerificationRequestStatus.fromValue(status),
            reviewerUid: reviewerUid,
            reviewReason: reviewReason,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue(),
            reviewedAt: reviewedAt?.dateValue()
        )
    }
}

/// Review fields (reviewerUid/reviewReason/status transitions) are never included — server/admin-only (SECURITY.md).
func businessVerificationRequestCreateMap(
    businessId: String,
    requesterUid: String,
    method: BusinessVerificationRequestMethod,
    businessEmail: String?,
    businessPhone: String?,
    evidenceStoragePath: String?,
    notes: String?
) -> [String: Any?] {
    precondition((notes?.count ?? 0) <= BusinessVerificationRequest.maxNotesLength,
                 "notes must be at most \(BusinessVerificationRequest.maxNotesLength) characters")
    return [
        "schemaVersion": BusinessVerificationRequestDto.currentSchemaVersion,
        "businessId": businessId,
        "requesterUid": requesterUid,
        "method": method.rawValue,
        "businessEmail": businessEmail,
        "businessPhone": businessPhone,
        "evidenceStoragePath": evidenceStoragePath,
        "notes": notes,
        "status": BusinessVerificationRequestStatus.pending.rawValue,
        "reviewerUid": nil,
        "reviewReason": nil,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "reviewedAt": nil,
    ]
}
