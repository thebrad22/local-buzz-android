package com.localbuzz.app.feature.explore

import android.content.Context
import android.content.pm.PackageManager

/**
 * Runtime check for whether a Google Maps API key is configured -- reads the
 * same `com.google.android.geo.API_KEY` `<meta-data>` entry the Maps SDK
 * itself reads, without this chunk touching `AndroidManifest.xml` (outside
 * this chunk's file-ownership; see `feature/explore/INTEGRATION_REQUIREMENTS.md`).
 * `false` means that manifest entry doesn't exist yet -- map mode then shows
 * a setup-required state instead of a blank or crashing map.
 */
object MapsAvailability {
    private const val API_KEY_META_DATA = "com.google.android.geo.API_KEY"

    fun isConfigured(context: Context): Boolean = runCatching {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        val key = appInfo.metaData?.getString(API_KEY_META_DATA)
        !key.isNullOrBlank()
    }.getOrDefault(false)
}
