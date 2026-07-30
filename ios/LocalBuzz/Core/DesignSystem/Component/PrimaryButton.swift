import SwiftUI

/// LocalBuzz's primary call-to-action button — ported from
/// `core/designsystem/component/PrimaryButton.kt`. Supports disabled and
/// loading states (loading implies disabled — you can't double-submit), an
/// optional leading SF Symbol, and full-width layout.
struct PrimaryButton: View {
    let text: String
    let onClick: () -> Void
    var enabled: Bool = true
    var isLoading: Bool = false
    var fullWidth: Bool = true
    var icon: String?
    var contentDescription: String?

    var body: some View {
        Button(action: onClick) {
            HStack(spacing: LocalBuzzDimens.space8) {
                if isLoading {
                    ProgressView()
                        .tint(.white)
                } else if let icon {
                    Image(systemName: icon)
                }
                Text(text)
                    .font(LocalBuzzTextStyles.labelLarge)
            }
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: LocalBuzzDimens.minTouchTarget)
        }
        .buttonStyle(.borderedProminent)
        .tint(LocalBuzzColors.primary)
        .disabled(!enabled || isLoading)
        .accessibilityLabel(contentDescription ?? text)
    }
}

#Preview {
    VStack {
        PrimaryButton(text: "Continue", onClick: {})
        PrimaryButton(text: "Disabled", onClick: {}, enabled: false)
        PrimaryButton(text: "Loading", onClick: {}, isLoading: true)
    }
    .padding()
}
