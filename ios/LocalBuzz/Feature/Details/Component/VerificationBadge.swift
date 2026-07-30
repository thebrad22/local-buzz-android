import SwiftUI

/// A verification-state pill shared by Event/Special (via
/// `OrganizerBusinessCard`/`SourceInformationCard`) and Business detail's own
/// header. `isVerified` only controls tint/icon — the exact wording per
/// entity type lives with each screen's own status→label mapping
/// (`DETAIL_SCREENS.md`: user-friendly states, never a raw confidence score).
/// Tappable when `onClick` is provided. Mirrors Android's `VerificationBadge`.
struct VerificationBadge: View {
    let label: String
    var isVerified: Bool = true
    var onClick: (() -> Void)?

    private var tint: Color {
        isVerified ? LocalBuzzColors.onPrimaryContainer : LocalBuzzColors.onSurfaceVariant
    }

    private var pill: some View {
        HStack(spacing: LocalBuzzDimens.space4) {
            Image(systemName: isVerified ? LocalBuzzIcons.verified : LocalBuzzIcons.unavailable)
                .font(.system(size: LocalBuzzDimens.iconSizeSmall - 4))
                .foregroundStyle(tint)
            Text(label)
                .font(LocalBuzzTextStyles.labelSmall)
                .foregroundStyle(tint)
        }
        .padding(.horizontal, LocalBuzzDimens.space12)
        .padding(.vertical, LocalBuzzDimens.space4)
        .background(isVerified ? LocalBuzzColors.primaryContainer : LocalBuzzColors.surfaceVariant)
        .clipShape(Capsule())
    }

    var body: some View {
        if let onClick {
            Button(action: onClick) { pill }
                .buttonStyle(.plain)
                .accessibilityAddTraits(.isButton)
        } else {
            pill
        }
    }
}

#Preview {
    HStack {
        VerificationBadge(label: "Verified by business")
        VerificationBadge(label: "Not yet verified", isVerified: false)
    }
}
