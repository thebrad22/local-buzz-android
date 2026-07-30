import SwiftUI

/// A themed color pairing for `AsyncImageCard`'s placeholder state — reads
/// from `LocalBuzzColors`'s tonal container roles so every accent stays
/// correct in both light and dark theme without hand-picked colors. Callers
/// pick one per category purely for visual variety across a feed of cards
/// that otherwise all share the same surface tone. Ported from
/// `core/designsystem/component/AsyncImageCard.kt`'s `PlaceholderAccent`.
enum PlaceholderAccent: Equatable {
    case primary, secondary, tertiary, neutral

    var containerColor: Color {
        switch self {
        case .primary: return LocalBuzzColors.primaryContainer
        case .secondary: return LocalBuzzColors.secondaryContainer
        case .tertiary: return LocalBuzzColors.tertiaryContainer
        case .neutral: return LocalBuzzColors.surfaceVariant
        }
    }

    var contentColor: Color {
        switch self {
        case .primary: return LocalBuzzColors.onPrimaryContainer
        case .secondary: return LocalBuzzColors.onSecondaryContainer
        case .tertiary: return LocalBuzzColors.onTertiaryContainer
        case .neutral: return LocalBuzzColors.onSurfaceVariant
        }
    }
}

/// `AsyncImage`-backed image card with loading/failure placeholders and
/// rounded clipping — ported from `core/designsystem/component/AsyncImageCard.kt`.
/// `imageUrl` is nil-able — no real photo source exists for Gemini-discovered
/// listings (grounded text search, not an image API), so this never fakes a
/// URL just to have something to render. When there's no `imageUrl`,
/// `placeholderIcon`/`accent` let a caller show a category-specific SF Symbol
/// on a soft tonal backdrop instead of a flat gray box with a generic glyph.
struct AsyncImageCard: View {
    let contentDescription: String
    var imageUrl: URL?
    var placeholderIcon: String = "photo"
    var accent: PlaceholderAccent = .neutral
    var height: CGFloat = LocalBuzzDimens.cardImageHeight

    private static let placeholderBadgeSize: CGFloat = 56
    private static let placeholderIconSize: CGFloat = 28

    var body: some View {
        Group {
            if let imageUrl {
                AsyncImage(url: imageUrl) { phase in
                    switch phase {
                    case .empty:
                        ZStack {
                            LocalBuzzColors.surfaceVariant
                            ProgressView()
                        }
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFill()
                    case .failure:
                        ZStack {
                            LocalBuzzColors.surfaceVariant
                            Image(systemName: "exclamationmark.triangle")
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                    @unknown default:
                        LocalBuzzColors.surfaceVariant
                    }
                }
            } else {
                ZStack {
                    LinearGradient(
                        colors: [accent.containerColor, accent.containerColor.opacity(0.55)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                    Circle()
                        .fill(LocalBuzzColors.surface.opacity(0.35))
                        .frame(width: Self.placeholderBadgeSize, height: Self.placeholderBadgeSize)
                        .overlay {
                            Image(systemName: placeholderIcon)
                                .font(.system(size: Self.placeholderIconSize))
                                .foregroundStyle(accent.contentColor)
                        }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: height)
        .clipShape(.localBuzzMedium)
        .accessibilityLabel(contentDescription)
    }
}

#Preview {
    AsyncImageCard(contentDescription: "Event image placeholder", accent: .primary)
        .padding()
}
