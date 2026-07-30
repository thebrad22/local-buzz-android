import SwiftUI

/// Standard "nothing here yet" state — ported from
/// `core/designsystem/component/EmptyState.kt`: icon placeholder, title,
/// explanation, a primary action, and an optional secondary action.
struct EmptyState: View {
    let title: String
    let description: String
    var icon: String = LocalBuzzIcons.emptyInbox
    var primaryActionLabel: String?
    var onPrimaryAction: (() -> Void)?
    var secondaryActionLabel: String?
    var onSecondaryAction: (() -> Void)?

    var body: some View {
        VStack(spacing: LocalBuzzDimens.space12) {
            Circle()
                .fill(LocalBuzzColors.surfaceVariant)
                .frame(width: LocalBuzzDimens.iconSizeLarge + LocalBuzzDimens.space32, height: LocalBuzzDimens.iconSizeLarge + LocalBuzzDimens.space32)
                .overlay {
                    Image(systemName: icon)
                        .font(.system(size: LocalBuzzDimens.iconSizeLarge))
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
            Text(title)
                .font(LocalBuzzTextStyles.titleMedium)
                .multilineTextAlignment(.center)
            Text(description)
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .multilineTextAlignment(.center)
            if let primaryActionLabel, let onPrimaryAction {
                PrimaryButton(text: primaryActionLabel, onClick: onPrimaryAction, fullWidth: false)
            }
            if let secondaryActionLabel, let onSecondaryAction {
                SecondaryButton(text: secondaryActionLabel, onClick: onSecondaryAction, fullWidth: false)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(LocalBuzzDimens.space24)
    }
}

#Preview {
    EmptyState(
        title: "No events near you yet",
        description: "Try changing your location or exploring another city.",
        primaryActionLabel: "Change location",
        onPrimaryAction: {},
        secondaryActionLabel: "Explore another city",
        onSecondaryAction: {}
    )
}
