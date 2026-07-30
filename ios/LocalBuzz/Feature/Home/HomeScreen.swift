import SwiftUI

/// Builds the callback bag every Home feed card needs — save/share/directions
/// dispatch through `HomeUiAction` for analytics, while the actual
/// Sharesheet/Maps/dialer/website intents fire directly via `ExternalIntents`
/// (the view holds those, `HomeViewModel` deliberately never does). Report
/// taps open Home's own in-screen report sheet rather than delegating to a
/// navigation callback, since Chunk 5 ships the report flow itself. Mirrors
/// Android's `HomeRoute`'s inline `FeedItemCallbacks` construction.
@MainActor
private func buildHomeFeedItemCallbacks(
    viewModel: HomeViewModel,
    zone: TimeZone,
    onOpenEvent: @escaping (String) -> Void,
    onOpenSpecial: @escaping (String) -> Void,
    onOpenBusiness: @escaping (String) -> Void
) -> FeedItemCallbacks {
    FeedItemCallbacks(
        onOpen: { item in
            switch item {
            case .event(let e):
                viewModel.onAction(.openEvent(e.event.id))
                onOpenEvent(e.event.id)
            case .special(let s):
                viewModel.onAction(.openSpecial(s.special.id))
                onOpenSpecial(s.special.id)
            case .business(let b):
                viewModel.onAction(.openBusiness(b.business.id))
                onOpenBusiness(b.business.id)
            }
        },
        onToggleSave: { item in
            let (type, id) = item.entityTypeAndId()
            let isSaved = item.isSaved(viewModel.uiState.savedItemIds)
            viewModel.onAction(isSaved ? .unsaveItem(type, id) : .saveItem(type, id))
        },
        onShare: { item in
            let text: String
            switch item {
            case .event(let e): text = HomeShareTextBuilder.forEvent(e.event, zone: zone)
            case .special(let s): text = HomeShareTextBuilder.forSpecial(s.special, businessName: s.businessName, zone: zone)
            case .business(let b): text = HomeShareTextBuilder.forBusiness(b.business)
            }
            let (type, id) = item.entityTypeAndId()
            viewModel.onAction(.shareItem(type, id))
            ExternalIntents.launchShare(text: text)
        },
        onDirections: { item in
            let geo: GeoLocation?
            let address: Address?
            let label: String
            switch item {
            case .event(let e): geo = e.event.geo; address = e.event.address; label = e.event.title
            case .special(let s): geo = s.special.geo; address = s.special.address; label = s.special.title
            case .business(let b): geo = b.business.geo; address = b.business.address; label = b.business.name
            }
            let (type, id) = item.entityTypeAndId()
            viewModel.onAction(.openDirections(type, id))
            ExternalIntents.launchDirections(geo: geo, address: address, label: label)
        },
        onReport: { item in
            let (savedType, id) = item.entityTypeAndId()
            let reportType = ReportEntityType(rawValue: savedType.rawValue) ?? .unknown
            viewModel.onAction(.openReportSheet(reportType, id))
        },
        onCallBusiness: { businessItem in
            if let phone = businessItem.business.phone { ExternalIntents.launchCall(phoneNumber: phone) }
        },
        onOpenWebsite: { businessItem in
            if let website = businessItem.business.websiteUrl { ExternalIntents.launchWebsite(website) }
        }
    )
}

/// Home's single primary scrolling screen (`feature/home/HomeScreen.kt`): top
/// app bar, location/radius row, offline banner, category chips, then five
/// independent feed sections, each a horizontally-scrolling rail inside one
/// outer `ScrollView`/`LazyVStack` — exactly one scrolling container per axis,
/// matching Android's "LazyRow inside a single item{} of the outer
/// LazyColumn" structure. Mirrors Android's `HomeRoute`/`HomeScreen`.
struct HomeScreen: View {
    @ObservedObject var viewModel: HomeViewModel
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void
    let onOpenNotifications: () -> Void
    let onExplore: () -> Void
    let onSeeAll: (HomeSection) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        let callbacks = buildHomeFeedItemCallbacks(
            viewModel: viewModel, zone: uiState.activeTimeZone,
            onOpenEvent: onOpenEvent, onOpenSpecial: onOpenSpecial, onOpenBusiness: onOpenBusiness
        )

