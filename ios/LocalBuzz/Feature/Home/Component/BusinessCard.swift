import SwiftUI

/// [onCall]/[onWebsite] are nil when the business has no phone/website on
/// file, in which case that menu item is omitted entirely.
struct BusinessCardActions {
    let onOpen: () -> Void
    let onToggleSave: () -> Void
    let onShare: () -> Void
    let onDirections: () -> Void
    let onCall: (() -> Void)?
    let onWebsite: (() -> Void)?
    let onReport: () -> Void
}

/// Reusable Business card. Mirrors Android's `feature.home.component.BusinessCard`.
struct BusinessCard: View {
    let business: Business
    let distanceMiles: Double
    let isSaved: Bool
    let isNew: Bool
    let activeEventsCount: Int?
    let activeSpecialsCount: Int?
    let openState: BusinessOpenState
    let actions: BusinessCardActions
    var width: CGFloat?

    var body: some View {
        let isVerified = business.verificationStatus == .verified
        let distanceLabel = DistanceFormatter.format(distanceMiles)
        let openLabel: String = {
            switch openState {
            case .open: return "Open now"
            case .closed: return "Closed"
            case .hoursUnavailable: return "Hours unavailable"
            }
        }()

        Button(action: actions.onOpen) {
            VStack(alignment: .leading, spacing: 0) {
                AsyncImageCard(
                    contentDescription: business.name,
                    imageUrl: (business.coverImageUrl ?? business.logoUrl).flatMap { URL(string: $0) },
                    placeholderIcon: HomeCategoryIcon.forBusiness(category: business.category),
                    accent: HomeCategoryIcon.accentForBusiness(category: business.category)
                )

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 0) {
                            Text(business.name).font(LocalBuzzTextStyles.titleSmall).lineLimit(2)
                            Text(business.category).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        SaveIconButton(isSaved: isSaved, onToggle: actions.onToggleSave, itemLabel: "business")
                        overflowMenu
                    }

                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(distanceLabel)
                        Text("•")
                        Text(openLabel).foregroundStyle(openState == .open ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
                    }
                    .font(LocalBuzzTextStyles.bodySmall)

                    if (activeEventsCount ?? 0) > 0 || (activeSpecialsCount ?? 0) > 0 {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if let count = activeEventsCount, count > 0 {
                                Text("\(count) active event\(count == 1 ? "" : "s")")
                            }
                            if let count = activeSpecialsCount, count > 0 {
                                Text("\(count) active special\(count == 1 ? "" : "s")")
                            }
                        }
                        .font(LocalBuzzTextStyles.bodySmall)
                    }

                    if isVerified || isNew {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if isVerified { VerifiedBadge() }
                            if isNew {
                                Text("New on LocalBuzz").font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.secondary)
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
        .accessibilityLabel(accessibilityDescription(isVerified: isVerified, openLabel: openLabel, distanceLabel: distanceLabel))
    }

    private var overflowMenu: some View {
        Menu {
            Button("Share", systemImage: "square.and.arrow.up", action: actions.onShare)
            Button("Directions", systemImage: "arrow.triangle.turn.up.right.diamond.fill", action: actions.onDirections)
            if let onCall = actions.onCall {
                Button("Call", systemImage: "phone.fill", action: onCall)
            }
            if let onWebsite = actions.onWebsite {
                Button("Website", systemImage: "globe", action: onWebsite)
            }
            Button("Report", systemImage: "flag.fill", role: .destructive, action: actions.onReport)
        } label: {
            Image(systemName: "ellipsis")
                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
        }
        .accessibilityLabel("More actions")
    }

    private func accessibilityDescription(isVerified: Bool, openLabel: String, distanceLabel: String) -> String {
        var parts = [business.name, business.category, distanceLabel, openLabel]
        if isVerified { parts.append("Verified") }
        if isNew { parts.append("New on LocalBuzz") }
        if let count = activeEventsCount, count > 0 { parts.append("\(count) active events") }
        if let count = activeSpecialsCount, count > 0 { parts.append("\(count) active specials") }
        parts.append(isSaved ? "Saved" : "Not saved")
        return parts.joined(separator: ", ")
    }
}
