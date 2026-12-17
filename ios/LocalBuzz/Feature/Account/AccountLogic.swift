import Foundation

/// Pure account logic — unit-tested in `Chunk14AccountTests`.

/// Mirrors Android's `PlanBadge`.
enum PlanBadge: Equatable {
    case free, pro, billingIssue, unknown

    /// Legacy thin-status mapping (no billing-issue detail) — superseded by
    /// `from(state:)` now that Chunk 12 exists; kept for callers/tests.
    /// Mirrors Android's `RevenueCatEntitlementState.toPlanBadge()`.
    static func from(state: RevenueCatEntitlementState) -> PlanBadge {
        switch state {
        case .pro: return .pro
        case .billingIssue: return .billingIssue
        case .free, .expired: return .free
        default: return .unknown
        }
    }

    static func from(_ status: EntitlementStatus) -> PlanBadge {
        if status.isProActive { return .pro }
        return status.configurationState == .configured ? .free : .unknown
    }

    var label: String {
        switch self {
        case .pro: return "LocalBuzz Pro"
        case .billingIssue: return "LocalBuzz Pro — billing issue"
        case .free: return "Free plan"
        case .unknown: return ""
        }
    }
}

enum AccountLogic {
    static let defaultDisplayName = "LocalBuzz member"

    static func displayName(_ raw: String?) -> String {
        let trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return trimmed.isEmpty ? defaultDisplayName : trimmed
    }

    // MARK: Edit profile

    static let maxCustomGenderLength = 40

    static func displayNameError(_ name: String) -> String? {
        name.count > PublicProfile.maxDisplayNameLength ? "Keep it under 60 characters." : nil
    }

    static func bioError(_ bio: String) -> String? {
        bio.count > PublicProfile.maxBioLength ? "Keep it under 280 characters." : nil
    }

    static func canSaveProfile(isSaving: Bool, displayName: String, bio: String) -> Bool {
        !isSaving
            && !displayName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && displayNameError(displayName) == nil
            && bioError(bio) == nil
    }

    /// Known option by id, else `.custom` carrying the raw string.
    static func parseGender(_ raw: String?) -> (option: GenderOption?, custom: String) {
        guard let raw, !raw.isEmpty else { return (nil, "") }
        if let known = GenderOption.fromId(raw), known != .custom { return (known, "") }
        return (.custom, raw == GenderOption.custom.rawValue ? "" : raw)
    }

    /// Value persisted: custom text for CUSTOM, nil for none, else the id.
    static func genderToStore(option: GenderOption?, custom: String) -> String? {
        guard let option else { return nil }
        if option == .custom {
            let trimmed = custom.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? nil : trimmed
        }
        return option.rawValue
    }

    static func isoDate(_ date: Date, calendar: Calendar = Calendar(identifier: .gregorian)) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }

    static func parseIsoDate(_ iso: String, calendar: Calendar = Calendar(identifier: .gregorian)) -> Date? {
        let parts = iso.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
    }

    // MARK: Interests

    static func toggled(_ selection: Set<String>, id: String) -> Set<String> {
        var next = selection
        if next.contains(id) { next.remove(id) } else { next.insert(id) }
        return next
    }

    static var allInterestIds: Set<String> { Set(InterestCategory.allCases.map(\.rawValue)) }

    // MARK: Location settings

    static func clampRadius(_ miles: Int) -> Int {
        min(max(miles, PrivateProfile.minSearchRadiusMiles), PrivateProfile.maxSearchRadiusMiles)
    }

    static func appendRecent(_ label: String, to existing: [String]) -> [String] {
        var seen = Set<String>()
        let merged = ([label] + existing).filter { seen.insert($0).inserted }
        return Array(merged.prefix(PrivateProfile.maxRecentLocations))
    }
}
