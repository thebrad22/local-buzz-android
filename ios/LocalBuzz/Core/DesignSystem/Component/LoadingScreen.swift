import SwiftUI

/// Full-screen centered loading state with an optional status message —
/// ported from `core/designsystem/component/LoadingScreen.kt`.
struct LoadingScreen: View {
    var message: String?

    var body: some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            ProgressView()
            if let message {
                Text(message)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding(LocalBuzzDimens.space24)
    }
}

#Preview {
    LoadingScreen(message: "Loading your local buzz…")
}
