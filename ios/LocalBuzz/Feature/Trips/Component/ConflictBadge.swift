import SwiftUI

/// Never color alone (`APP_SPEC.md` §10 accessibility) — an icon + explicit
/// text always accompanies the severity color. Mirrors Android's
/// `ConflictBadge`.
struct ConflictBadge: View {
    let conflict: TripConflict

    private var iconAndColor: (String, Color) {
        switch conflict.severity {
        case .blocking: return ("exclamationmark.circle", LocalBuzzColors.error)
        case .warning: return ("exclamationmark.triangle", Color.orange)
        case .info: return ("info.circle", LocalBuzzColors.onSurfaceVariant)
        }
    }

    var body: some View {
        let (icon, color) = iconAndColor
        HStack(spacing: LocalBuzzDimens.space4) {
            Image(systemName: icon)
                .foregroundStyle(color)
            Text(conflict.message)
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(color)
        }
        .padding(.vertical, 2)
    }
}

#Preview {
    ConflictBadge(conflict: TripConflict(type: .timeOverlap, severity: .warning, itemIds: [], message: "\"Dinner\" and \"Show\" overlap on 2026-09-22."))
}
