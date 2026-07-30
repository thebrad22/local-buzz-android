import Foundation

/// Firebase-agnostic coordinate pair — the domain layer never sees a
/// Firestore `GeoPoint` directly (mappers convert at the data-layer
/// boundary). Every geo-tagged entity stores this alongside a sibling
/// `geohash` string field (not nested inside this type), matching
/// `DATA_MODEL.md`'s "GeoPoint is the source of truth, geohash is a
/// radius-query optimization" convention. Mirrors Android's `GeoLocation`.
struct GeoLocation: Equatable {
    let latitude: Double
    let longitude: Double

    init(latitude: Double, longitude: Double) {
        precondition(GeoLocation.isValidLatitude(latitude), "Invalid latitude: \(latitude)")
        precondition(GeoLocation.isValidLongitude(longitude), "Invalid longitude: \(longitude)")
        self.latitude = latitude
        self.longitude = longitude
    }

    static func isValidLatitude(_ value: Double) -> Bool { (-90.0...90.0).contains(value) }
    static func isValidLongitude(_ value: Double) -> Bool { (-180.0...180.0).contains(value) }
}

/// Structured postal address shared by businesses, events, specials, and trip items.
struct Address: Equatable {
    let line1: String
    let line2: String?
    let city: String
    let state: String
    let postalCode: String
    let country: String
}
