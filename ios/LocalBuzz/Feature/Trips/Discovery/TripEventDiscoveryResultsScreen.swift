import SwiftUI

struct TripEventDiscoveryResultsScreen: View {
    @ObservedObject var viewModel: TripEventDiscoveryViewModel
    let onNavigateBack: () -> Void
    let onOpenFilters: () -> Void
    let onOpenDetail: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        content(uiState)
            .navigationTitle("Events near you")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: onOpenFilters) { Image(systemName: "slider.horizontal.3") }
                        .accessibilityLabel("Filters")
                }
            }
            .alert(
                "", isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
            ) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(uiState.transientMessage ?? "")
            }
    }

    @ViewBuilder
    private func content(_ uiState: TripEventDiscoveryUiState) -> some View {
        if uiState.isSearching {
            searchLoadingContent(uiState.searchPhase)
        } else if let error = uiState.searchError {
            ErrorState(message: Self.errorMessage(for: error), onRetry: { viewModel.onAction(.search) })
        } else if uiState.resultStatus == .serviceNotConfigured {
            EmptyState(
                title: "Search not available yet",
                description: uiState.resultMessage ?? "External event search isn't set up yet. For now, you can add LocalBuzz's own events, or add items manually.",
                icon: LocalBuzzIcons.tripsOutlined
            )
        } else if uiState.quota?.remaining == 0 && uiState.candidates.isEmpty {
            EmptyState(
                title: "Daily search limit reached",
                description: "You've used all \(uiState.quota?.limit ?? 0) of today's event searches. Try again after \(uiState.quota?.resetDate.isoString ?? "tomorrow").",
                icon: LocalBuzzIcons.tripsOutlined
            )
        } else if uiState.hasSearched && uiState.candidates.isEmpty {
            EmptyState(
                title: "No events found",
                description: uiState.resultMessage ?? "No events were found for this search. Try widening your filters or search radius.",
                icon: LocalBuzzIcons.tripsOutlined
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
                            DiscoveredEventCard(
                                candidate: candidate,
                                alreadySaved: viewModel.isAlreadySaved(candidate),
                                isSaving: uiState.savingCandidateId == candidate.candidateId,
                                onVerifyDetails: { onOpenDetail(candidate.candidateId) },
                                onSave: { viewModel.onAction(.saveCandidate(candidate)) }
                            )
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
    }

    private func searchLoadingContent(_ phase: EventDiscoverySearchPhase?) -> some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            ProgressView()
            Text(Self.phaseLabel(phase)).font(LocalBuzzTextStyles.bodyLarge)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private static func phaseLabel(_ phase: EventDiscoverySearchPhase?) -> String {
        switch phase {
        case .checkingCache: return "Checking cached results…"
        case .searchingSources: return "Searching trusted sources…"
        case .structuringDetails: return "Structuring event details…"
        case .validatingResults: return "Validating results…"
        case nil: return "Searching…"
        }
    }

    private static func errorMessage(for error: DomainError) -> String {
        switch error {
        case .quotaExceeded: return "You've reached today's event-search limit. Try again tomorrow."
        case .offline: return "You're offline — check your connection and try again."
        case .network: return "The search timed out. Try again."
        case .backendUnavailable: return "External event search isn't set up yet."
        case .notFound: return "This trip could no longer be found."
        case .permissionDenied: return "You don't have access to search events for this trip."
        default: return "We couldn't search for events right now."
        }
    }
}
