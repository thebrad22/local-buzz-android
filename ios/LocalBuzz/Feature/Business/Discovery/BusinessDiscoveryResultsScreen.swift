import SwiftUI

struct BusinessDiscoveryResultsScreen: View {
    @ObservedObject var viewModel: BusinessDiscoveryViewModel
    let onNavigateBack: () -> Void
    let onOpenDetail: (String) -> Void
    let onClaim: (DiscoveredBusinessCandidate) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Businesses near you", onNavigateBack: onNavigateBack)
            content(uiState)
        }
        .navigationBarHidden(true)
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    @ViewBuilder
    private func content(_ uiState: BusinessDiscoveryUiState) -> some View {
        if uiState.isSearching {
            searchLoadingContent(uiState.searchPhase)
        } else if let error = uiState.searchError {
            ErrorState(message: Self.errorMessage(for: error), onRetry: { viewModel.onAction(.search) })
        } else if uiState.resultStatus == .serviceNotConfigured {
            EmptyState(
                title: "Search not available yet",
                description: uiState.resultMessage ?? "External business search isn't set up yet.",
                icon: LocalBuzzIcons.business
            )
        } else if let quota = uiState.quota, quota.remaining == 0, uiState.candidates.isEmpty {
            EmptyState(
                title: "Daily search limit reached",
                description: "You've used all \(quota.limit) of today's business searches. Try again after \(quota.resetDate.isoString).",
                icon: LocalBuzzIcons.business
            )
        } else if uiState.hasSearched && uiState.candidates.isEmpty {
            EmptyState(
                title: "No businesses found",
                description: uiState.resultMessage ?? "No unregistered businesses were found for this search. Try a wider radius.",
                icon: LocalBuzzIcons.business
            )
        } else {
            VStack(spacing: 0) {
                if uiState.resultStatus == .partial, let message = uiState.resultMessage {
                    Text(message)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .padding(LocalBuzzDimens.space16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                ScrollView {
                    LazyVStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(uiState.candidates, id: \.candidateId) { candidate in
                            DiscoveredBusinessCard(
                                candidate: candidate,
                                onViewDetails: { onOpenDetail(candidate.candidateId) },
                                onClaim: { onClaim(candidate) }
                            )
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
    }

    private func searchLoadingContent(_ phase: BusinessDiscoverySearchPhase?) -> some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            ProgressView()
            Text(Self.phaseLabel(phase)).font(LocalBuzzTextStyles.bodyLarge)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private static func phaseLabel(_ phase: BusinessDiscoverySearchPhase?) -> String {
        switch phase {
        case .checkingCache: return "Checking cached results…"
        case .searchingSources: return "Searching trusted sources…"
        case .structuringDetails: return "Structuring business details…"
        case .validatingResults: return "Validating results…"
        case nil: return "Searching…"
        }
    }

    private static func errorMessage(for error: DomainError) -> String {
        switch error {
        case .quotaExceeded: return "You've reached today's business-search limit. Try again tomorrow."
        case .offline: return "You're offline — check your connection and try again."
        case .network: return "The search timed out. Try again."
        case .backendUnavailable: return "External business search isn't set up yet."
        default: return "We couldn't search for businesses right now."
        }
    }
}
