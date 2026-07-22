package com.localbuzz.app.domain.model

/** How a [LocationSelection] was obtained. */
enum class LocationSource {
    DEVICE,
    GEOCODER,
    MANUAL,
    DEFERRED,
}

/** Deliberately a coarse category, not a raw accuracy-meters value (APP_SPEC.md). */
enum class LocationAccuracyCategory {
    APPROXIMATE,
    PRECISE,
    CITY_LEVEL,
    UNKNOWN,
}

/**
 * A location the user has chosen for onboarding/home discovery — the
 * persisted shape stored in `privateProfiles/{uid}` (`homeGeo`/`homeGeohash`/
 * etc.). [geo] is null only when [source] is [LocationSource.DEFERRED] (the
 * explicit "set location later" choice, distinct from a missing value by
 * accident) or when a manual entry could not be geocoded to coordinates.
 */
data class LocationSelection(
    val label: String,
    val geo: GeoLocation?,
    val geohash: String?,
    val city: String?,
    val state: String?,
    val country: String?,
    val postalCode: String?,
    val timezone: String?,
    val source: LocationSource,
    val accuracyCategory: LocationAccuracyCategory,
) {
    /** True once [geo] is resolved — geospatial radius discovery is only
     * available once this is true (APP_SPEC.md's manual-location fallback). */
    val hasCoordinates: Boolean get() = geo != null
}
