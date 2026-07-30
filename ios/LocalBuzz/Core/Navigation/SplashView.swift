import SwiftUI

/// Ported from `feature/splash/SplashScreen.kt` — brand mark, wordmark, and a
/// spinner while `AppStartResolver` resolves the real destination. Purely
/// visual; `RootView` owns the resolver and the actual routing decision.
struct SplashView: View {
    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            Circle()
                .fill(LocalBuzzColors.primary)
                .frame(width: 96, height: 96)
                .overlay(
                    Image(systemName: LocalBuzzIcons.brandMark)
                        .font(.system(size: 40))
                        .foregroundStyle(LocalBuzzColors.onPrimary)
                )
            Spacer().frame(height: LocalBuzzDimens.space24)
            Text("LocalBuzz")
                .font(LocalBuzzTextStyles.displayLarge)
                .foregroundStyle(LocalBuzzColors.onBackground)
            Spacer().frame(height: LocalBuzzDimens.space32)
            ProgressView()
            Spacer()
        }
        .padding(LocalBuzzDimens.space32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(LocalBuzzColors.background)
    }
}

#Preview {
    SplashView()
}
