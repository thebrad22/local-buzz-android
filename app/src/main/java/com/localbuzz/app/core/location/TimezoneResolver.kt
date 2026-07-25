package com.localbuzz.app.core.location

import com.localbuzz.app.domain.model.GeoLocation
import java.time.ZoneId
import javax.inject.Inject

/**
 * Resolves an IANA timezone identifier for a coordinate. No reliable offline
 * Android platform API maps arbitrary coordinates to a timezone (`Geocoder`
 * returns addresses, not timezones) — [DefaultTimezoneResolver] falls back
 * to the device's own timezone, a known, tracked limitation explicitly
 * sanctioned by APP_SPEC.md ("fall back to device timezone with a clearly
 * tracked limitation"). A future chunk may replace this with a backend call
 * (e.g. Google Maps Time Zone API through a Cloud Function) for a location
 * that differs from the device's current timezone — see DATA_MODEL.md.
 */
interface TimezoneResolver {
    suspend fun resolve(geo: GeoLocation): String
}

class DefaultTimezoneResolver @Inject constructor() : TimezoneResolver {
    override suspend fun resolve(geo: GeoLocation): String = ZoneId.systemDefault().id
}
