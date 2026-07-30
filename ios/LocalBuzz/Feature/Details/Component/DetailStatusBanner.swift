import SwiftUI

enum DetailBannerTone { case neutral, warning }

/// The one visual shared by every "Cancelled"/"Expired"/"Unpublished"/
/// "Information may have changed"/"Starts soon" banner across Event/Special
/// detail (`APP_SPEC.md`) — each screen supplies its own text and tone; this
/// only owns the shared visual treatment (never color alone — the text
/// itself always states the status). Mirrors Android's `DetailStatusBanner`.
struct DetailStatusBanner: View {
    let text: String
    var tone: DetailBannerTone = .warning

    private var containerColor: Color {
        tone == .warning ? LocalBuzzColors.errorContainer : LocalBuzzColors.secondaryContainer
    }

    private var contentColor: Color {
        tone == .warning ? LocalBuzzColors.onErrorContainer : LocalBuzzColors.onSecondaryContainer
    }

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            Image(systemName: LocalBuzzIcons.cancelled)
                .foregroundStyle(contentColor)
            Text(text)
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(contentColor)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space8)
        .frame(maxWidth: .infinity)
        .background(containerColor)
        .accessibilityElement(children: .combine)
    }
}

#Preview {
    DetailStatusBanner(text: "This event has been cancelled")
}
