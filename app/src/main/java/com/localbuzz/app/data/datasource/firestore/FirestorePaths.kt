package com.localbuzz.app.data.datasource.firestore

/**
 * Single source of truth for every Firestore collection/document path.
 * Repository implementations build references through this object instead
 * of inlining path strings — keeps paths in sync with `firestore.rules` and
 * `firestore.indexes.json`, and with `DATA_MODEL.md`'s collection tree.
 */
object FirestorePaths {
    const val USERS = "users"
    const val PRIVATE_SUBCOLLECTION = "private"
    const val PRIVATE_PROFILE_DOC = "profile"
    const val PUBLIC_PROFILES = "publicProfiles"
    const val BUSINESSES = "businesses"
    const val BUSINESS_VERIFICATION_REQUESTS = "businessVerificationRequests"
    const val EVENTS = "events"
    const val SPECIALS = "specials"
    const val SAVED_ITEMS_SUBCOLLECTION = "savedItems"
    const val BUZZ_CHANNELS = "buzzChannels"
    const val BUZZ_MESSAGES_SUBCOLLECTION = "messages"
    const val TRIPS = "trips"
    const val TRIP_ITEMS_SUBCOLLECTION = "items"
    const val ENTITLEMENTS = "entitlements"
    const val REPORTS = "reports"
    const val BLOCKS = "blocks"
    const val BLOCKED_USERS_SUBCOLLECTION = "blockedUsers"
    const val NOTIFICATIONS = "notifications"
    const val NOTIFICATION_ITEMS_SUBCOLLECTION = "items"
    const val FCM_TOKENS = "fcmTokens"
    const val FCM_TOKEN_TOKENS_SUBCOLLECTION = "tokens"
    const val APP_CONFIG = "appConfig"
    const val EXTERNAL_SEARCH_CACHE = "externalSearchCache"
    const val AI_USAGE = "aiUsage"
    const val AI_USAGE_DAYS_SUBCOLLECTION = "days"
    const val MODERATION_QUEUE = "moderationQueue"
    const val ANALYTICS_DAILY = "analyticsDaily"
    const val ADMIN_AUDIT_LOGS = "adminAuditLogs"
    const val FEEDBACK = "feedback"
    const val DATA_EXPORT_REQUESTS = "dataExportRequests"
    const val ACCOUNT_DELETION_REQUESTS = "accountDeletionRequests"

    fun userDoc(uid: String) = "$USERS/$uid"
    fun privateProfileDoc(uid: String) = "$USERS/$uid/$PRIVATE_SUBCOLLECTION/$PRIVATE_PROFILE_DOC"
    fun publicProfileDoc(uid: String) = "$PUBLIC_PROFILES/$uid"
    fun businessDoc(businessId: String) = "$BUSINESSES/$businessId"
    fun businessVerificationRequestDoc(requestId: String) = "$BUSINESS_VERIFICATION_REQUESTS/$requestId"
    fun eventDoc(eventId: String) = "$EVENTS/$eventId"
    fun specialDoc(specialId: String) = "$SPECIALS/$specialId"
    fun savedItemDoc(uid: String, savedItemId: String) = "$USERS/$uid/$SAVED_ITEMS_SUBCOLLECTION/$savedItemId"
    fun buzzChannelDoc(channelId: String) = "$BUZZ_CHANNELS/$channelId"
    fun buzzMessageDoc(channelId: String, messageId: String) =
        "$BUZZ_CHANNELS/$channelId/$BUZZ_MESSAGES_SUBCOLLECTION/$messageId"
    fun tripDoc(tripId: String) = "$TRIPS/$tripId"
    fun tripItemDoc(tripId: String, itemId: String) = "$TRIPS/$tripId/$TRIP_ITEMS_SUBCOLLECTION/$itemId"
    fun entitlementDoc(uid: String) = "$ENTITLEMENTS/$uid"
    fun reportDoc(reportId: String) = "$REPORTS/$reportId"
    fun blockedUserDoc(uid: String, blockedUid: String) = "$BLOCKS/$uid/$BLOCKED_USERS_SUBCOLLECTION/$blockedUid"
    fun notificationDoc(uid: String, notificationId: String) =
        "$NOTIFICATIONS/$uid/$NOTIFICATION_ITEMS_SUBCOLLECTION/$notificationId"
    fun fcmTokenDoc(uid: String, tokenId: String) = "$FCM_TOKENS/$uid/$FCM_TOKEN_TOKENS_SUBCOLLECTION/$tokenId"
    fun appConfigDoc(documentId: String) = "$APP_CONFIG/$documentId"

    /**
     * Deterministic saved-item document ID — prevents duplicate saves for
     * the same entity (see `DATA_MODEL.md`).
     */
    fun savedItemId(entityType: String, entityId: String) = "${entityType}_$entityId"
}
