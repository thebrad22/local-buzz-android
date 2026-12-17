import SwiftUI

/// Full detail for one candidate — only the structured, validated fields
/// ever reach this screen. "Claim this business" only navigates to the
/// registration wizard pre-filled with these fields; the resulting
/// business still starts `unverified`/`draft`.
struct BusinessDiscoveryDetailScreen: View {
    let candidate: DiscoveredBusinessCandidate?
    let onClaim: (DiscoveredBusinessCandidate) -> Void
    let onNavigateBack: () -> Void

    private static let retrievedFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        return formatter
    }()

    private static let missingFieldText = "Not available from this source"

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Business Details", onNavigateBack: onNavigateBack)
            if let candidate {
                detail(candidate)
            } else {
                ErrorState(message: "We couldn't find that business anymore.", onRetry: onNavigateBack)
            }
        }
        .navigationBarHidden(true)
    }

    private func detail(_ candidate: DiscoveredBusinessCandidate) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                AsyncImageCard(
                    contentDescription: candidate.name,
                    placeholderIcon: BusinessDiscoveryDisplay.categoryIcon(candidate.category),
                    accent: BusinessDiscoveryDisplay.categoryAccent(candidate.category)
                )
                Text(candidate.name).font(BusinessTextStyles.headlineSmall)

                let status = candidate.verificationStatus.statusText
                Text(status.text)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(status.isPositive ? LocalBuzzColors.onSurfaceVariant : LocalBuzzColors.error)
                Text(BusinessDiscoveryStrings.verifyBeforeClaiming)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)

                detailRow("Category", candidate.category.map(BusinessDiscoveryDisplay.categoryDisplayName) ?? Self.missingFieldText)
                detailRow("Address", candidate.address ?? Self.missingFieldText)
                detailRow("Phone", candidate.phone ?? Self.missingFieldText)
                detailRow("Email", candidate.email ?? Self.missingFieldText)
                detailRow("Hours", candidate.hours.map(BusinessDiscoveryDisplay.hoursDisplayText) ?? Self.missingFieldText)
                if let openState = BusinessDiscoveryDisplay.openStateLabel(candidate.hours) {
                    Text(openState).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                if let description = candidate.description {
                    Divider()
                    Text("Description").font(LocalBuzzTextStyles.titleSmall)
                    Text(description).font(LocalBuzzTextStyles.bodyMedium)
                }

                Divider()
                Text(BusinessDiscoveryStrings.informationFromSource).font(LocalBuzzTextStyles.titleSmall)
                detailRow("Source", candidate.sourceName)
                detailRow("Retrieved", Self.retrievedFormatter.string(from: candidate.sourceRetrievedAt))
                if SafeUrl.isSafe(candidate.sourceUrl) {
                    SecondaryButton(text: "View Original Source", onClick: { ExternalIntents.launchWebsite(candidate.sourceUrl) })
                }
                if let websiteUrl = candidate.websiteUrl, SafeUrl.isSafe(websiteUrl) {
                    SecondaryButton(text: "Visit Website", onClick: { ExternalIntents.launchWebsite(websiteUrl) })
                }

                PrimaryButton(text: "Claim this business", onClick: { onClaim(candidate) })
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func detailRow(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(LocalBuzzTextStyles.label).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Text(value).font(LocalBuzzTextStyles.bodyLarge)
        }
    }
}
