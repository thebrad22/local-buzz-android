package com.localbuzz.app.core.notifications

/** The 8 Android notification channel IDs LocalBuzz creates. IDs are stable
 * strings — never rename an existing one, since Android ties user-level
 * per-channel settings (sound/vibration/importance overrides) to the ID. */
object NotificationChannelIds {
    const val EVENT_REMINDERS = "event_reminders"
    const val EVENT_UPDATES = "event_updates"
    const val SPECIALS = "specials"
    const val WEEKEND_RECOMMENDATIONS = "weekend_recommendations"
    const val BUZZ = "buzz"
    const val BUSINESS_UPDATES = "business_updates"
    const val TRIP_REMINDERS = "trip_reminders"
    const val ACCOUNT_SECURITY = "account_security"
}
