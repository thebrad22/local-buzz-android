import Foundation

/// Mirrors Android's `DataExportRepository` (callables `requestDataExport`,
/// `deleteDataExport`, `createDataExportDownload` — not deployed on the
/// Spark plan, so these fail until the backend ships, same as Android).
protocol DataExportRepository {
    func requestExport(uid: String) async -> DomainResult<String>
    /// Most-recent-first.
    func observeExportRequests(uid: String) -> AsyncStream<DomainResult<[DataExportRequest]>>
    func deleteExportRecord(requestId: String) async -> DomainResult<Void>
    func getDownloadUrl(requestId: String) async -> DomainResult<String>
}
