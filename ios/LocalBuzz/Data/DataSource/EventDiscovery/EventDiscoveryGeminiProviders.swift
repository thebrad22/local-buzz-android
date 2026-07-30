import Foundation

/// Kotlin-mirrored provider architecture (`GroundedEventSearchProvider`/
/// `EventExtractionProvider`) — calls Gemini directly from the client
/// instead of the never-deployed `discoverExternalEvents` Cloud Function
/// (same reasoning as Android's `ExternalEventDiscoveryRepositoryImpl` doc
/// comment: this project stays on the free Firebase Spark plan, which
/// cannot host any Cloud Function). Mirrors Android's
/// `EventDiscoveryProviderContracts.kt` + `GeminiGroundedEventSearchProvider.kt`
/// + `GeminiEventExtractionProvider.kt`.

/// `groundedText` is the *only* input the extraction step may read facts from — never the model's own untethered knowledge.
struct GroundedEventSearchResult {
    let groundedText: String
    let sources: [GroundedSource]
}

/// The permissive shape Gemini's structured-extraction step emits for events. Nothing here is trusted — `EventDiscoveryCandidateValidator` is the actual factuality backstop.
struct RawExtractedEvent {
    let title: String
    let description: String?
    let category: String?
    let organizerName: String?
    let venueName: String?
    let address: String?
    let latitude: Double?
    let longitude: Double?
    let startAt: Date
    let endAt: Date?
    let costType: String?
    let minimumCost: Double?
    let maximumCost: Double?
    let currency: String?
    let ticketUrl: String?
    let sourceUrl: String
    let sourceName: String
    /// 0.0-1.0.
    let confidence: Double
}

protocol GroundedEventSearchProvider {
    /// `false` when no Gemini key is configured -- lets the repository return `.serviceNotConfigured` before spending a quota unit.
    var isConfigured: Bool { get }
    func search(request: EventDiscoverySearchRequest) async -> GroundedEventSearchResult?
}

protocol EventExtractionProvider {
    func extract(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest) async -> [RawExtractedEvent]
}

/// Real `GroundedEventSearchProvider` — never throws: any failure resolves to `nil`.
final class GeminiGroundedEventSearchProvider: GroundedEventSearchProvider {
    private let session: URLSession
    private let apiKey: String

    init(session: URLSession = .shared, apiKey: String = GeminiAvailability.apiKey) {
        self.session = session
        self.apiKey = apiKey
    }

    var isConfigured: Bool { !apiKey.isEmpty }

    func search(request: EventDiscoverySearchRequest) async -> GroundedEventSearchResult? {
        guard !apiKey.isEmpty else { return nil }
        guard let url = URL(string: "\(Self.endpointBase)/\(Self.model):generateContent?key=\(apiKey)") else { return nil }

        let body = GeminiGenerateContentRequest(
            contents: [GeminiContent(parts: [GeminiPart(text: Self.buildSearchPrompt(request))])],
            tools: [GeminiTool()],
            generationConfig: GeminiGenerationConfig(temperature: 0.0)
        )
        guard let bodyData = try? JSONEncoder().encode(body) else { return nil }

        var urlRequest = URLRequest(url: url)
        urlRequest.httpMethod = "POST"
        urlRequest.setValue("application/json", forHTTPHeaderField: "Content-Type")
        urlRequest.httpBody = bodyData

        guard let (data, response) = await executeGeminiRequestWithRetry(urlRequest, session: session, tag: TAG),
              (200...299).contains(response.statusCode)
        else {
            NSLog("[\(TAG)] search: HTTP failure or exhausted retries")
            return nil
        }
        guard let payload = try? JSONDecoder().decode(GeminiGenerateContentResponse.self, from: data) else {
            NSLog("[\(TAG)] search: response decode failed")
            return nil
        }
        guard let candidate = payload.candidates?.first else {
            NSLog("[\(TAG)] search: no candidates in response")
            return nil
        }
        let groundedText = (candidate.content?.parts ?? [])
            .compactMap { $0.text }
            .joined(separator: "\n")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !groundedText.isEmpty else {
            NSLog("[\(TAG)] search: no text in response")
            return nil
        }
        let sources = (candidate.groundingMetadata?.groundingChunks ?? []).compactMap { chunk -> GroundedSource? in
            guard let uri = chunk.web?.uri else { return nil }
            return GroundedSource(url: uri, title: chunk.web?.title ?? uri)
        }
        guard !sources.isEmpty else {
            NSLog("[\(TAG)] search: no grounding sources")
            return nil
        }

        return GroundedEventSearchResult(groundedText: groundedText, sources: sources)
    }

