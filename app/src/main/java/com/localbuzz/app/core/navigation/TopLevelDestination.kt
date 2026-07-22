package com.localbuzz.app.core.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.localbuzz.app.R
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons

/** One entry per bottom-navigation destination (APP_SPEC.md §3.1). */
enum class TopLevelDestination(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(MainRoutes.Home, R.string.nav_home, LocalBuzzIcons.HomeFilled, LocalBuzzIcons.HomeOutlined),
    EXPLORE(
        MainRoutes.Explore,
        R.string.nav_explore,
        LocalBuzzIcons.ExploreFilled,
        LocalBuzzIcons.ExploreOutlined,
    ),
    BUZZ(MainRoutes.Buzz, R.string.nav_buzz, LocalBuzzIcons.BuzzFilled, LocalBuzzIcons.BuzzOutlined),
    TRIPS(MainRoutes.Trips, R.string.nav_trips, LocalBuzzIcons.TripsFilled, LocalBuzzIcons.TripsOutlined),
    ACCOUNT(
        MainRoutes.Account,
        R.string.nav_account,
        LocalBuzzIcons.AccountFilled,
        LocalBuzzIcons.AccountOutlined,
    ),
}
