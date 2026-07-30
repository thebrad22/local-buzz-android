import Foundation

/// Local-only Home preferences Firestore doesn't appropriately cache: the
/// active *discovery* location (distinct from the onboarding-set default
/// home location in `PrivateProfile` — see `HOME_FEED.md`'s
/// default-vs-active-location section), recent location picks (capped at 5,
/// `APP_SPEC.md`), the selected category chip, and the last successful
/// refresh timestamp. Mirrors Android's `data.local.HomeLocationStore`,
/// backed by `UserDefaults` instead of Jetpack DataStore — this codebase's
/// established local-only-state convention (see `ExploreDestinationStore`'s
/// doc comment).
protocol HomeLocationStore {
    func loadActiveLocation() async -> LocationSelection?
    func saveActiveLocation(_ selection: LocationSelection) async
    func clearActiveLocation() async

    func loadActiveRadiusMiles() async -> Int?
    func saveActiveRadiusMiles(_ radiusMiles: Int) async

    func loadRecentLocations() async -> [LocationSelection]
    func addRecentLocation(_ selection: LocationSelection) async

    func loadSelectedCategoryChipId() async -> String?
    func saveSelectedCategoryChipId(_ chipId: String) async

    func loadLastSuccessfulRefreshEpochSeconds() async -> Double?
    func saveLastSuccessfulRefreshEpochSeconds(_ epochSeconds: Double) async
}

private struct HomeLocationSelectionDto: Codable {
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

private struct HomeLocationDraftDto: Codable {
    var activeLocation: HomeLocationSelectionDto?
    var activeRadiusMiles: Int?
    var recentLocations: [HomeLocationSelectionDto] = []
    var selectedCategoryChipId: String?
    var lastSuccessfulRefreshEpochSeconds: Double?
}

final class UserDefaultsHomeLocationStore: HomeLocationStore {
    private static let draftKey = "home_location_draft"
    private static let maxRecentLocations = 5

    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func loadActiveLocation() async -> LocationSelection? {
        readDraft().activeLocation?.toDomain()
    }

    func saveActiveLocation(_ selection: LocationSelection) async {
        writeDraft { draft in draft.activeLocation = selection.toHomeDto() }
    }

    func clearActiveLocation() async {
        writeDraft { draft in draft.activeLocation = nil }
    }

    func loadActiveRadiusMiles() async -> Int? {
        readDraft().activeRadiusMiles
    }

    func saveActiveRadiusMiles(_ radiusMiles: Int) async {
        writeDraft { draft in draft.activeRadiusMiles = radiusMiles }
    }

    func loadRecentLocations() async -> [LocationSelection] {
        readDraft().recentLocations.map { $0.toDomain() }
    }

    func addRecentLocation(_ selection: LocationSelection) async {
        writeDraft { draft in
            let deduped = draft.recentLocations.filter { $0.label != selection.label }
            draft.recentLocations = Array(([selection.toHomeDto()] + deduped).prefix(Self.maxRecentLocations))
        }
    }

    func loadSelectedCategoryChipId() async -> String? {
        readDraft().selectedCategoryChipId
    }

    func saveSelectedCategoryChipId(_ chipId: String) async {
        writeDraft { draft in draft.selectedCategoryChipId = chipId }
    }

    func loadLastSuccessfulRefreshEpochSeconds() async -> Double? {
        readDraft().lastSuccessfulRefreshEpochSeconds
    }

    func saveLastSuccessfulRefreshEpochSeconds(_ epochSeconds: Double) async {
        writeDraft { draft in draft.lastSuccessfulRefreshEpochSeconds = epochSeconds }
    }

    private func readDraft() -> HomeLocationDraftDto {
        guard let data = defaults.data(forKey: Self.draftKey),
              let draft = try? JSONDecoder().decode(HomeLocationDraftDto.self, from: data) else {
            return HomeLocationDraftDto()
        }
        return draft
    }

    private func writeDraft(_ transform: (inout HomeLocationDraftDto) -> Void) {
        var draft = readDraft()
        transform(&draft)
        if let data = try? JSONEncoder().encode(draft) {
            defaults.set(data, forKey: Self.draftKey)
        }
    }
}

private extension LocationSelection {
    func toHomeDto() -> HomeLocationSelectionDto {
        HomeLocationSelectionDto(
            label: label, latitude: geo?.latitude, longitude: geo?.longitude, geohash: geohash,
            city: city, state: state, country: country, postalCode: postalCode, timezone: timezone,
            source: source.rawValueName, accuracyCategory: accuracyCategory.rawValueName
        )
    }
}

private extension HomeLocationSelectionDto {
    func toDomain() -> LocationSelection {
        let resolvedGeo = (latitude != nil && longitude != nil) ? GeoLocation(latitude: latitude!, longitude: longitude!) : nil
        return LocationSelection(
            label: label, geo: resolvedGeo, geohash: geohash, city: city, state: state, country: country,
            postalCode: postalCode, timezone: timezone,
            source: LocationSource.fromRawValueName(source), accuracyCategory: LocationAccuracyCategory.fromRawValueName(accuracyCategory)
        )
    }
}
