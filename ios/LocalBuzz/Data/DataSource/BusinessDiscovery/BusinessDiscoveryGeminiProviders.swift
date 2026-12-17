import Foundation

/// Real `GroundedBusinessSearchProvider` — plain REST call to Gemini
/// `generateContent` with Google Search grounding. Port of Android's
/// `GeminiGroundedBusinessSearchProvider.kt`. Never throws: any failure
/// resolves to `nil`.
final class GeminiGroundedBusinessSearchProvider: GroundedBusinessSearchProvider {
    private let session: URLSession
    private let apiKey: String

    init(session: URLSession = .shared, apiKey: String = GeminiAvailability.apiKey) {
        self.session = session
        self.apiKey = apiKey
    }

    var isConfigured: Bool { !apiKey.isEmpty }

    func search(request: BusinessDiscoverySearchRequest) async -> GroundedBusinessSearchResult? {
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

        guard let (data, response) = await executeGeminiRequestWithRetry(urlRequest, session: session, tag: Self.TAG),
              (200...299).contains(response.statusCode)
        else {
            NSLog("[\(Self.TAG)] search: HTTP failure or exhausted retries")
            return nil
        }
        guard let payload = try? JSONDecoder().decode(GeminiGenerateContentResponse.self, from: data),
              let candidate = payload.candidates?.first
        else {
            NSLog("[\(Self.TAG)] search: response decode failed or no candidates")
            return nil
        }
        let groundedText = (candidate.content?.parts ?? [])
            .compactMap { $0.text }
            .joined(separator: "\n")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !groundedText.isEmpty else {
            NSLog("[\(Self.TAG)] search: no text in response")
            return nil
        }
        let sources = (candidate.groundingMetadata?.groundingChunks ?? []).compactMap { chunk -> GroundedSource? in
            guard let uri = chunk.web?.uri else { return nil }
            return GroundedSource(url: uri, title: chunk.web?.title ?? uri)
        }
        guard !sources.isEmpty else {
            NSLog("[\(Self.TAG)] search: no grounding sources")
            return nil
        }
        return GroundedBusinessSearchResult(groundedText: groundedText, sources: sources)
    }

    private static let TAG = "GeminiBusinessSearch"
    private static let model = "gemini-flash-latest"
    private static let endpointBase = "https://generativelanguage.googleapis.com/v1beta/models"

    private static func buildSearchPrompt(_ request: BusinessDiscoverySearchRequest) -> String {
        var filters: [String] = []
        if !request.categories.isEmpty {
            filters.append("Categories of interest: \(request.categories.joined(separator: ", ")).")
        }
        filters.append("Search radius: about \(request.radiusMiles) miles from the destination.")

        var lines: [String] = [
            "Find real, currently operating local COMMERCIAL businesses in or near \"\(request.destinationLabel)\" -- " +
                "the kind a visitor would browse for shopping, dining, or entertainment (restaurants, cafes, retail shops, " +
                "bars/nightlife, salons and other services, gyms, galleries, outdoor outfitters, hotels/lodging, etc.).",
        ]
        lines.append(contentsOf: filters)
        lines.append("Only include businesses you can find on an official business website, a mapping/directory service, or a local chamber of commerce/tourism site.")
        lines.append("Do not include businesses you cannot find a specific source for. Do not guess names, addresses, phone numbers, or websites. Exclude any business you find explicitly marked as permanently closed.")
        lines.append("Exclude anything that isn't ordinary commerce: hospitals, clinics, and other medical/healthcare facilities; government offices and agencies; schools, colleges, and universities; churches and other places of worship; and non-profit or civic organizations.")
        return lines.joined(separator: "\n")
    }
}

private struct RawBusinessIntervalDto: Decodable {
    let opensAt: String
    let closesAt: String
}

private struct RawBusinessDayHoursDto: Decodable {
    let closed: Bool
    let intervals: [RawBusinessIntervalDto]

    private enum CodingKeys: String, CodingKey { case closed, intervals }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        closed = try container.decode(Bool.self, forKey: .closed)
        intervals = try container.decodeIfPresent([RawBusinessIntervalDto].self, forKey: .intervals) ?? []
    }
}

private struct RawBusinessHoursDto: Decodable {
    let weekly: [String: RawBusinessDayHoursDto]
}

/// The permissive wire shape the extraction step is asked to emit.
private struct RawExtractedBusinessDto: Decodable {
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
    let confidence: Double
    let permanentlyClosed: Bool?
    let hours: RawBusinessHoursDto?
}

/// Real `BusinessExtractionProvider` — a second, separate Gemini call (no
/// grounding). Port of Android's `GeminiBusinessExtractionProvider.kt`.
/// Never throws and never invents: a missing key, network failure,
/// malformed JSON, or any item failing the bounds check invalidates the
/// *whole* batch and resolves to an empty list.
final class GeminiBusinessExtractionProvider: BusinessExtractionProvider {
    private let session: URLSession
    private let apiKey: String

    init(session: URLSession = .shared, apiKey: String = GeminiAvailability.apiKey) {
        self.session = session
        self.apiKey = apiKey
    }

