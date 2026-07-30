import SwiftUI

/// Shared venue/address/distance/directions card for Event and Special
/// detail (`APP_SPEC.md`). Never displays raw latitude/longitude — only
/// already-formatted `addressLine`/`distanceText`. `onDirections` is only
/// offered when the caller has coordinates or an address; otherwise this card
/// shows `noLocationMessage` instead of a broken action. Mirrors Android's
/// `LocationInformationCard`.
struct LocationInformationCard: View {
    let venueName: String?
    let addressLine: String?
    let distanceText: String?
    var onDirections: (() -> Void)?
    var onCopyAddress: (() -> Void)?
    var noLocationMessage: String = "Location details are unavailable for this listing."

    private var hasLocationText: Bool {
        !(venueName ?? "").isEmpty || !(addressLine ?? "").isEmpty
    }

    var body: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            if !hasLocationText {
                Text(noLocationMessage)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            } else {
                if let venueName, !venueName.isEmpty {
                    Text(venueName).font(LocalBuzzTextStyles.titleSmall)
                }
                if let addressLine, !addressLine.isEmpty {
                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(addressLine)
                            .font(LocalBuzzTextStyles.bodyMedium)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        if let onCopyAddress {
                            Button(action: onCopyAddress) {
                                Image(systemName: LocalBuzzIcons.copy)
                                    .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
                            }
                            .accessibilityLabel("Copy address")
                        }
                    }
                }
                if let distanceText, !distanceText.isEmpty {
                    Text(distanceText)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                if let onDirections {
                    SecondaryButton(text: "Directions", onClick: onDirections, fullWidth: false, icon: LocalBuzzIcons.directions)
                }
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }
}

#Preview {
    LocationInformationCard(venueName: "The Blue Note", addressLine: "123 Main St, Austin, TX", distanceText: "1.2 mi away", onDirections: {}, onCopyAddress: {})
        .padding()
}
