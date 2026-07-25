package com.localbuzz.app.core.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the CURRENT OS-level `POST_NOTIFICATIONS` permission state — used
 * both to reflect real OS state on the Notification Settings screen (spec
 * requirement #6) and to gate whether the request flow should even offer a
 * "request" button.
 *
 * Android has no API to distinguish "never asked" from "permanently denied"
 * purely from `checkSelfPermission`/`shouldShowRequestPermissionRationale`
 * (both look identical in that case — rationale returns false either way).
 * This class persists a tiny "has this app ever asked" flag via
 * SharedPreferences (not DataStore — a single boolean doesn't need the
 * async/Flow machinery) so [resolveState] can tell the two apart once
 * combined with the Activity-supplied `shouldShowRequestPermissionRationale`
 * result (only an `Activity`, not this class, can query that — see
 * `feature/notifications/component/NotificationPermissionCard.kt`, which is
 * the only call site of [markRequested]).
 */
@Singleton
class NotificationPermissionChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** True on API < 33 (no runtime permission exists) or when the OS
     * currently reports the permission granted. */
    fun isGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasRequestedBefore(): Boolean = prefs().getBoolean(KEY_REQUESTED, false)

    /** Called once, right before launching the system permission dialog —
     * never on first screen composition (spec requirement #2: never request
     * on first render, only after an explicit user tap). */
    fun markRequested() {
        prefs().edit().putBoolean(KEY_REQUESTED, true).apply()
    }

    /**
     * Combines [isGranted]/[hasRequestedBefore] with the Activity-supplied
     * `shouldShowRequestPermissionRationale` result into a full
     * [NotificationPermissionState]. [shouldShowRationale] is ignored (and
     * may be passed `false`) once already granted or on API < 33.
     */
    fun resolveState(shouldShowRationale: Boolean): NotificationPermissionState = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> NotificationPermissionState.NOT_APPLICABLE
        isGranted() -> NotificationPermissionState.GRANTED
        !hasRequestedBefore() -> NotificationPermissionState.NOT_REQUESTED
        shouldShowRationale -> NotificationPermissionState.DENIED
        else -> NotificationPermissionState.PERMANENTLY_DENIED
    }

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFS_NAME = "notification_permission_state"
        const val KEY_REQUESTED = "has_requested_post_notifications"
    }
}