    private static let TAG = "GeminiEventSearch"
    private static let model = "gemini-flash-latest"
    private static let endpointBase = "https://generativelanguage.googleapis.com/v1beta/models"

    private static func buildSearchPrompt(_ request: EventDiscoverySearchRequest) -> String {
        var filters: [String] = []
        if !request.categories.isEmpty {
            filters.append("Categories of interest: \(request.categories.map { $0.rawValue }.joined(separator: ", ")).")
        }
        filters.append("Search radius: about \(request.radiusMiles) miles from the destination.")
        if request.freeOnly { filters.append("Only include free events.") }
        if request.familyFriendly { filters.append("Only include family-friendly events.") }

        var lines: [String] = [
            "Find real, currently scheduled local events happening in or near \"\(request.destinationLabel)\" " +
                "between \(request.startDate.isoString) and \(request.endDate.isoString) -- concerts, festivals, " +
                "markets, community gatherings, sports, arts/culture, and similar public events.",
        ]
        lines.append(contentsOf: filters)
        lines.append("Only include events you can find on an official event page, venue website, ticketing site, or local event calendar/tourism site.")
        lines.append("Do not include events you cannot find a specific source for. Do not guess dates, times, venues, or prices. Exclude any event explicitly marked as cancelled or postponed.")
        lines.append("Exclude private/invite-only gatherings and anything that isn't open to the public.")
        return lines.joined(separator: "\n")
    }
}

/// The permissive wire shape Gemini's structured-extraction step is asked
/// to emit — decoded permissively (`try?`), then bounds-checked field by
/// field in `toDomainOrInvalid()`.
private struct RawExtractedEventDto: Decodable {
    let title: String
    let description: String?
    let category: String?
    let organizerName: String?
    let venueName: String?
    let address: String?
    let latitude: Double?
    let longitude: Double?
    /// ISO-8601 instant with offset, e.g. `2026-08-15T19:00:00-06:00`.
    let startAt: String
    let endAt: String?
    let costType: String?
    let minimumCost: Double?
    let maximumCost: Double?
    let currency: String?
    let ticketUrl: String?
    let sourceUrl: String
    let sourceName: String
    let confidence: Double
}

/// Real `EventExtractionProvider` — a second Gemini call (no grounding)
/// that turns the grounded search text into strict JSON. Never throws and
/// never invents: any single malformed item (including an unparseable
/// `startAt`) invalidates the whole batch, matching business discovery's
/// all-or-nothing extraction behavior on Android.
final class GeminiEventExtractionProvider: EventExtractionProvider {
    private let session: URLSession
    private let apiKey: String

    init(session: URLSession = .shared, apiKey: String = GeminiAvailability.apiKey) {
        self.session = session
        self.apiKey = apiKey
    }

    func extract(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest) async -> [RawExtractedEvent] {
        guard !apiKey.isEmpty else { return [] }
        guard let url = URL(string: "\(Self.endpointBase)/\(Self.model):generateContent?key=\(apiKey)") else { return [] }

        let body = GeminiGenerateContentRequest(
            contents: [GeminiContent(parts: [GeminiPart(text: Self.buildExtractionPrompt(grounded: grounded, request: request))])],
            generationConfig: GeminiGenerationConfig(temperature: 0.0, responseMimeType: "application/json")
        )
        guard let bodyData = try? JSONEncoder().encode(body) else { return [] }

        var urlRequest = URLRequest(url: url)
        urlRequest.httpMethod = "POST"
        urlRequest.setValue("application/json", forHTTPHeaderField: "Content-Type")
        urlRequest.httpBody = bodyData

        guard let (data, response) = await executeGeminiRequestWithRetry(urlRequest, session: session, tag: TAG),
              (200...299).contains(response.statusCode)
        else {
            NSLog("[\(TAG)] extract: HTTP failure or exhausted retries")
            return []
        }
        guard let payload = try? JSONDecoder().decode(GeminiGenerateContentResponse.self, from: data),
              let rawText = payload.candidates?.first?.content?.parts?.first?.text,
              let rawTextData = rawText.data(using: .utf8)
        else {
            NSLog("[\(TAG)] extract: no text in response")
            return []
        }
        guard let dtos = try? JSONDecoder().decode([RawExtractedEventDto].self, from: rawTextData) else {
            NSLog("[\(TAG)] extract: JSON decode failed")
            return []
        }

        var results: [RawExtractedEvent] = []
        for (index, dto) in dtos.enumerated() {
            guard let event = dto.toDomainOrInvalid() else {
                NSLog("[\(TAG)] extract: item \(index) failed parse/bounds check, dropping whole batch of \(dtos.count)")
                return []
            }
            results.append(event)
        }
        return results
    }

