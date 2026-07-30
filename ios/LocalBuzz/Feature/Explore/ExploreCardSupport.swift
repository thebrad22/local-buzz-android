import Foundation

let maxMapMarkers = 60

extension FeedItem {
    func entityTypeAndId() -> (SavedItemEntityType, String) {
        switch self {
        case .event(let item): return (.event, item.event.id)
        case .special(let item): return (.special, item.special.id)
        case .business(let item): return (.business, item.business.id)
        }
    }

    func isSaved(_ savedItemIds: Set<String>) -> Bool {
        let (type, id) = entityTypeAndId()
        return savedItemIds.contains(FirestorePaths.savedItemId(type.rawValue, id))
    }
}

/// Builds map markers from the same `FeedItem` list list mode renders —
/// never a separate query. Items with no coordinates (a label-only
/// location) are silently excluded from the map rather than plotted at
/// (0, 0). Mirrors Android's `feature.explore.toMapMarkers`.
extension Array where Element == FeedItem {
    func toMapMarkers(maxMarkers: Int = maxMapMarkers) -> [ExploreMapMarker] {
        compactMap { item -> ExploreMapMarker? in
            let geo: GeoLocation?
            let type: ExploreResultType
            let title: String
            let category: String?
            switch item {
            case .event(let eventItem):
                geo = eventItem.event.geo
                type = .events
                title = eventItem.event.title
                category = eventItem.event.category.rawValue
            case .special(let specialItem):
                geo = specialItem.special.geo
                type = .specials
                title = specialItem.special.title
                category = nil
            case .business(let businessItem):
                geo = businessItem.business.geo
                type = .businesses
                title = businessItem.business.name
                category = businessItem.business.category
            }
            guard let geo else { return nil }
            return ExploreMapMarker(id: item.id, position: geo, type: type, title: title, category: category)
        }
        .prefix(maxMarkers)
        .map { $0 }
    }
}

/// Shared by every screen that renders a `FeedItem` list (landing's
/// Trending rail, Results list mode, Map mode's selected-result card) so
/// save/share/directions/report/call/website wiring is written exactly
/// once. Mirrors Android's `feature.explore.buildExploreFeedItemCallbacks`.
@MainActor
func buildExploreFeedItemCallbacks(
    savedItemIds: Set<String>,
    zone: TimeZone,
    onAction: @escaping (ExploreUiAction) -> Void,
    onOpenEvent: @escaping (String) -> Void,
    onOpenSpecial: @escaping (String) -> Void,
    onOpenBusiness: @escaping (String) -> Void,
    onOpenReport: @escaping (String, String) -> Void
) -> FeedItemCallbacks {
    FeedItemCallbacks(
        onOpen: { item in
            switch item {
            case .event(let e): onOpenEvent(e.event.id)
            case .special(let s): onOpenSpecial(s.special.id)
            case .business(let b): onOpenBusiness(b.business.id)
            }
        },
        onToggleSave: { item in
            let (type, id) = item.entityTypeAndId()
            let savedId = FirestorePaths.savedItemId(type.rawValue, id)
            onAction(savedItemIds.contains(savedId) ? .unsaveItem(type, id) : .saveItem(type, id))
        },
        onShare: { item in
            let text: String
            switch item {
            case .event(let e): text = HomeShareTextBuilder.forEvent(e.event, zone: zone)
            case .special(let s): text = HomeShareTextBuilder.forSpecial(s.special, businessName: s.businessName, zone: zone)
            case .business(let b): text = HomeShareTextBuilder.forBusiness(b.business)
            }
            ExternalIntents.launchShare(text: text)
            onAction(.shareItem(item.entityTypeAndId().0))
        },
        onDirections: { item in
            let geo: GeoLocation?
            let address: Address?
            let label: String
            switch item {
            case .event(let e): geo = e.event.geo; address = e.event.address; label = e.event.title
            case .special(let s): geo = s.special.geo; address = s.special.address; label = s.special.title
            case .business(let b): geo = b.business.geo; address = b.business.address; label = b.business.name
            }
            ExternalIntents.launchDirections(geo: geo, address: address, label: label)
            onAction(.openDirections(item.entityTypeAndId().0))
        },
        onReport: { item in
            let (type, id) = item.entityTypeAndId()
            onOpenReport(type.rawValue, id)
        },
        onCallBusiness: { businessItem in
            if let phone = businessItem.business.phone { ExternalIntents.launchCall(phoneNumber: phone) }
        },
        onOpenWebsite: { businessItem in
            if let website = businessItem.business.websiteUrl { ExternalIntents.launchWebsite(website) }
        }
    )
}
