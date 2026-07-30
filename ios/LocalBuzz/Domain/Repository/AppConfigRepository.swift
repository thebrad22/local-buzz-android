import Foundation

/// Mirrors Android's `AppConfigRepository`.
protocol AppConfigRepository {
    func getAppConfig(documentId: String) async -> DomainResult<AppConfig>
}
