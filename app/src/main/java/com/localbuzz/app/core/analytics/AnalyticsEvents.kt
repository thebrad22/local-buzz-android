package com.localbuzz.app.core.analytics

/**
 * The complete, closed set of analytics events this app ever logs —
 * mirrors `functions/src/contracts/analytics/schemas.ts`'s
 * `ANALYTICS_EVENT_NAMES` exactly (same 19 names; kept in sync only by
 * both quoting the same literal strings, no shared code across the
 * TS/Kotlin boundary). Each event is a typed data class so a call site can
 * only ever attach the specific safe params that event supports — there is
 * no generic `logEvent(name: String, params: Map<String, String>)` entry
 * point left open to feature code (that raw shape still exists on
 * `core.firebase.AnalyticsLogger`, but `PrivacyAnalyticsLogger` is the only
 * thing allowed to call it, and only from [toBundle] below).
 */
sealed class AnalyticsEvent(val name: String) {
    abstract fun params(): Map<String, String>

    data object OnboardingCompleted : AnalyticsEvent("onboarding_completed") {
        override fun params() = emptyMap<String, String>()
    }

    data class LocationSelected(val method: String) : AnalyticsEvent("location_selected") {
        override fun params() = mapOf("method" to method)
    }

    data class FeedItemViewed(val entityType: String, val category: String?, val sponsored: Boolean) :
        AnalyticsEvent("feed_item_viewed") {
        override fun params() = buildMap {
            put("entityType", entityType)
            category?.let { put("category", it) }
            put("sponsored", sponsored.toString())
        }
    }

    data class EventSaved(val entityType: String) : AnalyticsEvent("event_saved") {
        override fun params() = mapOf("entityType" to entityType)
    }

    data class EventShared(val entityType: String) : AnalyticsEvent("event_shared") {
        override fun params() = mapOf("entityType" to entityType)
    }

    data class DirectionsOpened(val entityType: String, val distanceBucket: String?) : AnalyticsEvent("directions_opened") {
        override fun params() = buildMap {
            put("entityType", entityType)
            distanceBucket?.let { put("distanceBucket", it) }
        }
    }

    data object SpecialOfferOpened : AnalyticsEvent("special_offer_opened") {
        override fun params() = emptyMap<String, String>()
    }

    data class SearchSubmitted(val category: String?, val resultCount: Int) : AnalyticsEvent("search_submitted") {
        override fun params() = buildMap {
            category?.let { put("category", it) }
            put("resultCount", resultCount.toString())
        }
    }

    data object TripCreated : AnalyticsEvent("trip_created") {
        override fun params() = emptyMap<String, String>()
    }

    data class ExternalEventSaved(val source: String) : AnalyticsEvent("external_event_saved") {
        override fun params() = mapOf("source" to source)
    }

    data object OptimizationAccepted : AnalyticsEvent("optimization_accepted") {
        override fun params() = emptyMap<String, String>()
    }

    data object BusinessRegistered : AnalyticsEvent("business_registered") {
        override fun params() = emptyMap<String, String>()
    }

    data class ContentPublished(val entityType: String) : AnalyticsEvent("content_published") {
        override fun params() = mapOf("entityType" to entityType)
    }

    data object BuzzMessageSent : AnalyticsEvent("buzz_message_sent") {
        override fun params() = emptyMap<String, String>()
    }

    data class PaywallViewed(val screen: String?) : AnalyticsEvent("paywall_viewed") {
        override fun params() = buildMap { screen?.let { put("screen", it) } }
    }

    data class PurchaseOutcome(val outcome: String) : AnalyticsEvent("purchase_outcome") {
        override fun params() = mapOf("outcome" to outcome)
    }

    data class NotificationOpened(val category: String?) : AnalyticsEvent("notification_opened") {
        override fun params() = buildMap { category?.let { put("category", it) } }
    }

    data object DataExportRequested : AnalyticsEvent("data_export_requested") {
        override fun params() = emptyMap<String, String>()
    }

    data object AccountDeletionRequested : AnalyticsEvent("account_deletion_requested") {
        override fun params() = emptyMap<String, String>()
    }
}
