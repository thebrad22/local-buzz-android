package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.model.GeoLocation

/** One map pin -- built from a [com.localbuzz.app.feature.home.model.FeedItem]
 * at render time, never a separate query. */
data class ExploreMapMarker(
    val id: String,
    val position: GeoLocation,
    val type: ExploreResultType,
    val title: String,
    val category: String?,
)
