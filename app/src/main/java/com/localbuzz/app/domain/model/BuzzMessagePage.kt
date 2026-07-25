package com.localbuzz.app.domain.model

/**
 * A real-time message batch plus Firestore's own cache-vs-server signal —
 * mirrors `NearbyMatch.kt`'s `NearbyQueryPage` (Chunk 5's Home feed), the
 * same mechanism this project's offline/reconnect banners read everywhere
 * else (BUZZ.md §7). [isFromCache] mirrors
 * `QuerySnapshot.metadata.isFromCache` — true whenever this batch was
 * served from local persistence rather than a live server round-trip.
 */
data class BuzzMessagePage(
    val messages: List<BuzzMessage>,
    val isFromCache: Boolean,
)