        VStack(spacing: 0) {
            LocalBuzzTopBar(
                title: "LocalBuzz",
                locationSubtitle: uiState.activeLocation?.label ?? "Location not set",
                onLocationClick: { viewModel.onAction(.openLocationSelector) },
                actions: {
                    Button {
                        viewModel.onAction(.openNotifications)
                        onOpenNotifications()
                    } label: {
                        Image(systemName: "bell")
                    }
                    .accessibilityLabel("Notifications")
                }
            )

            if uiState.activeLocation == nil, !uiState.isInitialLoading {
                EmptyState(
                    title: "Choose a location",
                    description: "Set a location to see events, specials, and businesses near you.",
                    primaryActionLabel: "Use Current Location",
                    onPrimaryAction: { viewModel.onAction(.openLocationSelector) },
                    secondaryActionLabel: "Search City or ZIP",
                    onSecondaryAction: { viewModel.onAction(.openLocationSelector) }
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(LocalBuzzDimens.space16)
            } else {
                RefreshableScrollView(isRefreshing: uiState.isRefreshing, onRefresh: { viewModel.onAction(.refresh) }) {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                        locationRadiusRow(uiState)

                        if uiState.offlineState != .onlineFresh {
                            OfflineBanner(message: offlineBannerText(uiState.offlineState, uiState.lastSuccessfulRefresh))
                        }

                        FilterChipRow(
                            options: HomeCategoryChip.allCases.map { FilterChipOption(id: $0.id, label: $0.displayName) },
                            selectedIds: [uiState.selectedCategory.id],
                            onToggle: { option in viewModel.onAction(.selectCategory(HomeCategoryChip.fromId(option.id))) }
                        )

                        feedSection(
                            title: "Recommended near you", sectionState: uiState.recommended,
                            emptyTitle: "Nothing to recommend yet",
                            emptyDescription: "Try increasing your radius or exploring another city.",
                            onRadiusAction: { viewModel.onAction(.openLocationSelector) }, onExploreAction: onExplore,
                            onSeeAll: { onSeeAll(.recommended) }, onRetry: { viewModel.onAction(.retrySection(.recommended)) },
                            zone: uiState.activeTimeZone, savedItemIds: uiState.savedItemIds, callbacks: callbacks
                        )

                        if !uiState.hidesTodaySection {
                            feedSection(
                                title: "Happening soon", sectionState: uiState.today,
                                emptyTitle: "Nothing scheduled nearby yet",
                                emptyDescription: "Check back soon, increase your radius, or explore another city.",
                                onRadiusAction: { viewModel.onAction(.openLocationSelector) }, onExploreAction: onExplore,
                                onSeeAll: { onSeeAll(.today) }, onRetry: { viewModel.onAction(.retrySection(.today)) },
                                zone: uiState.activeTimeZone, savedItemIds: uiState.savedItemIds, callbacks: callbacks
                            )
                        }

                        if !uiState.hidesWeekendSection {
                            feedSection(
                                title: "This weekend", sectionState: uiState.weekend,
                                emptyTitle: "Nothing planned this weekend yet",
                                emptyDescription: "Check back soon, increase your radius, or explore another city.",
                                onRadiusAction: { viewModel.onAction(.openLocationSelector) }, onExploreAction: onExplore,
                                onSeeAll: { onSeeAll(.weekend) }, onRetry: { viewModel.onAction(.retrySection(.weekend)) },
                                zone: uiState.activeTimeZone, savedItemIds: uiState.savedItemIds, callbacks: callbacks
                            )
                        }

                        if !uiState.hidesSpecialsSection {
                            feedSection(
                                title: "Nearby specials", sectionState: uiState.specials,
                                emptyTitle: "No active specials found",
                                emptyDescription: "Browse local businesses to see what's available.",
                                onRadiusAction: nil, onExploreAction: onExplore, exploreLabel: "Browse local businesses",
                                onSeeAll: { onSeeAll(.specials) }, onRetry: { viewModel.onAction(.retrySection(.specials)) },
                                zone: uiState.activeTimeZone, savedItemIds: uiState.savedItemIds, callbacks: callbacks
                            )
                        }

                        if !uiState.hidesNewBusinessesSection {
                            feedSection(
                                title: "New local businesses", sectionState: uiState.newBusinesses,
                                emptyTitle: "No businesses found in this area",
                                emptyDescription: "Try increasing your radius.",
                                onRadiusAction: { viewModel.onAction(.openLocationSelector) }, onExploreAction: nil,
                                onSeeAll: { onSeeAll(.newBusinesses) }, onRetry: { viewModel.onAction(.retrySection(.newBusinesses)) },
                                zone: uiState.activeTimeZone, savedItemIds: uiState.savedItemIds, callbacks: callbacks
                            )
                        }

                        if let lastRefresh = uiState.lastSuccessfulRefresh {
                            Text("Last updated \(formatLastRefresh(lastRefresh, uiState.activeTimeZone))")
                                .font(LocalBuzzTextStyles.labelSmall)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                                .padding(.horizontal, LocalBuzzDimens.space16)
                        }
                    }
                    .padding(.vertical, LocalBuzzDimens.space16)
                }
            }
        }
        .sheet(isPresented: Binding(get: { uiState.isLocationSheetOpen }, set: { if !$0 { viewModel.onAction(.dismissLocationSelector) } })) {
            HomeLocationSheetContent(uiState: uiState, onAction: viewModel.onAction)
        }
        .sheet(isPresented: Binding(get: { uiState.reportSheet != nil }, set: { if !$0 { viewModel.onAction(.dismissReportSheet) } })) {
            if let reportSheet = uiState.reportSheet {
                ReportDialog(state: reportSheet, onAction: viewModel.onAction, onDismiss: { viewModel.onAction(.dismissReportSheet) })
            }
        }
    }

    @ViewBuilder
    private func locationRadiusRow(_ uiState: HomeUiState) -> some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 0) {
                Text(uiState.activeLocation?.sourceDescription ?? "Location not configured")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                if uiState.activeLocation != nil {
                    Text("Within \(uiState.activeRadiusMiles) miles")
                        .font(LocalBuzzTextStyles.bodySmall)
                }
            }
            Spacer()
            Button("Change") { viewModel.onAction(.openLocationSelector) }
                .font(LocalBuzzTextStyles.labelLarge)
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
    }

    @ViewBuilder
    private func feedSection(
        title: String,
        sectionState: SectionUiState<FeedItem>,
        emptyTitle: String,
        emptyDescription: String,
        onRadiusAction: (() -> Void)?,
        onExploreAction: (() -> Void)?,
        exploreLabel: String = "Explore another city",
        onSeeAll: @escaping () -> Void,
        onRetry: @escaping () -> Void,
        zone: TimeZone,
        savedItemIds: Set<String>,
        callbacks: FeedItemCallbacks
    ) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            SectionHeader(title: title, seeAllLabel: "See all", onSeeAllClick: onSeeAll)
            switch sectionState {
            case .loading:
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: LocalBuzzDimens.space12) {
                        SkeletonCard()
                        SkeletonCard()
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                }
            case .error(let error):
                ErrorState(message: error.toHomeErrorMessage(), onRetry: onRetry, debugDetails: error.debugDetailsOrNil())
                    .padding(.horizontal, LocalBuzzDimens.space16)
            case .empty:
                EmptyState(
                    title: emptyTitle, description: emptyDescription,
                    primaryActionLabel: onRadiusAction != nil ? "Increase radius" : (onExploreAction != nil ? exploreLabel : nil),
                    onPrimaryAction: onRadiusAction ?? onExploreAction,
                    secondaryActionLabel: onRadiusAction != nil ? onExploreAction.map { _ in exploreLabel } : nil,
                    onSecondaryAction: onRadiusAction != nil ? onExploreAction : nil
                )
                .padding(.horizontal, LocalBuzzDimens.space16)
            case .content(let items, _):
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(items, id: \.id) { item in
                            FeedItemCard(item: item, isSaved: item.isSaved(savedItemIds), zone: zone, now: Date(), callbacks: callbacks, width: 240)
                        }
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                }
            }
        }
    }
}

