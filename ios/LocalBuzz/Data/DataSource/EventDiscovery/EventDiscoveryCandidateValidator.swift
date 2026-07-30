import Foundation

struct EventCandidateValidationOutcome {
    let candidates: [DiscoveredEventCandidate]
    let rejectedCount: Int
}

/// Turns Gemini's raw, untrusted event extraction output into the validated
/// `DiscoveredEventCandidate` shape the repository's publish/reconcile step
/// ever sees. Mirrors Android's `EventDiscoveryCandidateValidator.kt`
/// (itself a direct port of `BusinessDiscoveryCandidateValidator`'s rule
/// shape, adapted for events) and `candidateValidation.ts`'s factuality
/// table (`GEMINI_EVENT_DISCOVERY.md` §3).
final class EventDiscoveryCandidateValidator {

    func validate(
        rawEvents: [RawExtractedEvent],
        request: EventDiscoverySearchRequest,
        now: Date = Date()
    ) -> EventCandidateValidationOutcome {
        var seen = Set<String>()
        var candidates: [DiscoveredEventCandidate] = []
        var rejectedCount = 0

        for (index, raw) in rawEvents.enumerated() {
            guard Self.isValidUrl(raw.sourceUrl) else {
                rejectedCount += 1
                continue
            }
            guard !raw.sourceName.trimmingCharacters(in: .whitespaces).isEmpty,
                  !raw.title.trimmingCharacters(in: .whitespaces).isEmpty
            else {
                rejectedCount += 1
                continue
            }
            if let endAt = raw.endAt, endAt <= raw.startAt {
                rejectedCount += 1
                continue
            }
            if let latitude = raw.latitude, let longitude = raw.longitude {
                let distance = GeoDistance.haversineDistanceMiles(
                    latitude1: request.destinationGeo.latitude, longitude1: request.destinationGeo.longitude,
                    latitude2: latitude, longitude2: longitude
                )
                guard distance.isFinite, distance <= Self.maxPlausibleDistanceMiles else {
                    rejectedCount += 1
                    continue
                }
            }

            let ticketUrl = raw.ticketUrl.flatMap { Self.isValidUrl($0) ? $0 : nil }
            let category = EventCategory(rawValue: raw.category ?? "")

            let key = Self.dedupeKey(raw)
            guard seen.insert(key).inserted else {
                rejectedCount += 1
                continue
            }

            candidates.append(
                DiscoveredEventCandidate(
                    candidateId: Self.buildCandidateId(index: index, raw: raw),
                    title: raw.title,
                    description: raw.description,
                    category: category,
                    organizerName: raw.organizerName,
                    venueName: raw.venueName,
                    address: raw.address,
                    latitude: raw.latitude,
                    longitude: raw.longitude,
                    startAt: raw.startAt,
                    endAt: raw.endAt,
                    timezone: nil,
                    costType: Self.mapCostType(raw.costType),
                    minimumCost: raw.minimumCost,
                    maximumCost: raw.maximumCost,
                    currency: raw.currency,
                    displayCost: nil,
                    ticketUrl: ticketUrl,
                    sourceUrl: raw.sourceUrl,
                    sourceName: raw.sourceName,
                    sourceRetrievedAt: now,
                    confidence: raw.confidence,
                    verificationStatus: Self.deriveVerificationStatus(raw),
                    familyFriendly: nil,
                    ageRestriction: nil
                )
            )
        }

        let filtered: [DiscoveredEventCandidate]
        if request.categories.isEmpty {
            filtered = candidates
        } else {
            filtered = candidates.filter { $0.category == nil || request.categories.contains($0.category!) }
        }
        rejectedCount += candidates.count - filtered.count

        return EventCandidateValidationOutcome(candidates: Array(filtered.prefix(Self.maxCandidates)), rejectedCount: rejectedCount)
    }

    private static let approvedUrlSchemes: Set<String> = ["http", "https"]
    private static let lowConfidenceThreshold = 0.4
    private static let confirmedConfidenceThreshold = 0.7
    private static let maxPlausibleDistanceMiles = 150.0
    private static let maxCandidates = 50

    private static func isValidUrl(_ raw: String) -> Bool {
        guard !raw.trimmingCharacters(in: .whitespaces).isEmpty,
              let components = URLComponents(string: raw),
              let scheme = components.scheme?.lowercased(),
              approvedUrlSchemes.contains(scheme),
              components.host != nil
        else { return false }
        return true
    }

    private static func normalizeForDedup(_ value: String?) -> String {
        let lowered = (value ?? "").lowercased()
        let normalized = lowered.replacingOccurrences(of: "[^a-z0-9]+", with: " ", options: .regularExpression)
        return normalized.trimmingCharacters(in: .whitespaces)
    }

    private static func dedupeKey(_ raw: RawExtractedEvent) -> String {
        "\(normalizeForDedup(raw.title))|\(normalizeForDedup(raw.venueName))|\(raw.startAt.timeIntervalSince1970)"
    }

    private static func mapCostType(_ value: String?) -> EventDiscoveryCostType? {
        switch value {
        case "free": return .free
        case "fixed": return .fixed
        case "range": return .range
        case "unknown": return .unknown
        default: return nil
        }
    }

    private static func deriveVerificationStatus(_ raw: RawExtractedEvent) -> EventDiscoveryVerificationStatus {
        if raw.confidence < lowConfidenceThreshold { return .lowConfidence }
        let hasCoreFacts = raw.venueName != nil || raw.address != nil
        if raw.confidence >= confirmedConfidenceThreshold && hasCoreFacts { return .sourceConfirmed }
        return .partialInformation
    }

    private static func buildCandidateId(index: Int, raw: RawExtractedEvent) -> String {
        let basis = "\(normalizeForDedup(raw.title)):\(normalizeForDedup(raw.venueName)):\(raw.startAt.timeIntervalSince1970)"
        var hash: Int32 = 0
        for unit in basis.utf16 {
            hash = hash &* 31 &+ Int32(unit)
        }
        let unsignedHash = UInt32(bitPattern: hash)
        return "cand_\(index)_\(String(unsignedHash, radix: 36))"
    }
}
