package com.localbuzz.app.core.notifications

/**
 * The 12 allowlisted `AppNotification.type` string values this app knows how
 * to route/channel — the single source of truth both
 * [NotificationChannels.notificationTypeToChannelId] and
 * [NotificationDeepLinkResolver] switch on. There is no shared enum across
 * Kotlin (this app) and TypeScript (`functions/`, a separate chunk agent's
 * ownership) — the Functions side must write these *exact* string values
 * into `AppNotification.type` when creating notification documents. This is
 * a contract by convention, not by type system; see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
 */
object NotificationTypes {
    const val EVENT_REMINDER = "event_reminder"
    const val EVENT_UPDATED = "event_updated"
    const val EVENT_CANCELLED = "event_cancelled"
    const val SPECIAL_EXPIRING = "special_expiring"
    const val WEEKEND_RECOMMENDATION = "weekend_recommendation"
    const val BUZZ_REPLY = "buzz_reply"
    const val BUZZ_REACTION = "buzz_reaction"
    const val BUSINESS_VERIFICATION = "business_verification"
    const val BUSINESS_POST_EXPIRING = "business_post_expiring"
    const val TRIP_REMINDER = "trip_reminder"
    const val DATA_EXPORT_READY = "data_export_ready"
    const val ACCOUNT_DELETION_UPDATE = "account_deletion_update"

    /** Every known type, for validation/allowlist checks. */
    val ALL: Set<String> = setOf(
        EVENT_REMINDER, EVENT_UPDATED, EVENT_CANCELLED, SPECIAL_EXPIRING,
        WEEKEND_RECOMMENDATION, BUZZ_REPLY, BUZZ_REACTION, BUSINESS_VERIFICATION,
        BUSINESS_POST_EXPIRING, TRIP_REMINDER, DATA_EXPORT_READY, ACCOUNT_DELETION_UPDATE,
    )
}
