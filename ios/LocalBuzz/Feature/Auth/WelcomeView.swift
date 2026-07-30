import SwiftUI

/// Ported from `feature/auth/WelcomeScreen.kt`: brand mark, headline, primary
/// Create Account / Sign In actions, then Terms/Privacy links. Sign in with
/// Apple is deliberately **not** on this screen's button stack — Android's
/// Welcome screen has no third-party sign-in at all (that only appears once
/// inside Sign In/Create Account); Apple's addition follows the same
/// placement as Google's, i.e. on the Sign In screen, not here.
struct WelcomeView: View {
    let onCreateAccount: () -> Void
    let onSignIn: () -> Void
    let onOpenTerms: () -> Void
    let onOpenPrivacy: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            Circle()
                .fill(LocalBuzzColors.primary)
                .frame(width: 80, height: 80)
                .overlay(
                    Image(systemName: LocalBuzzIcons.brandMark)
                        .font(.system(size: 32))
                        .foregroundStyle(LocalBuzzColors.onPrimary)
                )
            Spacer().frame(height: LocalBuzzDimens.space24)
            Text("Welcome to LocalBuzz")
                .font(LocalBuzzTextStyles.headlineMedium)
                .multilineTextAlignment(.center)
            Spacer().frame(height: LocalBuzzDimens.space8)
            Text("Discover what's happening near you, right now.")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .multilineTextAlignment(.center)
            Spacer().frame(height: LocalBuzzDimens.space32)
            PrimaryButton(text: "Create account", onClick: onCreateAccount)
            Spacer().frame(height: LocalBuzzDimens.space12)
            SecondaryButton(text: "Sign in", onClick: onSignIn)
            Spacer().frame(height: LocalBuzzDimens.space16)
            HStack {
                Button("Terms of Service", action: onOpenTerms)
                Button("Privacy Policy", action: onOpenPrivacy)
            }
            .font(LocalBuzzTextStyles.bodySmall)
            Spacer()
        }
        .padding(LocalBuzzDimens.space24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// Stand-in for Terms/Privacy content, matching Android's own
/// `PlaceholderScreen` usage in `AuthNavigation.kt` (the real legal copy is
/// out of scope for this chunk on both platforms).
struct AuthPlaceholderView: View {
    let title: String
    let message: String

    var body: some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            Text(message)
                .font(LocalBuzzTextStyles.bodyMedium)
                .multilineTextAlignment(.center)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
        .padding(LocalBuzzDimens.space24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .navigationTitle(title)
    }
}

#Preview {
    WelcomeView(onCreateAccount: {}, onSignIn: {}, onOpenTerms: {}, onOpenPrivacy: {})
}
