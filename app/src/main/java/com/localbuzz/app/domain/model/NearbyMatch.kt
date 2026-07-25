package com.localbuzz.app.domain.model

/**
 * Pairs a nearby-query result with its exact Haversine distance (miles) from
 * the query center — every geohash-bounded radius query
 * ([com.localbuzz.app.domain.repository.EventRepository.queryPublishedEventsNear],
 * [com.localbuzz.app.domain.repository.SpecialRepository.queryPublishedSpecialsNear],
 * [com.localbuzz.app.domain.repository.BusinessRepository.queryActiveBusinessesNear])
 * returns this instead of a bare entity so callers (ranking, card display)
 * never recompute distance themselves.
 */
data class NearbyMatch<T>(val item: T, val distanceMiles: Double)

/**
 * A page of nearby-query results plus whether any part of it was served
 * from Firestore's local cache rather than the live server — Home's
 * offline/stale-banner logic (`HOME_FEED.md`) reads [isFromCache] instead of
 * assuming every successful [com.localbuzz.app.domain.error.DomainResult.Success]
 * means "live data."
 */
data class NearbyQueryPage<T>(val matches: List<NearbyMatch<T>>, val isFromCache: Boolean)

/** Shared defaults for bounded nearby-radius queries — see `HOME_FEED.md`
 * for why there is no persistent cross-call cursor. */
object NearbyQueryDefaults {
    const val DEFAULT_LIMIT = 60
}
