import SwiftUI

/// Externally-discovered Event's visible source disclosure (`APP_SPEC.md`:
/// "externally discovered events must display a visible source card" — never
/// hidden, never a raw numeric confidence score). `onOpenSource` is only
/// offered when the caller already confirmed the URL passes `SafeUrl`.
/// Mirrors Android's `SourceInformationCard`.
struct SourceInformationCard: View {
    let verificationLabel: String
    let sourceName: String?
    let retrievedAt: Date?
    let zone: TimeZone
    var onOpenSource: (() -> Void)?

    private var lastCheckedText: String? {
        guard let retrievedAt else { return nil }
        let formatter = DateFormatter()
        formatter.locale = .current
        formatter.timeZone = zone
        formatter.dateFormat = "MMM d, yyyy"
        return "Last checked \(formatter.string(from: retrievedAt))"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Source-backed listing").font(LocalBuzzTextStyles.titleSmall)
            Text(verificationLabel).font(LocalBuzzTextStyles.bodyMedium)
            if let sourceName, !sourceName.isEmpty {
                Text("Source: \(sourceName)")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            if let lastCheckedText {
                Text(lastCheckedText)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            Text("Verify event details before traveling or purchasing tickets.")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.error)
            if let onOpenSource {
                SecondaryButton(text: "Open Original Source", onClick: onOpenSource, fullWidth: false, icon: LocalBuzzIcons.source)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }
}

#Preview {
    SourceInformationCard(verificationLabel: "Information from source", sourceName: "Downtown Events Calendar", retrievedAt: Date(), zone: .current, onOpenSource: {})
        .padding()
}
