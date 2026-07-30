import SwiftUI

/// Every action a card in a feed section can trigger, grouped so a screen
/// builds this bag once instead of threading 7 closures through every call
/// site. Mirrors Android's `feature.home.component.FeedItemCallbacks`.
struct FeedItemCallbacks {
    let onOpen: (FeedItem) -> Void
    let onToggleSave: (FeedItem) -> Void
    let onShare: (FeedItem) -> Void
    let onDirections: (FeedItem) -> Void
    let onReport: (FeedItem) -> Void
    let onCallBusiness: (FeedItem.BusinessItem) -> Void
    let onOpenWebsite: (FeedItem.BusinessItem) -> Void
}

private let newBusinessWindowDays: Double = 60

/// Dispatches a `FeedItem` to the matching reusable card. Mirrors Android's
/// `feature.home.component.FeedItemCard`.
struct FeedItemCard: View {
    let item: FeedItem
    let isSaved: Bool
    let zone: TimeZone
    let now: Date
    let callbacks: FeedItemCallbacks
    var width: CGFloat?

    var body: some View {
        switch item {
        case .event(let eventItem):
            EventCard(
                event: eventItem.event,
                distanceMiles: eventItem.distanceMiles,
                isSaved: isSaved,
                actions: DiscoveryCardActions(
                    onOpen: { callbacks.onOpen(item) },
                    onToggleSave: { callbacks.onToggleSave(item) },
                    onShare: { callbacks.onShare(item) },
                    onDirections: { callbacks.onDirections(item) },
                    onReport: { callbacks.onReport(item) }
                ),
                width: width,
                zone: zone
            )
        case .special(let specialItem):
            SpecialCard(
                special: specialItem.special,
                businessName: specialItem.businessName,
                distanceMiles: specialItem.distanceMiles,
                isSaved: isSaved,
                isBusinessVerified: specialItem.isBusinessVerified,
                actions: DiscoveryCardActions(
                    onOpen: { callbacks.onOpen(item) },
                    onToggleSave: { callbacks.onToggleSave(item) },
                    onShare: { callbacks.onShare(item) },
                    onDirections: { callbacks.onDirections(item) },
                    onReport: { callbacks.onReport(item) }
                ),
                width: width,
                now: now,
                zone: zone
            )
        case .business(let businessItem):
            let openState = BusinessHoursCalculator.currentState(businessItem.business.hours, now: now)
            let isNew = businessItem.business.createdAt.map { now.timeIntervalSince($0) / 86400.0 <= newBusinessWindowDays } ?? false
            BusinessCard(
                business: businessItem.business,
                distanceMiles: businessItem.distanceMiles,
                isSaved: isSaved,
                isNew: isNew,
                // Active event/special counts aren't computed this chunk —
                // doing so would require an extra per-business query per
                // card; documented as a known limitation (matches Android).
                activeEventsCount: nil,
                activeSpecialsCount: nil,
                openState: openState,
                actions: BusinessCardActions(
                    onOpen: { callbacks.onOpen(item) },
                    onToggleSave: { callbacks.onToggleSave(item) },
                    onShare: { callbacks.onShare(item) },
                    onDirections: { callbacks.onDirections(item) },
                    onCall: (businessItem.business.phone?.isEmpty == false) ? { callbacks.onCallBusiness(businessItem) } : nil,
                    onWebsite: (businessItem.business.websiteUrl?.isEmpty == false) ? { callbacks.onOpenWebsite(businessItem) } : nil,
                    onReport: { callbacks.onReport(item) }
                ),
                width: width
            )
        }
    }
}