    private static let TAG = "GeminiEventExtract"
    private static let model = "gemini-flash-latest"
    private static let endpointBase = "https://generativelanguage.googleapis.com/v1beta/models"

    private static let extractionJsonInstructions = """
    Respond with strict JSON only: an array of objects, each shaped exactly like:
    {
      "title": string,
      "description": string | null,
      "category": one of ["food","live_music","nightlife","sports","family","outdoors","arts_culture","shopping","community","festival","wellness","travel","other"] | null,
      "organizerName": string | null,
      "venueName": string | null,
      "address": string | null,
      "latitude": number | null,
      "longitude": number | null,
      "startAt": string (ISO-8601 instant with timezone offset, e.g. "2026-08-15T19:00:00-06:00" -- required),
      "endAt": string | null (same ISO-8601 format),
      "costType": one of ["free","fixed","range","unknown"] | null,
      "minimumCost": number | null,
      "maximumCost": number | null,
      "currency": string | null,
      "ticketUrl": string | null,
      "sourceUrl": string (the exact URL this event's facts came from -- required),
      "sourceName": string (the site/publisher name -- required),
      "confidence": number between 0 and 1 (how well-supported every field above is by the source text)
    }
    Only extract facts explicitly present in the provided text. Never invent a date, time, venue, or URL. If a field isn't stated, use null. If nothing in the text describes a real, dated event, return an empty array.
    """

    private static func buildExtractionPrompt(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest) -> String {
        let sourceList = grounded.sources.map { "- \($0.title): \($0.url)" }.joined(separator: "\n")
        return [
            "Extract a structured list of real, dated local events near \"\(request.destinationLabel)\", from the following search result text.",
            "Search result text:",
            grounded.groundedText,
            "Known sources for this text (use the closest matching URL as sourceUrl for each event; never invent a URL not in this list or the text itself):",
            sourceList,
            extractionJsonInstructions,
        ].joined(separator: "\n\n")
    }

    /// Parses a Gemini-emitted ISO-8601 instant, with or without fractional seconds.
    fileprivate static func parseISO8601(_ value: String) -> Date? {
        let withoutFraction = ISO8601DateFormatter()
        withoutFraction.formatOptions = [.withInternetDateTime]
        if let date = withoutFraction.date(from: value) { return date }
        let withFraction = ISO8601DateFormatter()
        withFraction.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return withFraction.date(from: value)
    }
}

/// Bounds-checks and parses a decoded DTO -- `nil` if any field is out of range or `startAt`/`endAt` fail to parse, invalidating the whole batch (see class doc).
private extension RawExtractedEventDto {
    func toDomainOrInvalid() -> RawExtractedEvent? {
        let trimmedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedTitle.isEmpty, title.count <= 150 else { return nil }
        if let description, description.count > 2000 { return nil }
        if let latitude, !(-90.0...90.0).contains(latitude) { return nil }
        if let longitude, !(-180.0...180.0).contains(longitude) { return nil }
        let trimmedSourceUrl = sourceUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedSourceUrl.isEmpty, sourceUrl.count <= 2000 else { return nil }
        let trimmedSourceName = sourceName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedSourceName.isEmpty, sourceName.count <= 200 else { return nil }
        guard (0.0...1.0).contains(confidence) else { return nil }
        guard let parsedStartAt = GeminiEventExtractionProvider.parseISO8601(startAt) else { return nil }
        var parsedEndAt: Date?
        if let endAt {
            guard let parsed = GeminiEventExtractionProvider.parseISO8601(endAt) else { return nil }
            parsedEndAt = parsed
        }
        if let parsedEndAt, parsedEndAt <= parsedStartAt { return nil }

        return RawExtractedEvent(
            title: title,
            description: description,
            category: category,
            organizerName: organizerName,
            venueName: venueName,
            address: address,
            latitude: latitude,
            longitude: longitude,
            startAt: parsedStartAt,
            endAt: parsedEndAt,
            costType: costType,
            minimumCost: minimumCost,
            maximumCost: maximumCost,
            currency: currency,
            ticketUrl: ticketUrl,
            sourceUrl: sourceUrl,
            sourceName: sourceName,
            confidence: confidence
        )
    }
}
