import SwiftUI

/// The 5 standard discovery-card actions, grouped so every card view takes
/// one parameter instead of 5 separate closures. Mirrors Android's
/// `feature.home.component.DiscoveryCardActions`.
struct DiscoveryCardActions {
    let onOpen: () -> Void
    let onToggleSave: () -> Void
    let onShare: () -> Void
    let onDirections: () -> Void
    let onReport: () -> Void
}

/// Visibly labeled, never disguised as an organic card.
struct SponsoredLabel: View {
    var body: some View {
        Text("Sponsored")
            .font(LocalBuzzTextStyles.labelSmall)
            .foregroundStyle(LocalBuzzColors.onSecondaryContainer)
            .padding(.horizontal, LocalBuzzDimens.space8)
            .padding(.vertical, LocalBuzzDimens.space4)
            .background(LocalBuzzColors.secondaryContainer)
            .clipShape(Capsule())
    }
}

struct VerifiedBadge: View {
    var label: String = "Verified"

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space4) {
            Image(systemName: "checkmark.seal.fill")
                .font(.system(size: LocalBuzzDimens.iconSizeSmall))
                .foregroundStyle(LocalBuzzColors.primary)
            Text(label)
                .font(LocalBuzzTextStyles.labelSmall)
                .foregroundStyle(LocalBuzzColors.primary)
        }
    }
}

/// Small rounded month/day date badge (event cards).
struct DateBadge: View {
    let month: String
    let day: String

    var body: some View {
        VStack(spacing: 0) {
            Text(month).font(LocalBuzzTextStyles.labelSmall)
            Text(day).font(LocalBuzzTextStyles.titleMedium)
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, LocalBuzzDimens.space8)
        .padding(.vertical, LocalBuzzDimens.space4)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzSmall)
    }
}

/// Save/unsave toggle — a distinct icon and accessibility label per state.
struct SaveIconButton: View {
    let isSaved: Bool
    let onToggle: () -> Void
    var itemLabel: String = "item"

    var body: some View {
        Button(action: onToggle) {
            Image(systemName: isSaved ? "bookmark.fill" : "bookmark")
                .foregroundStyle(isSaved ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
        }
        .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
        .accessibilityLabel(isSaved ? "Unsave \(itemLabel)" : "Save \(itemLabel)")
    }
}

/// Overflow menu shared by every card: Share, Directions, Report.
struct CardOverflowMenu: View {
    let onShare: () -> Void
    let onDirections: () -> Void
    let onReport: () -> Void

    var body: some View {
        Menu {
            Button("Share", systemImage: "square.and.arrow.up", action: onShare)
            Button("Directions", systemImage: "arrow.triangle.turn.up.right.diamond.fill", action: onDirections)
            Button("Report", systemImage: "flag.fill", role: .destructive, action: onReport)
        } label: {
            Image(systemName: "ellipsis")
                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
        }
        .accessibilityLabel("More actions")
    }
}

/// Status label shown when a card can't be opened normally — cancelled
/// events, expired specials — never conveyed by color alone (paired with
/// visible text everywhere it's used).
struct StatusLabel: View {
    let text: String

    var body: some View {
        Text(text)
            .font(LocalBuzzTextStyles.labelSmall)
            .foregroundStyle(LocalBuzzColors.onErrorContainer)
            .padding(.horizontal, LocalBuzzDimens.space8)
            .padding(.vertical, LocalBuzzDimens.space4)
            .background(LocalBuzzColors.errorContainer)
            .clipShape(Capsule())
    }
}
