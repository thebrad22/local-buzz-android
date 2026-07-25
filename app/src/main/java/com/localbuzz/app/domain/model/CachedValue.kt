package com.localbuzz.app.domain.model

/**
 * Pairs a single real-time document observation with whether it was served
 * from Firestore's local persistence cache rather than the live server —
 * the single-document equivalent of [NearbyQueryPage.isFromCache]. Detail
 * screens use this to show a subtle "Showing saved information" label
 * instead of ever claiming cached data is freshly verified
 * (`DETAIL_SCREENS.md`'s offline behavior).
 */
data class CachedValue<T>(val value: T, val isFromCache: Boolean)