    func extract(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest) async -> [RawExtractedBusiness] {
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

        guard let (data, response) = await executeGeminiRequestWithRetry(urlRequest, session: session, tag: Self.TAG),
              (200...299).contains(response.statusCode)
        else {
            NSLog("[\(Self.TAG)] extract: HTTP failure or exhausted retries")
            return []
        }
        guard let payload = try? JSONDecoder().decode(GeminiGenerateContentResponse.self, from: data),
              let rawText = payload.candidates?.first?.content?.parts?.first?.text,
              let rawTextData = rawText.data(using: .utf8)
        else {
            NSLog("[\(Self.TAG)] extract: no text in response")
            return []
        }
        guard let dtos = try? JSONDecoder().decode([RawExtractedBusinessDto].self, from: rawTextData) else {
            NSLog("[\(Self.TAG)] extract: JSON decode failed")
            return []
        }

        var results: [RawExtractedBusiness] = []
        for (index, dto) in dtos.enumerated() {
            guard let business = dto.toDomainOrInvalid() else {
                NSLog("[\(Self.TAG)] extract: item \(index) failed bounds check, dropping whole batch of \(dtos.count)")
                return []
            }
            results.append(business)
        }
        return results
    }

    private static let TAG = "GeminiBusinessExtract"
    private static let model = "gemini-flash-latest"
    private static let endpointBase = "https://generativelanguage.googleapis.com/v1beta/models"
    fileprivate static let maxIntervalsPerDay = 4

    private static let categoryList = DiscoveryBusinessCategories.all.map { "\"\($0)\"" }.joined(separator: ", ")

    private static let extractionJsonInstructions = """
    Respond with strict JSON only: an array of objects, each shaped exactly like:
    {
      "name": string,
      "description": string | null,
      "category": one of [\(categoryList)] | null,
      "address": string | null,
      "latitude": number | null,
      "longitude": number | null,
      "phone": string | null,
      "email": string | null,
      "websiteUrl": string | null,
      "sourceUrl": string (the exact URL this business's facts came from -- required),
      "sourceName": string (the site/publisher name -- required),
      "confidence": number between 0 and 1 (how well-supported every field above is by the source text),
      "permanentlyClosed": boolean | null (true only if the source text says this business is permanently closed),
      "hours": { "weekly": { "<day>": { "closed": boolean, "intervals": [{ "opensAt": "HH:mm", "closesAt": "HH:mm" }] } } } | null
        (24-hour "HH:mm" local time as stated by the source; keys are lowercase weekday names -- monday, tuesday, wednesday, thursday, friday, saturday, sunday;
        only include a day the source text actually states hours for, omit any day it doesn't mention rather than guessing; omit "hours" entirely if the source states no hours at all)
    }
    Only extract facts explicitly present in the provided text. Never invent an address, phone number, coordinate, URL, or hours. If a field isn't stated, use null. If nothing in the text describes a real business, return an empty array.
    """

    private static func buildExtractionPrompt(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest) -> String {
        let sourceList = grounded.sources.map { "- \($0.title): \($0.url)" }.joined(separator: "\n")
        return [
            "Extract a structured list of real local businesses near \"\(request.destinationLabel)\", from the following search result text.",
            "Search result text:",
            grounded.groundedText,
            "Known sources for this text (use the closest matching URL as sourceUrl for each business; never invent a URL not in this list or the text itself):",
            sourceList,
            extractionJsonInstructions,
        ].joined(separator: "\n\n")
    }
}

private extension RawExtractedBusinessDto {
    /// Bounds-checks a decoded DTO the same way Android's `toDomainOrInvalid` does — `nil` invalidates the whole batch.
    func toDomainOrInvalid() -> RawExtractedBusiness? {
        guard !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, name.count <= 200 else { return nil }
        if let description, description.count > 2000 { return nil }
        if let category, !DiscoveryBusinessCategories.all.contains(category) { return nil }
        if let address, address.count > 300 { return nil }
        if let latitude, !(-90.0...90.0).contains(latitude) { return nil }
        if let longitude, !(-180.0...180.0).contains(longitude) { return nil }
        if let phone, phone.count > 50 { return nil }
        if let email, email.count > 200 { return nil }
        if let websiteUrl, websiteUrl.count > 2000 { return nil }
        guard !sourceUrl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, sourceUrl.count <= 2000 else { return nil }
        guard !sourceName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, sourceName.count <= 200 else { return nil }
        guard (0.0...1.0).contains(confidence) else { return nil }

        var validatedHours: DiscoveredBusinessHours?
        if let hours {
            guard let converted = hours.toDomainOrInvalid() else { return nil }
            validatedHours = converted
        }

        return RawExtractedBusiness(
            name: name, description: description, category: category, address: address,
            latitude: latitude, longitude: longitude, phone: phone, email: email, websiteUrl: websiteUrl,
            sourceUrl: sourceUrl, sourceName: sourceName, confidence: confidence,
            permanentlyClosed: permanentlyClosed, hours: validatedHours
        )
    }
}

private extension RawBusinessHoursDto {
    /// `nil` on any malformed piece (empty week, invalid weekday key, interval count/format out of bounds).
    func toDomainOrInvalid() -> DiscoveredBusinessHours? {
        guard !weekly.isEmpty else { return nil }
        var days: [String: DiscoveredBusinessDayHours] = [:]
        for (day, raw) in weekly {
            guard BusinessHours.weekdays.contains(day) else { return nil }
            guard raw.intervals.count <= GeminiBusinessExtractionProvider.maxIntervalsPerDay else { return nil }
            var intervals: [DiscoveredBusinessOpeningInterval] = []
            for interval in raw.intervals {
                guard Self.isValidTime(interval.opensAt), Self.isValidTime(interval.closesAt) else { return nil }
                intervals.append(DiscoveredBusinessOpeningInterval(opensAt: interval.opensAt, closesAt: interval.closesAt))
            }
            days[day] = DiscoveredBusinessDayHours(closed: raw.closed, intervals: intervals)
        }
        return DiscoveredBusinessHours(weekly: days)
    }

    private static func isValidTime(_ value: String) -> Bool {
        value.range(of: "^([01][0-9]|2[0-3]):[0-5][0-9]$", options: .regularExpression) != nil
    }
}
