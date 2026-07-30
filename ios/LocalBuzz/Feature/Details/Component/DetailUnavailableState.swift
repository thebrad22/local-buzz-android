import SwiftUI

/// A genuinely different state from `ErrorState` (a retryable failure) or
/// `EmptyState` (a query with no results): this specific document is gone,
/// was never published, or the signed-in user can't see it — retrying would
/// fail the same way (`DETAIL_SCREENS.md`). Mirrors Android's
/// `DetailUnavailableState`.
struct DetailUnavailableState: View {
    var title: String = "This item is no longer available"
    var description: String = "It may have been removed, or you may not have permission to view it."
    var primaryActionLabel: String?
    var onPrimaryAction: (() -> Void)?

    var body: some View {
        EmptyState(
            title: title,
            description: description,
            icon: LocalBuzzIcons.unavailable,
            primaryActionLabel: primaryActionLabel,
            onPrimaryAction: onPrimaryAction
        )
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding(LocalBuzzDimens.space16)
    }
}

#Preview {
    DetailUnavailableState(primaryActionLabel: "Remove from saved", onPrimaryAction: {})
}
