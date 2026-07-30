import SwiftUI

/// LocalBuzz's outlined secondary button — ported from
/// `core/designsystem/component/SecondaryButton.kt`. For actions alongside a
/// `PrimaryButton` (e.g. "Skip" next to "Continue").
struct SecondaryButton: View {
    let text: String
    let onClick: () -> Void
    var enabled: Bool = true
    var fullWidth: Bool = true
    var icon: String?

    var body: some View {
        Button(action: onClick) {
            HStack(spacing: LocalBuzzDimens.space8) {
                if let icon {
                    Image(systemName: icon)
                }
                Text(text)
                    .font(LocalBuzzTextStyles.labelLarge)
            }
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: LocalBuzzDimens.minTouchTarget)
        }
        .buttonStyle(.bordered)
        .tint(LocalBuzzColors.primary)
        .disabled(!enabled)
    }
}

#Preview {
    SecondaryButton(text: "Not now", onClick: {})
        .padding()
}
