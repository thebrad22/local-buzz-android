import Foundation

/// How a `LocationSelection` was obtained. Mirrors Android's `LocationSource`.
enum LocationSource {
    case device
    case geocoder
    case manual
    case deferred
}

/// Deliberately a coarse category, not a raw accuracy-meters value
/// (`APP_SPEC.md`). Mirrors Android's `LocationAccuracyCategory`.
enum LocationAccuracyCategory {
    case approximate
    case precise
    case cityLevel
    case unknown
}

/// A location the user has chosen for onboarding/home discovery — the
/// persisted shape stored in `users/{uid}/private/profile`
/// (`homeGeo`/`homeGeohash`/etc.). `geo` is null only when `source` is
/// `.deferred` (the explicit "set location later" choice, distinct from a
/// missing value by accident) or when a manual entry could not be geocoded
/// to coordinates. Mirrors Android's `LocationSelection`.
struct LocationSelection {
    let label: String
    let geo: GeoLocation?
    let geohash: String?
    let city: String?
    let state: String?
    let country: String?
    let postalCode: String?
    let timezone: String?
    let source: LocationSource
    let accuracyCategory: LocationAccuracyCategory

    /// True once `geo` is resolved — geospatial radius discovery is only
    /// available once this is true (`APP_SPEC.md`'s manual-location fallback).
    var hasCoordinates: Bool { geo != nil }
}