private func offlineBannerText(_ state: HomeOfflineState, _ lastRefresh: Date?) -> String {
    switch state {
    case .offlineNoCache: return "You're offline and we don't have saved results yet."
    case .offlineCached:
        if let lastRefresh { return "You're offline — showing saved results from \(formatLastRefresh(lastRefresh, .current))" }
        return "You're offline — showing saved results."
    case .stale: return "Showing results from \(lastRefresh.map { formatLastRefresh($0, .current) } ?? "earlier") — pull to refresh."
    case .onlineRefreshing, .onlineFresh: return ""
    }
}

private func formatLastRefresh(_ date: Date, _ zone: TimeZone) -> String {
    let formatter = DateFormatter()
    formatter.dateFormat = "h:mm a"
    formatter.timeZone = zone
    formatter.locale = Locale(identifier: "en_US")
    return formatter.string(from: date)
}

/// A minimal pull-to-refresh wrapper — `ScrollView` has no built-in
/// `.refreshable` equivalent that also reports an externally-driven
/// `isRefreshing` (Home's own `.refresh` action can be triggered by anything,
/// not just the gesture), so this uses SwiftUI's native `.refreshable`
/// modifier and ignores `isRefreshing` for the spinner's own visual state
/// (the system spinner already shows/hides itself around the async closure).
private struct RefreshableScrollView<Content: View>: View {
    let isRefreshing: Bool
    let onRefresh: () -> Void
    @ViewBuilder let content: () -> Content

    var body: some View {
        ScrollView {
            content()
        }
        .refreshable {
            onRefresh()
        }
    }
}
