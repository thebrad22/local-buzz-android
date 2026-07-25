package com.localbuzz.app.core.navigation

/**
 * Centralized public-link builders (`DEEP_LINKS.md`). This is the only
 * place an `https://localbuzz.app/...` URL string is ever built — share
 * text, future FCM notification payloads, and the `navDeepLink` patterns
 * registered on `EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute`
 * (see each feature's own Navigation.kt file) all read from here rather
 * than inlining the URL shape.
 *
 * The `localbuzz.app` domain is **not hosted yet** — these links resolve
 * correctly if the app itself handles the URI (verified by navigation
 * tests), but tapping one outside the app opens a browser to a domain that
 * doesn't exist yet, since Android App Links require a hosted Digital Asset
 * Links file this chunk doesn't set up (`DEEP_LINKS.md` documents the exact
 * remaining steps).
 */
object LocalBuzzDeepLinks {
    private const val BASE_URL = "https://localbuzz.app"

    const val EVENT_PATTERN = "$BASE_URL/events/{eventId}"
    const val SPECIAL_PATTERN = "$BASE_URL/specials/{specialId}"
    const val BUSINESS_PATTERN = "$BASE_URL/businesses/{businessId}"

    fun eventUrl(eventId: String): String = "$BASE_URL/events/$eventId"
    fun specialUrl(specialId: String): String = "$BASE_URL/specials/$specialId"
    fun businessUrl(businessId: String): String = "$BASE_URL/businesses/$businessId"
}
