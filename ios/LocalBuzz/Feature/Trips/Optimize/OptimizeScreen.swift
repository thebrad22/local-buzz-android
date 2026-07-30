import SwiftUI

struct OptimizeScreen: View {
    @ObservedObject var viewModel: OptimizeViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        content(uiState)
            .navigationTitle("Basic Optimization")
            .alert(
                "", isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
            ) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(uiState.transientMessage ?? "")
            }
    }

    @ViewBuilder
    private func content(_ uiState: OptimizeUiState) -> some View {
        if uiState.isLoading || uiState.proposal == nil {
            LoadingScreen(message: "Analyzing your itinerary…")
        } else if uiState.error != nil {
            ErrorState(message: "We couldn't prepare a proposal.", onRetry: { viewModel.onAction(.retry) })
        } else if let proposal = uiState.proposal {
            VStack(spacing: 0) {
                inputsSummaryCard(uiState)
                if uiState.didApply {
                    appliedBanner(uiState)
                } else if proposal.isEmpty {
                    EmptyState(title: "No changes proposed", description: proposal.summary, icon: LocalBuzzIcons.tripsOutlined)
                        .frame(maxHeight: .infinity)
                } else {
                    Text(proposal.summary)
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .padding(.horizontal, LocalBuzzDimens.space16)
                        .padding(.vertical, LocalBuzzDimens.space8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                            ForEach(Array(proposal.warnings.enumerated()), id: \.offset) { _, warning in
                                Text(warning.message)
                                    .font(LocalBuzzTextStyles.bodySmall)
                                    .foregroundStyle(LocalBuzzColors.error)
                                    .padding(.horizontal, LocalBuzzDimens.space16)
                                    .padding(.vertical, LocalBuzzDimens.space4)
                            }
                            ForEach(proposal.changes, id: \.itemId) { change in
                                changeRow(change, title: uiState.itemsById[change.itemId]?.title ?? change.itemId)
                            }
                        }
                    }
                    .frame(maxHeight: .infinity)
                    HStack(spacing: LocalBuzzDimens.space12) {
                        SecondaryButton(text: "Discard", onClick: onNavigateBack)
                        PrimaryButton(text: "Accept", onClick: { viewModel.onAction(.accept) }, isLoading: uiState.isApplying)
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
    }

    private func inputsSummaryCard(_ uiState: OptimizeUiState) -> some View {
        Group {
            if let trip = uiState.trip {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    Text("Pace: \(trip.pace.rawValue.capitalized)").font(LocalBuzzTextStyles.bodyMedium)
                    Text("Transportation: \(trip.transportMode.rawValue.capitalized)").font(LocalBuzzTextStyles.bodyMedium)
                    Text("Fixed items keep their place; only flexible items may be reordered.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                .padding(LocalBuzzDimens.space16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(LocalBuzzColors.surface)
                .clipShape(.localBuzzMedium)
                .padding(LocalBuzzDimens.space16)
            }
        }
    }

    private func changeRow(_ change: TripOptimizationChange, title: String) -> some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            Image(systemName: "arrow.up.arrow.down")
            VStack(alignment: .leading, spacing: 0) {
                Text(title).font(LocalBuzzTextStyles.titleSmall)
                Text(change.rationale).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space4)
    }

    private func appliedBanner(_ uiState: OptimizeUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Applied — your itinerary has been reordered.").font(LocalBuzzTextStyles.titleMedium)
            if uiState.canUndo {
                SecondaryButton(text: "Undo", onClick: { viewModel.onAction(.undo) }, fullWidth: false)
            }
            if uiState.isApplying {
                Text("Working…").font(LocalBuzzTextStyles.bodySmall)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
