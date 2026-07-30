import SwiftUI

/// Standard error state — ported from
/// `core/designsystem/component/ErrorState.kt`: concise message, retry
/// action, and debug-build-only technical details (APP_SPEC.md §9: errors
/// are surfaced honestly, never silently swallowed, but end users don't need
/// a stack trace).
struct ErrorState: View {
    let message: String
    let onRetry: () -> Void
    var debugDetails: String?

    var body: some View {
        VStack(spacing: LocalBuzzDimens.space12) {
            Image(systemName: LocalBuzzIcons.error)
                .font(.system(size: LocalBuzzDimens.iconSizeLarge))
                .foregroundStyle(LocalBuzzColors.error)
            Text(message)
                .font(LocalBuzzTextStyles.titleMedium)
                .multilineTextAlignment(.center)
            PrimaryButton(text: "Try again", onClick: onRetry, fullWidth: false)
            #if DEBUG
            if let debugDetails {
                Text(debugDetails)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .multilineTextAlignment(.center)
            }
            #endif
        }
        .frame(maxWidth: .infinity)
        .padding(LocalBuzzDimens.space24)
    }
}

#Preview {
    ErrorState(
        message: "We couldn't load events right now.",
        onRetry: {},
        debugDetails: "HTTP 503 from geminiSearchCache proxy"
    )
}
