package com.localbuzz.app.core.notifications

/**
 * The typed, allowlisted result of resolving a notification's `type` +
 * `data` map into somewhere the app can actually navigate. Never a raw
 * URL/URI — every case is a specific entity reference the caller already
 * knows how to open (see `feature/notifications/NotificationsNavigation.kt`'s
 * `notificationsGraph` callbacks, and the equivalent wiring
 * `INTEGRATION_REQUIREMENTS.md` documents for the real
 * `core.firebase.NotificationRouter`).
 */
sealed interface NotificationDestination {
    data class Event(val eventId: String) : NotificationDestination
    data class Special(val specialId: String) : NotificationDestination
    data class Business(val businessId: String) : NotificationDestination
    data class BuzzThread(val channelId: String, val messageId: String) : NotificationDestination

    data class Trip(val tripId: String) : NotificationDestination

    /** Fallback for `data_export_ready`/`account_deletion_update` — no owned
     * route exists in this app for a dedicated "data export"/"account
     * deletion status" screen yet, so these route to the general Account
     * area rather than being dropped. */
    data object AccountArea : NotificationDestination

    /** Unknown type, or a known type missing/blank on its required entity
     * ID(s). Never crash, never fall back to opening a raw URL from `data`. */
    data object Unresolvable : NotificationDestination
}

/**
 * Centralized, allowlisted notification deep-link parsing (`APP_SPEC.md`
 * §15: "do not trust an arbitrary destination supplied by FCM data"). Every
 * known [NotificationTypes] value is handled by an explicit `when` branch
 * (never a generic string-to-URI parse), and every entity ID pulled from
 * [data] is validated non-blank before being used to construct a typed
 * destination — a type with a missing/blank required field resolves to
 * [NotificationDestination.Unresolvable], never a destination carrying an
 * empty ID.
 */
fun resolveNotificationDestination(type: String, data: Map<String, String>): NotificationDestination {
    fun field(key: String): String? = data[key]?.takeIf { it.isNotBlank() }

    return when (type) {
        NotificationTypes.EVENT_REMINDER, NotificationTypes.EVENT_UPDATED, NotificationTypes.EVENT_CANCELLED ->
            field("eventId")?.let { NotificationDestination.Event(it) } ?: NotificationDestination.Unresolvable

        NotificationTypes.SPECIAL_EXPIRING ->
            field("specialId")?.let { NotificationDestination.Special(it) } ?: NotificationDestination.Unresolvable

        NotificationTypes.WEEKEND_RECOMMENDATION -> {
            // A recommendation may point at either an event or a special;
            // prefer whichever ID is present (never both are expected).
            field("eventId")?.let { NotificationDestination.Event(it) }
                ?: field("specialId")?.let { NotificationDestination.Special(it) }
                ?: NotificationDestination.Unresolvable
        }

        NotificationTypes.BUZZ_REPLY, NotificationTypes.BUZZ_REACTION -> {
            val channelId = field("channelId")
            val messageId = field("messageId")
            if (channelId != null && messageId != null) {
                NotificationDestination.BuzzThread(channelId, messageId)
            } else {
                NotificationDestination.Unresolvable
            }
        }

        NotificationTypes.BUSINESS_VERIFICATION, NotificationTypes.BUSINESS_POST_EXPIRING ->
            field("businessId")?.let { NotificationDestination.Business(it) } ?: NotificationDestination.Unresolvable

        NotificationTypes.TRIP_REMINDER ->
            field("tripId")?.let { NotificationDestination.Trip(it) } ?: NotificationDestination.Unresolvable

        NotificationTypes.DATA_EXPORT_READY, NotificationTypes.ACCOUNT_DELETION_UPDATE ->
            NotificationDestination.AccountArea

        else -> NotificationDestination.Unresolvable
    }
}
