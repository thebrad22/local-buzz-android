import Foundation

/// Source-backed external business search. Calls Gemini directly from the
/// client (this project has no deployed Cloud Functions — Spark plan),
/// mirroring Android's `ExternalBusinessDiscoveryRepository`.
/// `DomainError.quotaExceeded` is a first-class, expected outcome —
/// callers render it as "you've reached today's search limit," never a
/// generic error banner. Declared in `Data/Repository/` for the same
/// reason `ExternalEventDiscoveryRepository` is.
protocol ExternalBusinessDiscoveryRepository {
    func searchBusinesses(request: BusinessDiscoverySearchRequest) async -> DomainResult<BusinessDiscoverySearchResult>
}
