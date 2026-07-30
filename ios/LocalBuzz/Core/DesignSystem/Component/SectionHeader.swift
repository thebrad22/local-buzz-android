import SwiftUI

/// Header for a horizontally-scrolling card rail (title, optional subtitle,
/// optional "See all" action) — ported from
/// `core/designsystem/component/SectionHeader.kt`.
struct SectionHeader: View {
    let title: String
    var subtitle: String?
    var seeAllLabel: String?
    var onSeeAllClick: (() -> Void)?

    var body: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 0) {
                Text(title)
                    .font(LocalBuzzTextStyles.titleMedium)
                if let subtitle {
                    Text(subtitle)
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
            }
            Spacer()
            if let seeAllLabel, let onSeeAllClick {
                Button(seeAllLabel, action: onSeeAllClick)
                    .font(LocalBuzzTextStyles.labelLarge)
            }
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
    }
}

#Preview {
    SectionHeader(title: "Recommended near you", seeAllLabel: "See all", onSeeAllClick: {})
}
