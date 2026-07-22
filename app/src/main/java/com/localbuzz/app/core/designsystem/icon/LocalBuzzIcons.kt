package com.localbuzz.app.core.designsystem.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Person

/**
 * Bundled Material icon references used across LocalBuzz. All icons come
 * from androidx.compose.material:material-icons-extended (no remote icon
 * fonts/CDNs), so the app renders correctly with no network access.
 */
object LocalBuzzIcons {
    /** The "buzz" lightning-bolt brand mark used on Splash and empty states. */
    val BrandMark = Icons.Filled.Bolt

    val HomeFilled = Icons.Filled.Home
    val HomeOutlined = Icons.Outlined.Home
    val ExploreFilled = Icons.Filled.Explore
    val ExploreOutlined = Icons.Outlined.Explore
    val BuzzFilled = Icons.AutoMirrored.Filled.Chat
    val BuzzOutlined = Icons.AutoMirrored.Outlined.Chat
    val TripsFilled = Icons.Filled.Luggage
    val TripsOutlined = Icons.Outlined.Luggage
    val AccountFilled = Icons.Filled.Person
    val AccountOutlined = Icons.Outlined.Person

    val Notification = Icons.Filled.Notifications
    val Error = Icons.Filled.ErrorOutline
    val Offline = Icons.Filled.WifiOff
    val EmptyInbox = Icons.Filled.Inbox
}
