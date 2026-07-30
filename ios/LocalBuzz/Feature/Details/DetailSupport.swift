import Foundation

/// Logic every detail ViewModel (Event/Special/Business/Report) shares —
/// Android duplicates these small pieces in each ViewModel
/// (`ReportViewModel`'s doc explains why); on iOS they're factored once, with
/// identical behavior.
enum DetailSupport {
    /// One report per minute per screen instance (`REPORT_COOLDOWN` on Android).
    static let reportCooldown: TimeInterval = 60
    static let similarLimit = 5
    static let defaultRadiusMiles = 25

    /// `detailview_{uid|anon}_{entity}_{id}_{yyyyMMddHH UTC}` — makes repeat
    /// views within the same hour a single protected-counter increment.
    static func detailViewIdempotencyKey(uid: String?, entity: String, entityId: String, now: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "UTC")
        formatter.dateFormat = "yyyyMMddHH"
        return "detailview_\(uid ?? "anon")_\(entity)_\(entityId)_\(formatter.string(from: now))"
    }

    static func distanceMiles(center: GeoLocation?, latitude: Double?, longitude: Double?) -> Double? {
        guard let center, let latitude, let longitude else { return nil }
        return GeoDistance.haversineDistanceMiles(
            latitude1: center.latitude, longitude1: center.longitude, latitude2: latitude, longitude2: longitude
        )
    }

    static func isOnCooldown(lastSubmittedAt: Date?, now: Date) -> Bool {
        guard let lastSubmittedAt else { return false }
        return now.timeIntervalSince(lastSubmittedAt) < reportCooldown
    }

    /// Submits the sheet's report and returns the sheet's next state plus
    /// whether it succeeded. Callers record the `report_submitted` engagement
    /// and cooldown timestamp on success.
    static func submitReport(
        sheet: ReportSheetState,
        uid: String?,
        reportRepository: ReportRepository
    ) async -> (sheet: ReportSheetState, didSucceed: Bool) {
        var next = sheet
        guard sheet.canSubmit, let reason = sheet.selectedReason else { return (sheet, false) }
        guard let uid else {
            next.errorMessage = "Sign in to submit a report."
            return (next, false)
        }
        let trimmed = sheet.details.trimmingCharacters(in: .whitespacesAndNewlines)
        let result = await reportRepository.createReport(
            reporterUid: uid, entityType: sheet.entityType, entityId: sheet.entityId,
            reason: reason, details: trimmed.isEmpty ? nil : trimmed
        )
        next.isSubmitting = false
        switch result {
        case .success:
            next.didSubmit = true
            return (next, true)
        case .failure:
            next.errorMessage = "Couldn't submit your report. Try again."
            return (next, false)
        }
    }
}
