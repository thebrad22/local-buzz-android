import Foundation

/// Runtime check for whether a Google Maps API key is configured. On
/// Android this reads the `com.google.android.geo.API_KEY` manifest
/// meta-data entry the Maps SDK itself reads; the iOS Google Maps SDK reads
/// its key from a call to `GMSServices.provideAPIKey(_:)` at launch instead
/// of a plist entry, so this checks whether `Bundle.main`'s
/// `GMSApiKey`/`GoogleMapsAPIKey` Info.plist entry (the conventional place
/// to stash it before calling `provideAPIKey`) is present and non-blank.
/// `false` means map mode shows a "Map setup required" state with a
/// "Switch to list" action instead of a blank or crashing map — list mode
/// is fully functional either way. See `IOS_BUILD_PLAN.md` Chunk 6 step 4
/// for the actual SPM/API-key wiring, not yet done (`GoogleMaps` SPM
/// package integration and the real `GMSMapView` are follow-up work — see
/// this chunk's Known Issues).
enum MapsAvailability {
    private static let infoPlistKey = "GoogleMapsAPIKey"

    static func isConfigured() -> Bool {
        guard let key = Bundle.main.object(forInfoDictionaryKey: infoPlistKey) as? String else { return false }
        return !key.trimmingCharacters(in: .whitespaces).isEmpty
    }
}
