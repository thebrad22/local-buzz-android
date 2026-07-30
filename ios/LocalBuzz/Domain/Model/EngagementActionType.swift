import Foundation

/// The protected, business-facing engagement actions recorded via the
/// `recordEngagement` callable into `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}`
/// aggregate counters (`ENGAGEMENT_ANALYTICS.md`) — distinct from
/// `AnalyticsLogger`'s client-side Firebase Analytics product events.
/// `rawValue` is the exact wire string the callable's Zod schema matches —
/// changing a value here is a breaking change to that contract. Mirrors
/// Android's `EngagementActionType`.
enum EngagementActionType: String {
    case detailView = "detail_view"
    case save
    case unsave
    case share
    case directions
    case calendarOpen = "calendar_open"
    case ticketOpen = "ticket_open"
    case sourceOpen = "source_open"
    case offerOpen = "offer_open"
    case couponCopy = "coupon_copy"
    case phoneOpen = "phone_open"
    case websiteOpen = "website_open"
    case socialOpen = "social_open"
    case reportSubmitted = "report_submitted"
}
