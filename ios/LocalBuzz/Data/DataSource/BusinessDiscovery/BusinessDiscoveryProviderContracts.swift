import Foundation

/// Mirrors Android's `BusinessDiscoveryProviderContracts.kt`. `GroundedSource`
/// and the Gemini wire DTOs are shared with event discovery
/// (`GeminiApiModels.swift`, which Chunk 10 flagged for exactly this reuse).

/// `groundedText` is the *only* input the extraction step may read facts from.
struct GroundedBusinessSearchResult {
    let groundedText: String
    let sources: [GroundedSource]
}

/// The permissive shape Gemini's structured-extraction step emits. Nothing
/// here is trusted — `BusinessDiscoveryCandidateValidator` is the backstop.
struct RawExtractedBusiness {
    let name: String
    let description: String?
    let category: String?
    let address: String?
    let latitude: Double?
    let longitude: Double?
    let phone: String?
    let email: String?
    let websiteUrl: String?
    let sourceUrl: String
    let sourceName: String
    /// 0.0-1.0.
    let confidence: Double
    let permanentlyClosed: Bool?
    var hours: DiscoveredBusinessHours?
}

protocol GroundedBusinessSearchProvider {
    /// `false` when no Gemini key is configured, so the repository can return `.serviceNotConfigured` before spending a quota unit.
    var isConfigured: Bool { get }
    func search(request: BusinessDiscoverySearchRequest) async -> GroundedBusinessSearchResult?
}

protocol BusinessExtractionProvider {
    func extract(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest) async -> [RawExtractedBusiness]
}
