import SwiftUI

/// A simple placeholder card using a plain alpha pulse — deliberately not a
/// third-party shimmer library (none of those are dependencies of this
/// project, matching Android's own choice) — for first-load/loading states
/// where real content isn't in yet. Ported from
/// `core/designsystem/component/SkeletonCard.kt`.
struct SkeletonCard: View {
    @State private var pulsedIn = false

    var body: some View {
        let placeholderColor = LocalBuzzColors.surfaceVariant.opacity(pulsedIn ? 1 : 0.4)

        VStack(alignment: .leading, spacing: 0) {
            RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                .fill(placeholderColor)
                .frame(height: LocalBuzzDimens.cardImageHeight)
            Spacer().frame(height: LocalBuzzDimens.space8)
            RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                .fill(placeholderColor)
                .frame(height: 16)
            Spacer().frame(height: LocalBuzzDimens.space4)
            RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                .fill(placeholderColor)
                .frame(width: 120, height: 14)
        }
        .padding(LocalBuzzDimens.space12)
        .frame(width: 200)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .onAppear {
            withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) {
                pulsedIn = true
            }
        }
    }
}

#Preview {
    SkeletonCard()
}
