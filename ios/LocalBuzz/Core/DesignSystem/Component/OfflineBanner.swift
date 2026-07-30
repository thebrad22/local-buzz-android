import SwiftUI

/// Compact, non-blocking banner for stale/offline data states (APP_SPEC.md
/// §9) — ported from `core/designsystem/component/OfflineBanner.kt`. Never
/// blocks interaction with the rest of the screen — content below it should
/// remain usable.
struct OfflineBanner: View {
    let message: String

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            Image(systemName: LocalBuzzIcons.offline)
                .font(.system(size: LocalBuzzDimens.iconSizeSmall))
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Text(message)
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surfaceVariant)
    }
}

#Preview {
    OfflineBanner(message: "You're offline — showing saved results from 2:14 PM")
}
