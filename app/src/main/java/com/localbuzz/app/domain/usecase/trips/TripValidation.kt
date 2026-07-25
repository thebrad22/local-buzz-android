package com.localbuzz.app.domain.usecase.trips

import com.localbuzz.app.core.common.SafeUrl
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.LocalDate
import java.time.LocalTime

/** Per-field validation errors, keyed by a stable field name so a form can highlight the right control. `isValid` is `errors.isEmpty()`. */
data class TripFormValidation(val errors: Map<String, String> = emptyMap()) {
    val isValid: Boolean get() = errors.isEmpty()
}

/** Pure, `java.time`-based validation for the Create/Edit Trip stepper — no Android/Firebase dependency, unit-testable directly. */
object TripValidation {

    const val MAX_TRIP_LENGTH_DAYS = 60L

    fun validate(name: String, destinationLabel: String?, startDate: LocalDate?, endDate: LocalDate?, interests: List<String>): TripFormValidation {
        val errors = mutableMapOf<String, String>()
        if (name.isBlank()) {
            errors["name"] = "Give your trip a name."
        } else if (name.length > Trip.MAX_NAME_LENGTH) {
            errors["name"] = "Trip name must be ${Trip.MAX_NAME_LENGTH} characters or fewer."
        }
        if (destinationLabel.isNullOrBlank()) {
            errors["destination"] = "Add a destination."
        }
        if (startDate == null) {
            errors["startDate"] = "Choose a start date."
        }
        if (endDate == null) {
            errors["endDate"] = "Choose an end date."
        }
        if (startDate != null && endDate != null) {
            if (endDate.isBefore(startDate)) {
                errors["endDate"] = "End date must be on or after the start date."
            } else if (java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) > MAX_TRIP_LENGTH_DAYS) {
                errors["endDate"] = "Trips longer than $MAX_TRIP_LENGTH_DAYS days aren't supported yet."
            }
        }
        if (interests.size > Trip.MAX_INTERESTS) {
            errors["interests"] = "Choose up to ${Trip.MAX_INTERESTS} interests."
        }
        return TripFormValidation(errors)
    }
}

/** Pure validation for a custom itinerary item (`Add Item` / `Edit Item` screens). */
object TripItemValidation {

    fun validate(
        title: String,
        date: LocalDate?,
        startTime: String?,
        endTime: String?,
        tripStartDate: LocalDate,
        tripEndDate: LocalDate,
        notes: String?,
        geo: GeoLocation?,
        sourceUrl: String?,
    ): TripFormValidation {
        val errors = mutableMapOf<String, String>()
        if (title.isBlank()) {
            errors["title"] = "Give this item a title."
        } else if (title.length > TripItem.MAX_TITLE_LENGTH) {
            errors["title"] = "Title must be ${TripItem.MAX_TITLE_LENGTH} characters or fewer."
        }
        if (date != null && (date.isBefore(tripStartDate) || date.isAfter(tripEndDate))) {
            errors["date"] = "Date must fall within the trip's $tripStartDate–$tripEndDate range."
        }
        val parsedStart = startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val parsedEnd = endTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (startTime != null && parsedStart == null) errors["startTime"] = "Enter a valid time."
        if (endTime != null && parsedEnd == null) errors["endTime"] = "Enter a valid time."
        if (parsedStart != null && parsedEnd != null && !parsedEnd.isAfter(parsedStart)) {
            errors["endTime"] = "End time must be after the start time."
        }
        if ((notes?.length ?: 0) > TripItem.MAX_NOTES_LENGTH) {
            errors["notes"] = "Notes must be ${TripItem.MAX_NOTES_LENGTH} characters or fewer."
        }
        if (geo != null && (!GeoDistance.isValidLatitude(geo.latitude) || !GeoDistance.isValidLongitude(geo.longitude))) {
            errors["coordinates"] = "Enter a valid latitude (-90 to 90) and longitude (-180 to 180)."
        }
        if (!sourceUrl.isNullOrBlank() && !SafeUrl.isSafe(sourceUrl)) {
            errors["sourceUrl"] = "Enter a valid http(s) link."
        }
        return TripFormValidation(errors)
    }
}
