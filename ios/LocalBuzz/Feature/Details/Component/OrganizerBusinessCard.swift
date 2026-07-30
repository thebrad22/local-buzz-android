import SwiftUI

/// Event/Special detail's "who's behind this" card. When the parent has a
/// `businessId`, the caller resolves a real `Business` and passes its fields
/// plus `onViewBusiness`; otherwise only `organizerNameFallback` is shown and
/// `onViewBusiness` is omitted — never fabricating a LocalBuzz business
/// association that doesn't exist (`APP_SPEC.md`). Mirrors Android's
/// `OrganizerBusinessCard`.
struct OrganizerBusinessCard: View {
    var businessName: String?
    var businessLogoUrl: String?
    var businessCategory: String?
    var isBusinessVerified: Bool = false
    var organizerNameFallback: String?
    var onViewBusiness: (() -> Void)?

    private var hasBusiness: Bool { !(businessName ?? "").isEmpty }
    private var hasFallback: Bool { !(organizerNameFallback ?? "").isEmpty }

    var body: some View {
        if hasBusiness || hasFallback {
            HStack(spacing: LocalBuzzDimens.space12) {
                if hasBusiness { logo }
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    Text(hasBusiness ? (businessName ?? "") : (organizerNameFallback ?? ""))
                        .font(LocalBuzzTextStyles.titleSmall)
                    if hasBusiness {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if let businessCategory, !businessCategory.isEmpty {
                                Text(businessCategory)
                                    .font(LocalBuzzTextStyles.bodySmall)
                                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                            VerificationBadge(label: isBusinessVerified ? "Verified" : "Unverified", isVerified: isBusinessVerified)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if let onViewBusiness, hasBusiness {
                    SecondaryButton(text: "View Business", onClick: onViewBusiness, fullWidth: false)
                }
            }
            .padding(LocalBuzzDimens.space16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(LocalBuzzColors.surface)
            .clipShape(.localBuzzMedium)
            .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
        }
    }

    @ViewBuilder
    private var logo: some View {
        if let businessLogoUrl, let url = URL(string: businessLogoUrl) {
            AsyncImage(url: url) { image in
                image.resizable().scaledToFill()
            } placeholder: {
                LocalBuzzColors.surfaceVariant
            }
            .frame(width: LocalBuzzDimens.iconSizeLarge, height: LocalBuzzDimens.iconSizeLarge)
            .clipShape(Circle())
            .accessibilityLabel("\(businessName ?? "Business") logo")
        } else {
            Image(systemName: LocalBuzzIcons.business)
                .font(.system(size: LocalBuzzDimens.iconSizeMedium))
                .padding(LocalBuzzDimens.space8)
                .background(LocalBuzzColors.surfaceVariant)
                .clipShape(Circle())
                .accessibilityHidden(true)
        }
    }
}

#Preview {
    OrganizerBusinessCard(businessName: "The Blue Note", businessCategory: "Live Music", isBusinessVerified: true, onViewBusiness: {})
        .padding()
}
