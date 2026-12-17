import SwiftUI

/// Landing screen: search field, shortcuts, recent searches, suggested
/// categories, trending nearby. Mirrors Android's `feature.explore.ExploreScreen`.
struct ExploreScreen: View {
    @ObservedObject var viewModel: ExploreViewModel
    let onNavigateToResults: () -> Void
    let onNavigateToDestination: () -> Void
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void
    let onOpenReport: (String, String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space20) {
                LocalBuzzTextField(
                    value: Binding(get: { uiState.searchQuery }, set: { viewModel.onAction(.searchQueryChanged($0)) }),
                    label: "Search",
                    placeholder: "Events, specials, businesses…",
                    leadingIcon: "magnifyingglass",
                    trailingIcon: uiState.searchQuery.isEmpty ? nil : "xmark",
                    onTrailingIconClick: { viewModel.onAction(.searchQueryChanged("")) }
                )

                PrimaryButton(text: "Search", onClick: {
                    viewModel.onAction(.searchSubmitted(uiState.searchQuery))
                    onNavigateToResults()
                })

                shortcutRow

                if !uiState.recentSearches.isEmpty {
                    recentSearchesSection(uiState.recentSearches)
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    SectionHeader(title: "Suggested categories")
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            ForEach(exploreSuggestedCategories) { suggestion in
                                Button(suggestion.label) {
                                    viewModel.onAction(.categorySuggestionSelected(suggestion.id))
                                    onNavigateToResults()
                                }
                                .buttonStyle(.bordered)
                            }
                        }
                        .padding(.horizontal, LocalBuzzDimens.space16)
                    }
                }

                switch uiState.offlineState {
                case .offlineCached: OfflineBanner(message: "You're offline — showing saved results")
                case .offlineNoCache: OfflineBanner(message: "You're offline and no saved results are available")
                default: EmptyView()
                }

                trendingSection(uiState)
            }
            .padding(.vertical, LocalBuzzDimens.space12)
        }
        .navigationBarHidden(true)
        .safeAreaInset(edge: .top) {
            LocalBuzzTopBar(
                title: "Explore",
                locationSubtitle: uiState.activeLocation?.label ?? "Choose a location",
                onLocationClick: onNavigateToDestination
            )
            .background(LocalBuzzColors.background)
        }
    }

    private var shortcutRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: LocalBuzzDimens.space8) {
                ForEach(ExploreShortcut.allCases, id: \.self) { shortcut in
                    Button(shortcut.label) {
                        viewModel.onAction(.shortcutSelected(shortcut))
                        onNavigateToResults()
                    }
                    .buttonStyle(.bordered)
                }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
    }

    private func recentSearchesSection(_ entries: [RecentSearchEntry]) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            HStack {
                SectionHeader(title: "Recent searches")
                Spacer()
                Button("Clear all") { viewModel.onAction(.recentSearchHistoryCleared) }
                    .padding(.trailing, LocalBuzzDimens.space16)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: LocalBuzzDimens.space8) {
                    ForEach(entries) { entry in
                        HStack(spacing: LocalBuzzDimens.space4) {
                            Text(entry.searchText)
                            Button {
                                viewModel.onAction(.recentSearchRemoved(entry.id))
                            } label: {
                                Image(systemName: "xmark")
                            }
                            .accessibilityLabel("Remove \(entry.searchText)")
                        }
                        .padding(.horizontal, LocalBuzzDimens.space12)
                        .padding(.vertical, LocalBuzzDimens.space8)
                        .background(LocalBuzzColors.surfaceVariant)
                        .clipShape(Capsule())
                        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
                        .contentShape(Capsule())
                        .onTapGesture {
                            viewModel.onAction(.recentSearchSelected(entry))
                            onNavigateToResults()
                        }
                        .accessibilityAddTraits(.isButton)
                    }
                }
                .padding(.horizontal, LocalBuzzDimens.space16)
            }
        }
    }

    private func trendingSection(_ uiState: ExploreUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            SectionHeader(title: "Trending nearby")
            if uiState.isTrendingLoading {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(0..<3, id: \.self) { _ in SkeletonCard() }
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                }
            } else if uiState.trendingNearby.isEmpty {
                Text("Nothing trending near you yet.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .padding(.horizontal, LocalBuzzDimens.space16)
            } else {
                let callbacks = buildExploreFeedItemCallbacks(
                    savedItemIds: uiState.savedItemIds, zone: uiState.activeTimeZone, onAction: viewModel.onAction,
                    onOpenEvent: onOpenEvent, onOpenSpecial: onOpenSpecial, onOpenBusiness: onOpenBusiness, onOpenReport: onOpenReport
                )
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(uiState.trendingNearby, id: \.id) { item in
                            FeedItemCard(
                                item: item, isSaved: item.isSaved(uiState.savedItemIds), zone: uiState.activeTimeZone,
                                now: Date(), callbacks: callbacks, width: 240
                            )
                        }
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                }
            }
        }
    }
}
