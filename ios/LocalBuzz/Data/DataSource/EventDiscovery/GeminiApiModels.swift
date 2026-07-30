import Foundation

/// Wire shapes for the plain Gemini Developer API REST endpoint
/// (`generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`),
/// shared by `GeminiGroundedEventSearchProvider` (with `tools`/grounding) and
/// `GeminiEventExtractionProvider` (pure JSON-out, no grounding) — mirrors
/// Android's `GeminiApiModels.kt` field-for-field.
///
/// New, reusable infrastructure on iOS: this chunk (Chunk 10, Gemini event
/// discovery) is the first iOS chunk to call Gemini directly from the
/// client, so there is no pre-existing `businessdiscovery/gemini` package to
/// share this with the way Android does (Android happened to ship business
/// discovery first; this port ships event discovery first — the reuse
/// direction is inverted, not the design). A future iOS business-discovery
/// chunk should reuse this file's DTOs/`executeWithRetry`/`GeminiAvailability`
/// rather than duplicating them.

struct GeminiPart: Codable {
    let text: String
}

struct GeminiContent: Codable {
    let parts: [GeminiPart]
}

/// Serializes to exactly `{"google_search": {}}` — the built-in grounding tool, no parameters.
struct GeminiGoogleSearchTool: Codable {}

struct GeminiTool: Codable {
    let googleSearch: GeminiGoogleSearchTool

    enum CodingKeys: String, CodingKey {
        case googleSearch = "google_search"
    }

    init() {
        googleSearch = GeminiGoogleSearchTool()
    }
}

struct GeminiGenerationConfig: Codable {
    var temperature: Double = 0.0
    var responseMimeType: String?
}

struct GeminiGenerateContentRequest: Codable {
    let contents: [GeminiContent]
    var tools: [GeminiTool]?
    let generationConfig: GeminiGenerationConfig
}

struct GeminiResponsePart: Codable {
    let text: String?
}

struct GeminiResponseContent: Codable {
    let parts: [GeminiResponsePart]?
}

struct GeminiWebChunk: Codable {
    let uri: String?
    let title: String?
}

struct GeminiGroundingChunk: Codable {
    let web: GeminiWebChunk?
}

struct GeminiGroundingMetadata: Codable {
    let groundingChunks: [GeminiGroundingChunk]?
}

struct GeminiCandidate: Codable {
    let content: GeminiResponseContent?
    let groundingMetadata: GeminiGroundingMetadata?
}

struct GeminiGenerateContentResponse: Codable {
    let candidates: [GeminiCandidate]?
}

struct GroundedSource: Equatable {
    let url: String
    let title: String
}

/// Runtime check for whether a Gemini API key is configured — same
/// "empty string, never a placeholder" convention as Android's
/// `BuildConfig.GEMINI_API_KEY` (`local.properties`-sourced, defined in
/// `SECRETS.md`). iOS has no Gradle-style build-time secret injection, so
/// this reads an Info.plist entry instead, the same pattern
/// `MapsAvailability` already established for the Google Maps key. Not
/// wired up in this environment (no `local.properties`/`Info.plist` entry
/// exists yet) — same known gap `MapsAvailability`'s doc comment flags for
/// Google Maps, not something this chunk can resolve on its own.
enum GeminiAvailability {
    private static let infoPlistKey = "GeminiAPIKey"

    static var apiKey: String {
        guard let key = Bundle.main.object(forInfoDictionaryKey: infoPlistKey) as? String else { return "" }
        return key.trimmingCharacters(in: .whitespaces)
    }

    static var isConfigured: Bool { !apiKey.isEmpty }
}

/// Runs `request` via `session`, retrying once on a network error or a
/// `429`/`5xx` response — mirrors Android's `executeWithRetry`. Never
/// throws: any failure (including an exhausted retry) resolves to `nil`,
/// same as every Gemini provider's own "never fabricate, degrade to no
/// result" contract.
func executeGeminiRequestWithRetry(
    _ request: URLRequest,
    session: URLSession,
    tag: String,
    maxAttempts: Int = 2
) async -> (data: Data, response: HTTPURLResponse)? {
    var attempt = 0
    while attempt < maxAttempts {
        do {
            let (data, response) = try await session.data(for: request)
            guard let httpResponse = response as? HTTPURLResponse else { return nil }
            let retryableStatus = httpResponse.statusCode == 429 || (500...599).contains(httpResponse.statusCode)
            if !retryableStatus || attempt == maxAttempts - 1 {
                return (data, httpResponse)
            }
        } catch {
            if attempt == maxAttempts - 1 {
                NSLog("[\(tag)] executeGeminiRequestWithRetry: exhausted attempts — \(error)")
                return nil
            }
        }
        attempt += 1
        try? await Task.sleep(nanoseconds: 500_000_000)
    }
    return nil
}
