import SwiftUI

/// Reusable Special card. Mirrors Android's `feature.home.component.SpecialCard`.
struct SpecialCard: View {
    let special: Special
    let businessName: String?
    let distanceMiles: Double
    let isSaved: Bool
    let isBusinessVerified: Bool
    let actions: DiscoveryCardActions
    var width: CGFloat?
    var now: Date = Date()
    var zone: TimeZone = .current

    var body: some View {
        let price = SpecialPriceFormatter.format(originalPrice: special.originalPrice, offerPrice: special.offerPrice, currencyCode: special.currency)
        let distanceLabel = DistanceFormatter.format(distanceMiles)
        let expirationLabel = HomeDateTimeFormatter.expirationLabel(expiresAt: special.expiresAt, now: now, zone: zone)
        let isExpired = expirationLabel == "Expired"
        let displayBusinessName = businessName ?? "Local business"

        Button(action: actions.onOpen) {
            VStack(alignment: .leading, spacing: 0) {
                ZStack(alignment: .topTrailing) {
                    AsyncImageCard(contentDescription: special.title, imageUrl: special.imageUrl.flatMap { URL(string: $0) })
                    if special.sponsored {
                        SponsoredLabel().padding(LocalBuzzDimens.space8)
                    }
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 0) {
                            Text(displayBusinessName).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            Text(special.title).font(LocalBuzzTextStyles.titleSmall).lineLimit(2)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        SaveIconButton(isSaved: isSaved, onToggle: actions.onToggleSave, itemLabel: "special")
                        CardOverflowMenu(onShare: actions.onShare, onDirections: actions.onDirections, onReport: actions.onReport)
                    }

                    if price.hasPriceInfo {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if let originalText = price.originalPriceText {
                                Text(originalText).font(LocalBuzzTextStyles.bodySmall).strikethrough().foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                            if let offerText = price.offerPriceText {
                                Text(offerText).font(LocalBuzzTextStyles.titleSmall).foregroundStyle(LocalBuzzColors.primary)
                            }
                            if let discountLabel = price.discountLabel {
                                Text(discountLabel).font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.primary)
                            }
                        }
                    } else {
                        Text("Special offer").font(LocalBuzzTextStyles.bodySmall)
                    }

                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(expirationLabel).foregroundStyle(isExpired ? LocalBuzzColors.error : LocalBuzzColors.onSurfaceVariant)
                        Text("•")
                        Text(distanceLabel)
                    }
                    .font(LocalBuzzTextStyles.bodySmall)

                    if isBusinessVerified {
                        VerifiedBadge(label: "Verified business").padding(.top, LocalBuzzDimens.space4)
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
        .accessibilityLabel(accessibilityDescription(price: price, expirationLabel: expirationLabel, distanceLabel: distanceLabel, displayBusinessName: displayBusinessName))
    }

    private func accessibilityDescription(price: SpecialPriceDisplay, expirationLabel: String, distanceLabel: String, displayBusinessName: String) -> String {
        var parts = [special.title, displayBusinessName]
        if price.hasPriceInfo {
            if let offer = price.offerPriceText { parts.append(offer) }
            if let discount = price.discountLabel { parts.append(discount) }
        }
        parts.append(expirationLabel)
        parts.append(distanceLabel)
        if special.sponsored { parts.append("Sponsored") }
        if isBusinessVerified { parts.append("Verified business") }
        parts.append(isSaved ? "Saved" : "Not saved")
        return parts.joined(separator: ", ")
    }
}
