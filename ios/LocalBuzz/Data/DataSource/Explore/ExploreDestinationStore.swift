import Foundation

/// Explore's own "which city am I browsing" state — deliberately a
/// **separate** store from Home's active location and from the user's
/// onboarding-set default (`PrivateProfile.homeGeo` etc). Browsing another
/// city in Explore never overwrites either of those unless the user
/// explicitly confirms "Set as Default". Mirrors Android's
/// `data.datasource.explore.ExploreDestinationStore`, backed by
/// `UserDefaults` instead of Jetpack DataStore (no direct SwiftPM
/// equivalent needed at this scale — matches this codebase's existing
/// `UserDefaults`-for-local-only-state convention).
protocol ExploreDestinationStore {
    func loadActiveDestination() async -> LocationSelection?
    func saveActiveDestination(_ selection: LocationSelection) async
    func clearActiveDestination() async
    func loadRecentDestinations() async -> [LocationSelection]
    func addRecentDestination(_ selection: LocationSelection) async
}

private struct ExploreLocationSelectionDto: Codable {
    var label: String
    var latitude: Double?
    var longitude: Double?
    var geohash: String?
    var city: String?
    var state: String?
    var country: String?
    var postalCode: String?
    var timezone: String?
    var source: String
    var accuracyCategory: String
}

private struct ExploreDestinationDraftDto: Codable {
    var activeDestination: ExploreLocationSelectionDto?
    var recentDestinations: [ExploreLocationSelectionDto] = []
}

final class UserDefaultsExploreDestinationStore: ExploreDestinationStore {
    private static let draftKey = "explore_destination_draft"
    private static let maxRecentDestinations = 5

    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func loadActiveDestination() async -> LocationSelection? {
        readDraft().activeDestination?.toDomain()
    }

    func saveActiveDestination(_ selection: LocationSelection) async {
        writeDraft { draft in draft.activeDestination = selection.toDto() }
    }

    func clearActiveDestination() async {
        writeDraft { draft in draft.activeDestination = nil }
    }

    func loadRecentDestinations() async -> [LocationSelection] {
        readDraft().recentDestinations.map { $0.toDomain() }
    }

    func addRecentDestination(_ selection: LocationSelection) async {
        writeDraft { draft in
            let deduped = draft.recentDestinations.filter { $0.label != selection.label }
            draft.recentDestinations = Array(([selection.toDto()] + deduped).prefix(Self.maxRecentDestinations))
        }
    }

    private func readDraft() -> ExploreDestinationDraftDto {
        guard let data = defaults.data(forKey: Self.draftKey),
              let draft = try? JSONDecoder().decode(ExploreDestinationDraftDto.self, from: data) else {
            return ExploreDestinationDraftDto()
        }
        return draft
    }

    private func writeDraft(_ transform: (inout ExploreDestinationDraftDto) -> Void) {
        var draft = readDraft()
        transform(&draft)
        if let data = try? JSONEncoder().encode(draft) {
            defaults.set(data, forKey: Self.draftKey)
        }
    }
}

private extension LocationSelection {
    func toDto() -> ExploreLocationSelectionDto {
        ExploreLocationSelectionDto(
            label: label, latitude: geo?.latitude, longitude: geo?.longitude, geohash: geohash,
            city: city, state: state, country: country, postalCode: postalCode, timezone: timezone,
            source: source.rawValueName, accuracyCategory: accuracyCategory.rawValueName
        )
    }
}

private extension ExploreLocationSelectionDto {
    func toDomain() -> LocationSelection {
        let resolvedGeo = (latitude != nil && longitude != nil) ? GeoLocation(latitude: latitude!, longitude: longitude!) : nil
        return LocationSelection(
            label: label, geo: resolvedGeo, geohash: geohash, city: city, state: state, country: country,
            postalCode: postalCode, timezone: timezone,
            source: LocationSource.fromRawValueName(source), accuracyCategory: LocationAccuracyCategory.fromRawValueName(accuracyCategory)
        )
    }
}

// `LocationSource`/`LocationAccuracyCategory` (Chunk 3a) are plain Swift
// enums with no `RawRepresentable` conformance — these string bridges are
// added here (not in Chunk 3a's file) since this is the first chunk that
// needs to persist them.
extension LocationSource {
    var rawValueName: String {
        switch self {
        case .device: return "DEVICE"
        case .geocoder: return "GEOCODER"
        case .manual: return "MANUAL"
        case .deferred: return "DEFERRED"
        }
    }

    static func fromRawValueName(_ value: String) -> LocationSource {
        switch value {
        case "DEVICE": return .device
        case "GEOCODER": return .geocoder
        case "DEFERRED": return .deferred
        default: return .manual
        }
    }
}

extension LocationAccuracyCategory {
    var rawValueName: String {
        switch self {
        case .approximate: return "APPROXIMATE"
        case .precise: return "PRECISE"
        case .cityLevel: return "CITY_LEVEL"
        case .unknown: return "UNKNOWN"
        }
    }

    static func fromRawValueName(_ value: String) -> LocationAccuracyCategory {
        switch value {
        case "APPROXIMATE": return .approximate
        case "PRECISE": return .precise
        case "CITY_LEVEL": return .cityLevel
        default: return .unknown
        }
    }
}
