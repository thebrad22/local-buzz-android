import Foundation

/// Per-field validation errors, keyed by a stable field name so a form can
/// highlight the right control. `isValid` is `errors.isEmpty`. Mirrors
/// Android's `TripFormValidation`.
struct TripFormValidation {
    var errors: [String: String] = [:]
    var isValid: Bool { errors.isEmpty }
}

/// Pure, `CalendarDate`-based validation for the Create/Edit Trip stepper —
/// no Firebase dependency, unit-testable directly. Mirrors Android's
/// `TripValidation`.
enum TripValidation {
    static let maxTripLengthDays = 60

    static func validate(
        name: String,
        destinationLabel: String?,
        startDate: CalendarDate?,
        endDate: CalendarDate?,
        interests: [String]
    ) -> TripFormValidation {
        var errors: [String: String] = [:]
        if name.trimmingCharacters(in: .whitespaces).isEmpty {
            errors["name"] = "Give your trip a name."
        } else if name.count > Trip.maxNameLength {
            errors["name"] = "Trip name must be \(Trip.maxNameLength) characters or fewer."
        }
        if destinationLabel?.trimmingCharacters(in: .whitespaces).isEmpty ?? true {
            errors["destination"] = "Add a destination."
        }
        if startDate == nil {
            errors["startDate"] = "Choose a start date."
        }
        if endDate == nil {
            errors["endDate"] = "Choose an end date."
        }
        if let startDate, let endDate {
            if endDate < startDate {
                errors["endDate"] = "End date must be on or after the start date."
            } else if startDate.daysUntil(endDate) > maxTripLengthDays {
                errors["endDate"] = "Trips longer than \(maxTripLengthDays) days aren't supported yet."
            }
        }
        if interests.count > Trip.maxInterests {
            errors["interests"] = "Choose up to \(Trip.maxInterests) interests."
        }
        return TripFormValidation(errors: errors)
    }
}

/// Pure validation for a custom itinerary item (`Add Item`/`Edit Item`
/// screens). Mirrors Android's `TripItemValidation`.
enum TripItemValidation {
    static func validate(
        title: String,
        date: CalendarDate?,
        startTime: String?,
        endTime: String?,
        tripStartDate: CalendarDate,
        tripEndDate: CalendarDate,
        notes: String?,
        geo: GeoLocation?,
        sourceUrl: String?
    ) -> TripFormValidation {
        var errors: [String: String] = [:]
        if title.trimmingCharacters(in: .whitespaces).isEmpty {
            errors["title"] = "Give this item a title."
        } else if title.count > TripItem.maxTitleLength {
            errors["title"] = "Title must be \(TripItem.maxTitleLength) characters or fewer."
        }
        if let date, date < tripStartDate || date > tripEndDate {
            errors["date"] = "Date must fall within the trip's \(tripStartDate.isoString)–\(tripEndDate.isoString) range."
        }
        let parsedStart = startTime.flatMap(parseTimeMinutes)
        let parsedEnd = endTime.flatMap(parseTimeMinutes)
        if startTime != nil && parsedStart == nil { errors["startTime"] = "Enter a valid time." }
        if endTime != nil && parsedEnd == nil { errors["endTime"] = "Enter a valid time." }
        if let parsedStart, let parsedEnd, parsedEnd <= parsedStart {
            errors["endTime"] = "End time must be after the start time."
        }
        if (notes?.count ?? 0) > TripItem.maxNotesLength {
            errors["notes"] = "Notes must be \(TripItem.maxNotesLength) characters or fewer."
        }
        if let geo, !GeoLocation.isValidLatitude(geo.latitude) || !GeoLocation.isValidLongitude(geo.longitude) {
            errors["coordinates"] = "Enter a valid latitude (-90 to 90) and longitude (-180 to 180)."
        }
        if let sourceUrl, !sourceUrl.trimmingCharacters(in: .whitespaces).isEmpty, !SafeUrl.isSafe(sourceUrl) {
            errors["sourceUrl"] = "Enter a valid http(s) link."
        }
        return TripFormValidation(errors: errors)
    }

    private static func parseTimeMinutes(_ value: String) -> Int? {
        let parts = value.split(separator: ":")
        guard parts.count == 2, let hour = Int(parts[0]), let minute = Int(parts[1]), (0...23).contains(hour), (0...59).contains(minute) else {
            return nil
        }
        return hour * 60 + minute
    }
}
