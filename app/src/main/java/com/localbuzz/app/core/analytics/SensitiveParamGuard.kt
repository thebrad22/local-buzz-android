package com.localbuzz.app.core.analytics

/**
 * Defense-in-depth check mirroring
 * `functions/src/contracts/analytics/schemas.ts`'s `isSensitiveParamKey` —
 * [AnalyticsEvent] subclasses are already hand-written to only carry safe
 * params, but this is a second, independent guard in
 * [PrivacyAnalyticsLogger] so a future event accidentally adding a
 * PII-shaped field still can't reach Firebase Analytics. Kept as a
 * standalone top-level function (not a method) so it's trivially unit
 * testable and directly comparable, field-by-field, against the Functions
 * side's own test coverage.
 */
private val SENSITIVE_KEY_PATTERNS = listOf(
    "email", "phone", "address", "dob", "birth", "gender", "name",
    "lat", "lng", "lon", "longitude", "latitude",
    "token", "coupon", "payment", "card", "password", "ssn",
)

fun isSensitiveParamKey(key: String): Boolean {
    val lower = key.lowercase()
    return SENSITIVE_KEY_PATTERNS.any { pattern -> lower.contains(pattern) }
}
