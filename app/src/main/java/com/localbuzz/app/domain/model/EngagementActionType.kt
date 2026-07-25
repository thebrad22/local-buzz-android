package com.localbuzz.app.domain.model

/**
 * The protected, business-facing engagement actions Chunk 6 records via the
 * `recordEngagement` callable into `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}`
 * aggregate counters — distinct from `core.firebase.AnalyticsLogger`'s
 * client-side Firebase Analytics product events (`ENGAGEMENT_ANALYTICS.md`).
 * [value] is the exact wire string sent to the callable and matched by its
 * Zod schema — changing a value here is a breaking change to that contract.
 */
enum class EngagementActionType(val value: String) {
    DETAIL_VIEW("detail_view"),
    SAVE("save"),
    UNSAVE("unsave"),
    SHARE("share"),
    DIRECTIONS("directions"),
    CALENDAR_OPEN("calendar_open"),
    TICKET_OPEN("ticket_open"),
    SOURCE_OPEN("source_open"),
    OFFER_OPEN("offer_open"),
    COUPON_COPY("coupon_copy"),
    PHONE_OPEN("phone_open"),
    WEBSITE_OPEN("website_open"),
    SOCIAL_OPEN("social_open"),
    REPORT_SUBMITTED("report_submitted"),
}
