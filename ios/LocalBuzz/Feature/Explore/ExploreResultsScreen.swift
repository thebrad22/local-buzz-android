import SwiftUI

/// Header (query, location, count, filter/sort/list-map toggle) + list-mode
/// results. Mirrors Android's `feature.explore.ExploreResultsScreen`.
struct ExploreResultsScreen: View {
    @ObservedObject var viewModel: ExploreViewModel
    let onNavigateToFilters: () -> Void
    let onNavigateToMap: () -> Void
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void
    let onOpenReport: (String, String) -> Void
    let onDiscoverBusinesses: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            if uiState.offlineState == .offlineCached {
                OfflineBanner(message: "You're offline — showing saved results")
            }
            content(uiState)
        }
        .navigationTitle(uiState.searchQuery.isEmpty ? "Results" : "\"\(uiState.searchQuery)\"")
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                Button { onNavigateToMap() } label: { Image(systemName: "map.fill") }
                    .accessibilityLabel("Map view")
                Menu {
                    ForEach(uiState.availableSortOptions, id: \.self) { option in
                        Button(option.label) { viewModel.onAction(.sortSelected(option)) }
                    }
                } label: {
                    Image(systemName: "arrow.up.arrow.down")
                }
                .accessibilityLabel("Sort: \(uiState.sort.label)")
                Button { onNavigateToFilters() } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: "line.3.horizontal.decrease.circle")
                        if uiState.filters.activeCount > 0 {
                            Text("\(uiState.filters.activeCount)")
                                .font(.system(size: 10))
                                .padding(3)
                                .background(LocalBuzzColors.error)
                                .foregroundStyle(.white)
                                .clipShape(Circle())
                                .offset(x: 8, y: -8)
                        }
                    }
                }
                .accessibilityLabel("Filters")
            }
        }
    }

    @ViewBuilder
    private func content(_ uiState: ExploreUiState) -> some View {
        switch uiState.resultsStatus {
        case .initialLoading:
            ScrollView {
                VStack(spacing: LocalBuzzDimens.space12) {
                    ForEach(0..<4, id: \.self) { _ in SkeletonCard() }
                }
                .padding(LocalBuzzDimens.space16)
            }
        case .error(let message):
            ErrorState(message: message, onRetry: { viewModel.onAction(.retry) })
        case .empty:
            ScrollView {
                VStack(spacing: LocalBuzzDimens.space16) {
                    EmptyState(
                        title: "No results",
                        description: "Try adjusting your filters or searching a different area.",
                        primaryActionLabel: "Clear filters",
                        onPrimaryAction: { viewModel.onAction(.filtersCleared) }
                    )
                    ExploreDiscoverBusinessesPrompt(onClick: onDiscoverBusinesses)
                        .padding(.horizontal, LocalBuzzDimens.space16)
                }
            }
        case .content(let items, let hasMore, let isLoadingMore):
            let callbacks = buildExploreFeedItemCallbacks(
                savedItemIds: uiState.savedItemIds, zone: uiState.activeTimeZone, onAction: viewModel.onAction,
                onOpenEvent: onOpenEvent, onOpenSpecial: onOpenSpecial, onOpenBusiness: onOpenBusiness, onOpenReport: onOpenReport
            )
            ScrollView {
                Text("\(items.count) result\(items.count == 1 ? "" : "s") near \(uiState.activeLocation?.label ?? "you")")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .padding(.horizontal, LocalBuzzDimens.space16)
                    .padding(.vertical, LocalBuzzDimens.space8)
                    .frame(maxWidth: .infinity, alignment: .leading)

                LazyVStack(spacing: LocalBuzzDimens.space12) {
                    ForEach(items, id: \.id) { item in
                        FeedItemCard(item: item, isSaved: item.isSaved(uiState.savedItemIds), zone: uiState.activeTimeZone, now: Date(), callbacks: callbacks)
                            .frame(maxWidth: .infinity)
                    }
                    if hasMore {
                        HStack {
                            Spacer()
                            if isLoadingMore {
                                ProgressView()
                            } else {
                                Button("Load more") { viewModel.onAction(.loadMore) }
                            }
                            Spacer()
                        }
                        .padding(LocalBuzzDimens.space16)
                    }
                    ExploreDiscoverBusinessesPrompt(onClick: onDiscoverBusinesses)
                        .padding(.top, LocalBuzzDimens.space8)
                }
                .padding(.horizontal, LocalBuzzDimens.space16)
                .padding(.bottom, LocalBuzzDimens.space16)
            }
        }
    }
}
