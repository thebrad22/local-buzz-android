import SwiftUI

/// The standardized Save/Share/Directions/Report row shared by all three
/// detail screens (`DETAIL_SCREENS.md`) — the primary, entity-specific CTAs
/// (Get Tickets, Open Offer, Call, ...) live in each screen's own layout.
/// Mirrors Android's `EngagementActionBar`.
struct EngagementActionBar: View {
    let isSaved: Bool
    let onToggleSave: () -> Void
    let onShare: () -> Void
    var onDirections: (() -> Void)?
    var onReport: (() -> Void)?

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            iconButton(
                isSaved ? LocalBuzzIcons.saved : LocalBuzzIcons.unsaved,
                label: isSaved ? "Unsave" : "Save",
                tint: isSaved ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant,
                action: onToggleSave
            )
            iconButton(LocalBuzzIcons.share, label: "Share", action: onShare)
            if let onDirections {
                iconButton(LocalBuzzIcons.directions, label: "Directions", action: onDirections)
            }
            if let onReport {
                iconButton(LocalBuzzIcons.report, label: "Report", action: onReport)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func iconButton(
        _ systemName: String, label: String, tint: Color = LocalBuzzColors.onSurface, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .foregroundStyle(tint)
                .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
        }
        .accessibilityLabel(label)
    }
}

#Preview {
    EngagementActionBar(isSaved: true, onToggleSave: {}, onShare: {}, onDirections: {}, onReport: {})
}
