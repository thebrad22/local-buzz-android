import SwiftUI

/// Mirrors Android's `DiscoveredBusinessCard`.
struct DiscoveredBusinessCard: View {
    let candidate: DiscoveredBusinessCandidate
    let onViewDetails: () -> Void
    let onClaim: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            AsyncImageCard(
                contentDescription: candidate.name,
                placeholderIcon: BusinessDiscoveryDisplay.categoryIcon(candidate.category),
                accent: BusinessDiscoveryDisplay.categoryAccent(candidate.category)
            )
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                Text(candidate.name).font(LocalBuzzTextStyles.titleMedium).lineLimit(2).truncationMode(.tail)
                if let address = candidate.address {
                    Text(address).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                if let category = candidate.category {
                    Text(BusinessDiscoveryDisplay.categoryDisplayName(category))
                        .font(LocalBuzzTextStyles.label)
                        .padding(.horizontal, LocalBuzzDimens.space12)
                        .padding(.vertical, LocalBuzzDimens.space4)
                        .background(LocalBuzzColors.surfaceVariant)
                        .clipShape(Capsule())
                }
                if let openState = BusinessDiscoveryDisplay.openStateLabel(candidate.hours) {
                    Text(openState).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                HStack(spacing: LocalBuzzDimens.space4) {
                    Image(systemName: "arrow.up.right.square").accessibilityHidden(true)
                    Text("\(BusinessDiscoveryStrings.informationFromSource): \(candidate.sourceName)")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                let status = candidate.verificationStatus.statusText
                Text(status.text)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(status.isPositive ? LocalBuzzColors.onSurfaceVariant : LocalBuzzColors.error)
                HStack(spacing: LocalBuzzDimens.space8) {
                    SecondaryButton(text: "View Details", onClick: onViewDetails)
                    PrimaryButton(text: "Claim this business", onClick: onClaim)
                }
                .padding(.top, LocalBuzzDimens.space8)
            }
            .padding(LocalBuzzDimens.space16)
        }
        .background(LocalBuzzColors.surfaceVariant.opacity(0.4))
        .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium))
    }
}
