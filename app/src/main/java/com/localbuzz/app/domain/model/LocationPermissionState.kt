package com.localbuzz.app.domain.model

/** Coarse/fine location runtime-permission grant state — never requested
 * until the user taps "Use current location" (APP_SPEC.md). */
enum class LocationPermissionState {
    NOT_REQUESTED,
    GRANTED_PRECISE,
    GRANTED_APPROXIMATE,
    DENIED,
    DENIED_PERMANENTLY,
}

/**
 * The full outcome set of a "use my current location" attempt — a sealed
 * result rather than [com.localbuzz.app.domain.error.DomainResult] because
 * the onboarding UI reacts differently to each case (e.g. permanently-denied
 * shows a Settings deep link; permission-denied does not), not just a
 * generic error banner.
 */
sealed interface LocationFetchResult {
    data class Success(val selection: LocationSelection) : LocationFetchResult
    data object PermissionDenied : LocationFetchResult
    data object PermissionDeniedPermanently : LocationFetchResult
    data object ServicesDisabled : LocationFetchResult
    data object Unavailable : LocationFetchResult
    data object Timeout : LocationFetchResult
}
