import SwiftUI

/// A single, opt-in prompt at the bottom of Explore's results list — one
/// explicit tap, never an auto-fired web search. Mirrors Android's
/// `feature.explore.ExploreDiscoverBusinessesPrompt`. Its destination
/// (`feature/business/discovery/`) is Chunk 8's territory and hasn't been
/// ported yet — the tap target is wired but currently a no-op with a
/// `transientMessage`, see this chunk's Known Issues.
struct ExploreDiscoverBusinessesPrompt: View {
    let onClick: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Can't find it?").font(LocalBuzzTextStyles.titleSmall)
            Text("Search the web for local businesses that aren't on LocalBuzz yet.")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            SecondaryButton(text: "Discover businesses", onClick: onClick, fullWidth: false)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
    }
}
