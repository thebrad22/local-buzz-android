import SwiftUI

private extension HomeSection {
    var title: String {
        switch self {
        case .recommended: return "Recommended near you"
        case .today: return "Happening soon"
        case .weekend: return "This weekend"
        case .specials: return "Nearby specials"
        case .newBusinesses: return "New local businesses"
        }
    }
}

/// A full-width "See all" list for one Home section — reuses the *same*
/// `HomeViewModel` instance the Home screen already loaded (shared by the
/// caller), so this never re-runs the geo query; it just reveals more of the
/// already-fetched, already-ranked batch via `.loadMore` (`HOME_FEED.md`'s
/// pagination strategy). Mirrors Android's `HomeSeeAllRoute`.
struct HomeSeeAllScreen: View {
    let section: HomeSection
    @ObservedObject var viewModel: HomeViewModel
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        let callbacks = buildHomeFeedItemCallbacks(
            viewModel: viewModel, zone: uiState.activeTimeZone,
            onOpenEvent: onOpenEvent, onOpenSpecial: onOpenSpecial, onOpenBusiness: onOpenBusiness
        )
        let sectionState = sectionState(uiState)

        VStack(spacing: 0) {
            LocalBuzzTopBar(title: section.title)
            content(sectionState, callbacks: callbacks, uiState: uiState)
        }
        .sheet(isPresented: Binding(get: { uiState.reportSheet != nil }, set: { if !$0 { viewModel.onAction(.dismissReportSheet) } })) {
            if let reportSheet = uiState.reportSheet {
                ReportDialog(state: reportSheet, onAction: viewModel.onAction, onDismiss: { viewModel.onAction(.dismissReportSheet) })
            }
        }
    }

    private func sectionState(_ uiState: HomeUiState) -> SectionUiState<FeedItem> {
        switch section {
        case .recommended: return uiState.recommended
        case .today: return uiState.today
        case .weekend: return uiState.weekend
        case .specials: return uiState.specials
        case .newBusinesses: return uiState.newBusinesses
        }
    }

    @ViewBuilder
    private func content(_ sectionState: SectionUiState<FeedItem>, callbacks: FeedItemCallbacks, uiState: HomeUiState) -> some View {
        switch sectionState {
        case .loading:
            LoadingScreen()
        case .error(let error):
            ErrorState(message: error.toHomeErrorMessage(), onRetry: { viewModel.onAction(.retrySection(section)) }, debugDetails: error.debugDetailsOrNil())
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(LocalBuzzDimens.space16)
        case .empty:
            EmptyState(title: "Nothing here yet", description: "Try increasing your radius or changing your location.")
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(LocalBuzzDimens.space16)
        case .content(let items, let hasMore):
            ScrollView {
                LazyVStack(spacing: LocalBuzzDimens.space12) {
                    ForEach(items, id: \.id) { item in
                        FeedItemCard(item: item, isSaved: item.isSaved(uiState.savedItemIds), zone: uiState.activeTimeZone, now: Date(), callbacks: callbacks)
                            .frame(maxWidth: .infinity)
                    }
                    if hasMore {
                        Button("Load more") { viewModel.onAction(.loadMore(section)) }
                            .frame(maxWidth: .infinity)
                    } else {
                        Text("That's everything nearby — try increasing your radius to see more.")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
    }
}
