package com.localbuzz.app.feature.trips.map

import android.content.Context
import android.content.pm.PackageManager

/**
 * `maps-compose`/`play-services-maps` are already dependencies (added
 * "prepared for later chunk" — see `gradle/libs.versions.toml`), but no
 * `com.google.android.geo.API_KEY` `<meta-data>` exists in
 * `AndroidManifest.xml` yet, and this chunk cannot add one (Manifest edits
 * are outside Trips Core's file ownership — see
 * `feature/trips/INTEGRATION_REQUIREMENTS.md`). Rendering `GoogleMap`
 * without a configured key fails at runtime, so this checks for the
 * meta-data key first and renders a "Setup required" state instead of
 * attempting to load a map that can't work yet.
 */
object MapsAvailability {
    private const val API_KEY_META_DATA = "com.google.android.geo.API_KEY"

    fun isConfigured(context: Context): Boolean = runCatching {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        !appInfo.metaData?.getString(API_KEY_META_DATA).isNullOrBlank()
    }.getOrDefault(false)
}
