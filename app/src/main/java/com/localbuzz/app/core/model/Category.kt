package com.localbuzz.app.core.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Discovery categories shown as filter chips on Home/Explore. This is a fixed
 * client-side taxonomy for the UI-foundation chunk; §6.2 of APP_SPEC.md notes
 * a server-configurable `appConfig` taxonomy may replace/extend this later.
 */
enum class Category(val displayName: String, val icon: ImageVector) {
    FOOD_AND_DRINK("Food & Drink", Icons.Filled.Restaurant),
    LIVE_MUSIC("Live Music", Icons.Filled.MusicNote),
    MARKETS("Markets", Icons.Filled.Storefront),
    FAMILY("Family", Icons.Filled.FamilyRestroom),
    NIGHTLIFE("Nightlife", Icons.Filled.Nightlife),
    ARTS("Arts", Icons.Filled.Palette),
    OUTDOORS("Outdoors", Icons.AutoMirrored.Filled.DirectionsWalk),
    SALES_AND_DEALS("Sales/Deals", Icons.Filled.LocalOffer),
    ;

    companion object {
        val entriesOrDefault: List<Category> = entries
    }
}
