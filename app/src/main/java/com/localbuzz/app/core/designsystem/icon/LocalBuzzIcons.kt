package com.localbuzz.app.core.designsystem.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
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

    // Discovery-card icons (Home feed cards, Chunk 5).
    val Saved = Icons.Filled.Bookmark
    val Unsaved = Icons.Filled.BookmarkBorder
    val Share = Icons.Filled.Share
    val Directions = Icons.Filled.Directions
    val Verified = Icons.Filled.Verified
    val Call = Icons.Filled.Call
    val Website = Icons.Filled.Language
    val Cancelled = Icons.Filled.EventBusy
    val Report = Icons.Filled.Flag
    val OverflowMenu = Icons.Filled.MoreVert
    val Distance = Icons.Filled.LocationOn
    /** [UnclaimedBadge]'s icon — outline question-mark, distinct from [Verified]'s solid checkmark so the two badges are never visually confusable, even reusing the same [Unavailable] glyph other "info not yet available" UI already uses. */
    val Unclaimed = Icons.Filled.HelpOutline

    // Detail-screen icons (Chunk 6).
    val Calendar = Icons.Filled.CalendarToday
    val Ticket = Icons.Filled.ConfirmationNumber
    val Copy = Icons.Filled.ContentCopy
    val Source = Icons.Filled.OpenInNew
    val Coupon = Icons.Filled.LocalOffer
    val Business = Icons.Filled.Storefront
    val Hours = Icons.Filled.Schedule
    val Unavailable = Icons.Filled.HelpOutline
}
