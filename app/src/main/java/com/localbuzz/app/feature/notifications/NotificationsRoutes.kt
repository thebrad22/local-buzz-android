package com.localbuzz.app.feature.notifications

import kotlinx.serialization.Serializable

/**
 * Feature-owned, typed routes for the Notifications feature — deliberately
 * **not** registered in `core/navigation/AppRoutes.kt`'s `sealed interface
 * AppRoute` (that file, and every other file under `core/navigation/`, is
 * out of this chunk's file-ownership boundary). These plain `@Serializable`
 * types don't implement `AppRoute`: Kotlin requires a sealed interface's
 * direct implementations to live in the same package as the interface
 * itself, and these routes deliberately live in `feature/notifications/`,
 * not `core/navigation/` — so implementing `AppRoute` from here isn't
 * possible without editing that off-limits file. See
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md` for the exact change
 * needed if/when `AppRoute` should include these.
 */
@Serializable
data object NotificationsRoute

@Serializable
data object NotificationsSettingsRoute

@Serializable
data class NotificationDetailRoute(val notificationId: String)
