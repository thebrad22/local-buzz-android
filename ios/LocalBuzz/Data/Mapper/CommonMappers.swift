import FirebaseFirestore
import Foundation

/// Cross-cutting DTO <-> domain conversions shared by every entity mapper.
/// Mirrors Android's `CommonMappers.kt`.

extension GeoPoint {
    func toGeoLocation() -> GeoLocation { GeoLocation(latitude: latitude, longitude: longitude) }
}

extension GeoLocation {
    func toGeoPoint() -> GeoPoint { GeoPoint(latitude: latitude, longitude: longitude) }
}

extension AddressDto {
    func toDomain() -> Address {
        Address(line1: line1, line2: line2, city: city, state: state, postalCode: postalCode, country: country)
    }
}

extension Address {
    func toDto() -> AddressDto {
        AddressDto(line1: line1, line2: line2, city: city, state: state, postalCode: postalCode, country: country)
    }

    /// Explicit map form for use inside a create/update write map (nested object field).
    func toWriteMap() -> [String: Any?] {
        ["line1": line1, "line2": line2, "city": city, "state": state, "postalCode": postalCode, "country": country]
    }
}
