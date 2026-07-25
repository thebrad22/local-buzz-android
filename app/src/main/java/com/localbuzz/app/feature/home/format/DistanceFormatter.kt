package com.localbuzz.app.feature.home.format

import java.util.Locale
import kotlin.math.roundToInt

/** Card-facing distance text — never the raw coordinate pair
 * (`APP_SPEC.md`: "do not show exact latitude and longitude in normal UI"). */
object DistanceFormatter {
    fun format(distanceMiles: Double): String {
        require(distanceMiles >= 0.0) { "distanceMiles must be non-negative, was $distanceMiles" }
        return when {
            distanceMiles < 0.1 -> "Nearby"
            distanceMiles < 10.0 -> String.format(Locale.US, "%.1f mi", distanceMiles)
            else -> "${distanceMiles.roundToInt()} mi"
        }
    }
}
