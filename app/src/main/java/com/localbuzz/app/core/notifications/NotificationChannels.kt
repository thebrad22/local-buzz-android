package com.localbuzz.app.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import com.localbuzz.app.R

/** One channel's static metadata — name/description resource IDs (never
 * hardcoded strings, so localization works) plus its importance. */
data class NotificationChannelSpec(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    val importance: Int,
    /** [android.app.NotificationChannel.enableVibration] — off only for
     * [NotificationChannelIds.WEEKEND_RECOMMENDATIONS] (spec: "No sound for
     * low-priority recommendations unless justified"). Every other channel
     * keeps the OS default vibration/sound behavior for its importance. */
    val enableVibration: Boolean = true,
)

/**
 * The 8 notification channels this app creates, and the pure mapping from a
 * `AppNotification.type` string (see [NotificationTypes]) to the channel
 * that should show it.
 *
 * Importance choices: `event_reminders`/`event_updates`/`buzz` use
 * `IMPORTANCE_DEFAULT` (a heads-up-capable but not urgent category);
 * `account_security` uses `IMPORTANCE_HIGH` since security notices (data
 * export ready, account deletion updates) are time-sensitive and the user
 * should see them promptly. `specials`/`weekend_recommendations`/
 * `business_updates`/`trip_reminders` use `IMPORTANCE_LOW` (visible in the
 * shade, no heads-up interruption) since none of them are actionable in the
 * moment they arrive. `weekend_recommendations` additionally disables
 * vibration/sound entirely — a discovery nudge, not something worth an
 * audible interruption for.
 */
object NotificationChannels {

    val ALL: List<NotificationChannelSpec> = listOf(
        NotificationChannelSpec(
            id = NotificationChannelIds.EVENT_REMINDERS,
            nameRes = R.string.notif_channel_event_reminders_name,
            descriptionRes = R.string.notif_channel_event_reminders_description,
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.EVENT_UPDATES,
            nameRes = R.string.notif_channel_event_updates_name,
            descriptionRes = R.string.notif_channel_event_updates_description,
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.SPECIALS,
            nameRes = R.string.notif_channel_specials_name,
            descriptionRes = R.string.notif_channel_specials_description,
            importance = NotificationManager.IMPORTANCE_LOW,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.WEEKEND_RECOMMENDATIONS,
            nameRes = R.string.notif_channel_weekend_recommendations_name,
            descriptionRes = R.string.notif_channel_weekend_recommendations_description,
            importance = NotificationManager.IMPORTANCE_LOW,
            enableVibration = false,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.BUZZ,
            nameRes = R.string.notif_channel_buzz_name,
            descriptionRes = R.string.notif_channel_buzz_description,
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.BUSINESS_UPDATES,
            nameRes = R.string.notif_channel_business_updates_name,
            descriptionRes = R.string.notif_channel_business_updates_description,
            importance = NotificationManager.IMPORTANCE_LOW,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.TRIP_REMINDERS,
            nameRes = R.string.notif_channel_trip_reminders_name,
            descriptionRes = R.string.notif_channel_trip_reminders_description,
            importance = NotificationManager.IMPORTANCE_LOW,
        ),
        NotificationChannelSpec(
            id = NotificationChannelIds.ACCOUNT_SECURITY,
            nameRes = R.string.notif_channel_account_security_name,
            descriptionRes = R.string.notif_channel_account_security_description,
            importance = NotificationManager.IMPORTANCE_HIGH,
        ),
    )

    /**
     * Registers every channel with the system, idempotently —
     * `NotificationManager.createNotificationChannel()` is a documented
     * no-op when a channel with the same ID already exists, so this is safe
     * to call on every app start. Never calls `deleteNotificationChannel`
     * anywhere in this codebase: recreating a channel to change its
     * settings would silently override a user's own per-channel choice,
     * which Android explicitly warns against.
     */
    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService<NotificationManager>() ?: return
        ALL.forEach { spec ->
            val channel = NotificationChannel(spec.id, context.getString(spec.nameRes), spec.importance).apply {
                description = context.getString(spec.descriptionRes)
                enableVibration(spec.enableVibration)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * Allowlisted `AppNotification.type` -> channel mapping (see
     * [NotificationTypes] for the 12 known values). An unknown/unrecognized
     * type falls back to [NotificationChannelIds.ACCOUNT_SECURITY] — the
     * highest-visibility channel — rather than being silently dropped, since
     * an unrecognized type is more likely a forward-compatibility gap than
     * something safe to hide.
     */
    fun notificationTypeToChannelId(type: String): String = when (type) {
        NotificationTypes.EVENT_REMINDER -> NotificationChannelIds.EVENT_REMINDERS
        NotificationTypes.EVENT_UPDATED, NotificationTypes.EVENT_CANCELLED -> NotificationChannelIds.EVENT_UPDATES
        NotificationTypes.SPECIAL_EXPIRING -> NotificationChannelIds.SPECIALS
        NotificationTypes.WEEKEND_RECOMMENDATION -> NotificationChannelIds.WEEKEND_RECOMMENDATIONS
        NotificationTypes.BUZZ_REPLY, NotificationTypes.BUZZ_REACTION -> NotificationChannelIds.BUZZ
        NotificationTypes.BUSINESS_VERIFICATION, NotificationTypes.BUSINESS_POST_EXPIRING -> NotificationChannelIds.BUSINESS_UPDATES
        NotificationTypes.TRIP_REMINDER -> NotificationChannelIds.TRIP_REMINDERS
        NotificationTypes.DATA_EXPORT_READY, NotificationTypes.ACCOUNT_DELETION_UPDATE -> NotificationChannelIds.ACCOUNT_SECURITY
        else -> NotificationChannelIds.ACCOUNT_SECURITY
    }
}
