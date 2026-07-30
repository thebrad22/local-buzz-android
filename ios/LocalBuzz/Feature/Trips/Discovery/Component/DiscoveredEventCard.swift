import SwiftUI

/// This chunk's own mandated, exact wording — plain-language, never a raw
/// confidence score, never "business verified" (`APP_SPEC.md` §6.5: an
/// externally-sourced event is never shown as business-verified).
/// `isPositive` tells the caller whether to render this as a confirmation
/// vs. a warning (color, icon), never inferred from string content. Mirrors
/// Android's `VerificationStatusText`.
struct VerificationStatusText {
    let text: String
    let isPositive: Bool
}

extension EventDiscoveryVerificationStatus {
    var statusText: VerificationStatusText {
        switch self {
        case .sourceConfirmed: return VerificationStatusText(text: "Date and details confirmed by source", isPositive: true)
        case .partialInformation: return VerificationStatusText(text: "Some details couldn't be fully confirmed", isPositive: false)
        case .lowConfidence: return VerificationStatusText(text: "Low confidence — verify before traveling", isPositive: false)
        case .unknown: return VerificationStatusText(text: "Some details couldn't be fully confirmed", isPositive: false)
        }
    }
}

struct DiscoveredEventCard: View {
    let candidate: DiscoveredEventCandidate
    let alreadySaved: Bool
    let isSaving: Bool
    let onVerifyDetails: () -> Void
    let onSave: () -> Void

    private var dateTimeText: String {
        let zone = candidate.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        let formatter = DateFormatter()
        formatter.dateFormat = "EEE, MMM d 'at' h:mm a"
        formatter.timeZone = zone
        return formatter.string(from: candidate.startAt)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            AsyncImageCard(contentDescription: candidate.title, placeholderIcon: candidate.category.discoveryIcon, accent: candidate.category.discoveryAccent)
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                Text(candidate.title).font(LocalBuzzTextStyles.titleMedium).lineLimit(2)
                Text(dateTimeText).font(LocalBuzzTextStyles.bodyMedium)
                if let venue = candidate.venueName { Text(venue).font(LocalBuzzTextStyles.bodyMedium) }
                if let address = candidate.address { Text(address).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant) }

                HStack(spacing: LocalBuzzDimens.space8) {
                    if let category = candidate.category {
                        chip(category.discoveryDisplayName)
                    }
                    if let cost = candidate.displayCost {
                        chip(cost)
                    }
                }

                HStack(spacing: LocalBuzzDimens.space4) {
                    Image(systemName: "arrow.up.right.square")
                    Text("Information from source: \(candidate.sourceName)")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }

                let status = candidate.verificationStatus.statusText
                Text(status.text)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(status.isPositive ? LocalBuzzColors.onSurfaceVariant : LocalBuzzColors.error)

                HStack(spacing: LocalBuzzDimens.space8) {
                    SecondaryButton(text: "Verify Details", onClick: onVerifyDetails)
                    PrimaryButton(text: alreadySaved ? "Saved" : "Save to Trip", onClick: onSave, enabled: !alreadySaved && !isSaving, isLoading: isSaving)
                }
                .padding(.top, LocalBuzzDimens.space8)
            }
            .padding(LocalBuzzDimens.space16)
        }
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
    }

    private func chip(_ text: String) -> some View {
        Text(text)
            .font(LocalBuzzTextStyles.labelSmall)
            .padding(.horizontal, LocalBuzzDimens.space12)
            .padding(.vertical, LocalBuzzDimens.space4)
            .background(LocalBuzzColors.surfaceVariant)
            .clipShape(Capsule())
    }
}
