package com.localbuzz.app.core.notifications

/**
 * OS-level `POST_NOTIFICATIONS` permission state, as reflected by the
 * Notification Settings screen (`feature/notifications/`). Deliberately a
 * separate type from `feature.onboarding.NotificationPermissionState` (that
 * file lives in an off-limits package this chunk cannot touch or reuse) —
 * this one adds [PERMANENTLY_DENIED], which onboarding's simpler 4-value
 * enum doesn't need since onboarding never offers an "Open Settings" action.
 */
enum class NotificationPermissionState {
    /** API < 33 — there is no runtime `POST_NOTIFICATIONS` permission at all;
     * notifications work unless the user has disabled them in system settings
     * (a state this enum can't distinguish on API < 33, since there's no
     * permission API to query — see `NotificationPermissionChecker`). */
    NOT_APPLICABLE,

    /** API 33+, never asked. */
    NOT_REQUESTED,
    GRANTED,

    /** Denied, but the system would still show a rationale on a repeat ask
     * (`shouldShowRequestPermissionRationale` is true). */
    DENIED,

    /** Denied and the system will no longer show its own request dialog —
     * the only remaining path is "Open Settings." */
    PERMANENTLY_DENIED,
}
