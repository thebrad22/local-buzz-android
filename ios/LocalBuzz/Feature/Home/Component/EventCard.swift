import SwiftUI

/// Reusable Event card — every field, state, and action APP_SPEC.md's
/// "Reusable Event card" section lists. Used both in horizontal rails (fixed
/// width) and full-width "See all" lists; the caller controls layout via
/// `width`. Mirrors Android's `feature.home.component.EventCard`.
struct EventCard: View {
    let event: Event
    let distanceMiles: Double
    let isSaved: Bool
    let actions: DiscoveryCardActions
    var width: CGFloat?
    var zone: TimeZone = .current

    var body: some View {
        let isCancelled = event.status == .cancelled
        let isExpired = event.status == .expired
        let isVerified = verifiedEventStatuses.contains(event.verificationStatus)
        let sourceLabel = SourceTypeDisplay.label(event.sourceType)
        let costLabel = EventCostFormatter.format(event.cost)
        let distanceLabel = DistanceFormatter.format(distanceMiles)
        let badge = HomeDateTimeFormatter.dateBadge(startAt: event.startAt, zone: zone)

        Button(action: actions.onOpen) {
            VStack(alignment: .leading, spacing: 0) {
                ZStack(alignment: .topLeading) {
                    AsyncImageCard(
                        contentDescription: event.title,
                        imageUrl: event.imageUrl.flatMap { URL(string: $0) },
                        placeholderIcon: HomeCategoryIcon.forEventCategory(event.category),
                        accent: HomeCategoryIcon.accentForEventCategory(event.category)
                    )
                    DateBadge(month: badge.month, day: badge.day)
                        .padding(LocalBuzzDimens.space8)
                    if event.sponsored {
                        HStack {
                            Spacer()
                            SponsoredLabel()
                        }
                        .padding(LocalBuzzDimens.space8)
                    }
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    HStack(alignment: .top) {
                        Text(event.title)
                            .font(LocalBuzzTextStyles.titleSmall)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        SaveIconButton(isSaved: isSaved, onToggle: actions.onToggleSave, itemLabel: "event")
                        CardOverflowMenu(onShare: actions.onShare, onDirections: actions.onDirections, onReport: actions.onReport)
                    }
                    if let organizer = event.organizerName, !organizer.isEmpty {
                        Text(organizer).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                    Text(EventCategoryDisplay.label(event.category))
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    Text(HomeDateTimeFormatter.startDateTime(startAt: event.startAt, zone: zone))
                        .font(LocalBuzzTextStyles.bodySmall)
                    if let venue = event.venueName, !venue.isEmpty {
                        Text(venue).font(LocalBuzzTextStyles.bodySmall)
                    }
                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(distanceLabel)
                        Text("•")
                        Text(costLabel)
                    }
                    .font(LocalBuzzTextStyles.bodySmall)

                    if isCancelled || isExpired || isVerified || sourceLabel != nil {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if isCancelled { StatusLabel(text: "Cancelled") }
                            if isExpired { StatusLabel(text: "Expired") }
                            if isVerified { VerifiedBadge() }
                            if let sourceLabel {
                                Text(sourceLabel).font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                        }
                        .padding(.top, LocalBuzzDimens.space4)
                    }
                }
                .padding(LocalBuzzDimens.space12)
            }
        }
        .buttonStyle(.plain)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .frame(width: width)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(accessibilityDescription(isCancelled: isCancelled, isExpired: isExpired, isVerified: isVerified, distanceLabel: distanceLabel, costLabel: costLabel))
    }

    private func accessibilityDescription(isCancelled: Bool, isExpired: Bool, isVerified: Bool, distanceLabel: String, costLabel: String) -> String {
        var parts = [event.title, EventCategoryDisplay.label(event.category), HomeDateTimeFormatter.startDateTime(startAt: event.startAt, zone: zone), distanceLabel, costLabel]
        if event.sponsored { parts.append("Sponsored") }
        if isVerified { parts.append("Verified") }
        if isCancelled { parts.append("Cancelled") }
        if isExpired { parts.append("Expired") }
        parts.append(isSaved ? "Saved" : "Not saved")
        return parts.joined(separator: ", ")
    }
}
