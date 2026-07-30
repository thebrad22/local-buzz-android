import Foundation

/// Mirrors Android's `ReportRepository`. Ported here (Chunk 3c's territory,
/// not yet run) since Home's report sheet needs a working submit path —
/// same "necessary boundary extension" reasoning as `Report.swift`.
protocol ReportRepository {
    func createReport(
        reporterUid: String,
        entityType: ReportEntityType,
        entityId: String,
        reason: String,
        details: String?
    ) async -> DomainResult<String>

    /// Reporters may optionally read their own submissions (APP_SPEC.md); not a public listing.
    func getMyReport(reportId: String) async -> DomainResult<Report>
}
