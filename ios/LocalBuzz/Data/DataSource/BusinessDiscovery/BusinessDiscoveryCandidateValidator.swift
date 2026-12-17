import Foundation

struct BusinessCandidateValidationOutcome {
    let candidates: [DiscoveredBusinessCandidate]
    let rejectedCount: Int
}

/// Turns Gemini's raw, untrusted extraction output into the validated
/// `DiscoveredBusinessCandidate` shape the UI ever sees — pure and
/// dependency-free. Port of Android's `BusinessDiscoveryCandidateValidator.kt`.
final class BusinessDiscoveryCandidateValidator {
    init() {}

    func validate(
        rawBusinesses: [RawExtractedBusiness],
        request: BusinessDiscoverySearchRequest,
        now: Date = Date()
    ) -> BusinessCandidateValidationOutcome {
        var seen = Set<String>()
        var candidates: [DiscoveredBusinessCandidate] = []
        var rejectedCount = 0

        for (index, raw) in rawBusinesses.enumerated() {
            if raw.sourceUrl.trimmingCharacters(in: .whitespaces).isEmpty || !Self.isValidUrl(raw.sourceUrl) {
                rejectedCount += 1
                continue
            }
            if raw.sourceName.trimmingCharacters(in: .whitespaces).isEmpty {
                rejectedCount += 1
                continue
            }
            if raw.name.trimmingCharacters(in: .whitespaces).isEmpty {
                rejectedCount += 1
                continue
            }
            if raw.permanentlyClosed == true {
                rejectedCount += 1
                continue
            }
            if let latitude = raw.latitude, let longitude = raw.longitude {
                let destination = request.destinationGeo
                let distance = GeoDistance.haversineDistanceMiles(
                    latitude1: destination.latitude, longitude1: destination.longitude,
                    latitude2: latitude, longitude2: longitude
                )
                if !distance.isFinite || distance > Self.maxPlausibleDistanceMiles {
                    rejectedCount += 1
                    continue
                }
            }
            let websiteUrl = raw.websiteUrl.flatMap { Self.isValidUrl($0) ? $0 : nil }

            let key = Self.dedupeKey(raw)
            if !seen.insert(key).inserted {
                rejectedCount += 1
                continue
            }

            candidates.append(DiscoveredBusinessCandidate(
                candidateId: Self.buildCandidateId(index: index, raw: raw),
                name: raw.name,
                description: raw.description,
                category: raw.category,
                address: raw.address,
                latitude: raw.latitude,
                longitude: raw.longitude,
                phone: raw.phone,
                email: raw.email,
                websiteUrl: websiteUrl,
                sourceUrl: raw.sourceUrl,
                sourceName: raw.sourceName,
                sourceRetrievedAt: now,
                confidence: raw.confidence,
                verificationStatus: Self.deriveVerificationStatus(raw),
                hours: raw.hours
            ))
        }

        // Optional category filter the model isn't trusted to have already applied perfectly -- re-checked here.
        let filtered: [DiscoveredBusinessCandidate]
        if request.categories.isEmpty {
            filtered = candidates
        } else {
            filtered = candidates.filter { $0.category == nil || request.categories.contains($0.category ?? "") }
        }
        rejectedCount += candidates.count - filtered.count

        return BusinessCandidateValidationOutcome(candidates: Array(filtered.prefix(Self.maxCandidates)), rejectedCount: rejectedCount)
    }

    private static let approvedUrlSchemes: Set<String> = ["http", "https"]
    private static let lowConfidenceThreshold = 0.4
    private static let confirmedConfidenceThreshold = 0.7
    private static let maxPlausibleDistanceMiles = 150.0
    private static let maxCandidates = 50

    static func isValidUrl(_ raw: String) -> Bool {
        guard !raw.trimmingCharacters(in: .whitespaces).isEmpty,
              let components = URLComponents(string: raw),
              let scheme = components.scheme?.lowercased(),
              approvedUrlSchemes.contains(scheme),
              components.host != nil
        else { return false }
        return true
    }

    static func normalizeForDedup(_ value: String?) -> String {
        let lowered = (value ?? "").lowercased()
        let normalized = lowered.replacingOccurrences(of: "[^a-z0-9]+", with: " ", options: .regularExpression)
        return normalized.trimmingCharacters(in: .whitespaces)
    }

    private static func dedupeKey(_ raw: RawExtractedBusiness) -> String {
        "\(normalizeForDedup(raw.name))|\(normalizeForDedup(raw.address))"
    }

    private static func deriveVerificationStatus(_ raw: RawExtractedBusiness) -> BusinessDiscoveryVerificationStatus {
        if raw.confidence < lowConfidenceThreshold { return .lowConfidence }
        let hasCoreFacts = raw.address != nil || (raw.latitude != nil && raw.longitude != nil)
        if raw.confidence >= confirmedConfidenceThreshold && hasCoreFacts { return .sourceConfirmed }
        return .partialInformation
    }

    /// A short, stable-within-one-response id -- never a database key. Same rolling-hash shape as Android (32-bit unsigned, base 36).
    private static func buildCandidateId(index: Int, raw: RawExtractedBusiness) -> String {
        let basis = "\(normalizeForDedup(raw.name)):\(normalizeForDedup(raw.address))"
        var hash: Int32 = 0
        for scalar in basis.utf16 {
            hash = hash &* 31 &+ Int32(scalar)
        }
        return "cand_\(index)_\(String(UInt32(bitPattern: hash), radix: 36))"
    }
}
