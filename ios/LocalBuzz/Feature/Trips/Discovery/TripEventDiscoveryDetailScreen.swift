import SwiftUI

/// Full detail for one candidate — never exposes raw model reasoning/chain
/// of thought; only the structured, validated fields on `DiscoveredEventCandidate`
/// ever reach this screen.
struct TripEventDiscoveryDetailScreen: View {
    @ObservedObject var viewModel: TripEventDiscoveryViewModel
    let candidateId: String
    let onNavigateBack: () -> Void

    private var candidate: DiscoveredEventCandidate? {
        viewModel.uiState.candidates.first { $0.candidateId == candidateId }
    }

    var body: some View {
        Group {
            if let candidate {
                detail(candidate)
            } else {
                ErrorState(message: "We couldn't find that event anymore.", onRetry: onNavigateBack)
            }
        }
        .navigationTitle("Event Details")
        .alert(
            "", isPresented: Binding(get: { viewModel.uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(viewModel.uiState.transientMessage ?? "")
        }
    }

    @ViewBuilder
    private func detail(_ candidate: DiscoveredEventCandidate) -> some View {
        let zone = candidate.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        let startFormatter = DateFormatter()
        startFormatter.dateFormat = "EEEE, MMM d, yyyy 'at' h:mm a"
        startFormatter.timeZone = zone
        let endFormatter = DateFormatter()
        endFormatter.dateFormat = "h:mm a"
        endFormatter.timeZone = zone
        var dateTimeText = startFormatter.string(from: candidate.startAt)
        if let endAt = candidate.endAt { dateTimeText += " – \(endFormatter.string(from: endAt))" }

        let retrievedFormatter = DateFormatter()
        retrievedFormatter.dateFormat = "MMM d, yyyy"
        retrievedFormatter.timeZone = .current

        let alreadySaved = viewModel.isAlreadySaved(candidate)
        let isSaving = viewModel.uiState.savingCandidateId == candidate.candidateId

        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                AsyncImageCard(contentDescription: candidate.title, placeholderIcon: candidate.category.discoveryIcon, accent: candidate.category.discoveryAccent)

                Text(candidate.title).font(LocalBuzzTextStyles.screenTitle)

                let status = candidate.verificationStatus.statusText
                Text(status.text)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(status.isPositive ? LocalBuzzColors.onSurfaceVariant : LocalBuzzColors.error)
                Text("Details are gathered from public sources — verify before traveling.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)

                detailRow("Date and time", dateTimeText)
                if let timezone = candidate.timezone { detailRow("Timezone", timezone) }
                detailRow("Venue", candidate.venueName ?? Self.missingFieldText)
                detailRow("Address", candidate.address ?? Self.missingFieldText)
                detailRow("Organizer", candidate.organizerName ?? Self.missingFieldText)
                detailRow("Price", candidate.displayCost ?? Self.missingFieldText)
                if let description = candidate.description {
                    Divider()
                    Text("Description").font(LocalBuzzTextStyles.titleSmall)
                    Text(description).font(LocalBuzzTextStyles.bodyMedium)
                }

                Divider()
                Text("Information from source").font(LocalBuzzTextStyles.titleSmall)
                detailRow("Source", candidate.sourceName)
                detailRow("Retrieved", retrievedFormatter.string(from: candidate.sourceRetrievedAt))
                if SafeUrl.isSafe(candidate.sourceUrl) {
                    SecondaryButton(text: "View Original Source", onClick: { ExternalIntents.launchWebsite(candidate.sourceUrl) })
                }
                if let ticketUrl = candidate.ticketUrl, SafeUrl.isSafe(ticketUrl) {
                    SecondaryButton(text: "View Tickets", onClick: { ExternalIntents.launchWebsite(ticketUrl) })
                }

                PrimaryButton(
                    text: alreadySaved ? "Saved to Trip" : "Save to Trip",
                    onClick: { viewModel.onAction(.saveCandidate(candidate)) },
                    enabled: !alreadySaved && !isSaving,
                    isLoading: isSaving
                )
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private static let missingFieldText = "Not available from this source"

    private func detailRow(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(LocalBuzzTextStyles.label).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Text(value).font(LocalBuzzTextStyles.bodyLarge)
        }
    }
}
