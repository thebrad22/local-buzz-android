import FirebaseFirestore
import Foundation

/// Mirrors Android's `TripMapper.kt`.

extension TripDto {
    func toDomain() -> Trip {
        Trip(
            id: id ?? "",
            schemaVersion: schemaVersion,
            ownerUid: ownerUid,
            name: name,
            destinationLabel: destinationLabel,
            destinationGeo: destinationGeo?.toGeoLocation(),
            destinationGeohash: destinationGeohash,
            destinationCity: destinationCity,
            destinationState: destinationState,
            destinationCountry: destinationCountry,
            timezone: timezone,
            startDate: CalendarDate(isoString: startDate),
            endDate: CalendarDate(isoString: endDate),
            interests: interests,
            travelerType: travelerType,
            budget: budget,
            pace: TripPace.fromValue(pace),
            transportMode: TransportMode.fromValue(transportMode),
            status: TripStatus.fromValue(status),
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue()
        )
    }
}

/// `ownerUid` is always the authenticated caller — never taken as a
/// parameter that could name someone else (`SECURITY.md`).
func tripCreateMap(
    ownerUid: String,
    name: String,
    destinationLabel: String?,
    destinationGeo: GeoLocation?,
    destinationGeohash: String?,
    destinationCity: String?,
    destinationState: String?,
    destinationCountry: String?,
    timezone: String?,
    startDate: CalendarDate,
    endDate: CalendarDate,
    interests: [String],
    travelerType: String?,
    budget: String?,
    pace: TripPace,
    transportMode: TransportMode
) -> [String: Any?] {
    precondition(
        !name.trimmingCharacters(in: .whitespaces).isEmpty && name.count <= Trip.maxNameLength,
        "name must be 1..\(Trip.maxNameLength) characters"
    )
    precondition(endDate >= startDate, "endDate must be on or after startDate")
    precondition(interests.count <= Trip.maxInterests, "interests must have at most \(Trip.maxInterests) entries")

    return [
        "schemaVersion": TripDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "name": name,
        "destinationLabel": destinationLabel,
        "destinationGeo": destinationGeo?.toGeoPoint(),
        "destinationGeohash": destinationGeohash,
        "destinationCity": destinationCity,
        "destinationState": destinationState,
        "destinationCountry": destinationCountry,
        "timezone": timezone,
        "startDate": startDate.isoString,
        "endDate": endDate.isoString,
        "interests": interests,
        "travelerType": travelerType,
        "budget": budget,
        "pace": pace.rawValue,
        "transportMode": transportMode.rawValue,
        "status": TripStatus.active.rawValue,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}

/// Same validation as `tripCreateMap`, minus the fields that are never
/// re-set on update (`ownerUid`, `schemaVersion`, `createdAt`).
func tripUpdateMap(
    name: String,
    destinationLabel: String?,
    destinationGeo: GeoLocation?,
    destinationGeohash: String?,
    destinationCity: String?,
    destinationState: String?,
    destinationCountry: String?,
    timezone: String?,
    startDate: CalendarDate,
    endDate: CalendarDate,
    interests: [String],
    travelerType: String?,
    budget: String?,
    pace: TripPace,
    transportMode: TransportMode,
    status: TripStatus
) -> [String: Any?] {
    precondition(
        !name.trimmingCharacters(in: .whitespaces).isEmpty && name.count <= Trip.maxNameLength,
        "name must be 1..\(Trip.maxNameLength) characters"
    )
    precondition(endDate >= startDate, "endDate must be on or after startDate")
    precondition(interests.count <= Trip.maxInterests, "interests must have at most \(Trip.maxInterests) entries")

    return [
        "name": name,
        "destinationLabel": destinationLabel,
        "destinationGeo": destinationGeo?.toGeoPoint(),
        "destinationGeohash": destinationGeohash,
        "destinationCity": destinationCity,
        "destinationState": destinationState,
        "destinationCountry": destinationCountry,
        "timezone": timezone,
        "startDate": startDate.isoString,
        "endDate": endDate.isoString,
        "interests": interests,
        "travelerType": travelerType,
        "budget": budget,
        "pace": pace.rawValue,
        "transportMode": transportMode.rawValue,
        "status": status.rawValue,
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}
