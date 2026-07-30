import SwiftUI

/// Trips tab root — mirrors Android's `TripsRoute`/`TripsScreen`.
struct TripsScreen: View {
    @ObservedObject var viewModel: TripsViewModel
    let onCreateTrip: () -> Void
    let onOpenTrip: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Trips")

            Picker("Tab", selection: Binding(
                get: { uiState.selectedTab },
                set: { viewModel.onAction(.tabSelected($0)) }
            )) {
                ForEach(TripsTab.allCases, id: \.self) { tab in
                    Text(tab.label).tag(tab)
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.vertical, LocalBuzzDimens.space8)

            if uiState.isOffline && !uiState.currentTabTrips.isEmpty {
                OfflineBanner(message: "You're offline — showing saved trips")
            }

            content(uiState)
        }
        .overlay(alignment: .bottomTrailing) {
            Button(action: onCreateTrip) {
                Image(systemName: "plus")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(LocalBuzzColors.onPrimary)
                    .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                    .background(LocalBuzzColors.primary)
                    .clipShape(Circle())
                    .shadow(radius: 4)
            }
            .padding(LocalBuzzDimens.space16)
            .accessibilityLabel("Create trip")
        }
        .navigationBarHidden(true)
    }

    @ViewBuilder
    private func content(_ uiState: TripsUiState) -> some View {
        if uiState.isSignedOut {
            EmptyState(title: "Sign in to plan a trip", description: "Your trips and itineraries are tied to your LocalBuzz account.", icon: LocalBuzzIcons.tripsOutlined)
                .frame(maxHeight: .infinity)
        } else if uiState.isLoading && uiState.currentTabTrips.isEmpty {
            LoadingScreen(message: "Loading your trips…")
        } else if uiState.error != nil && uiState.currentTabTrips.isEmpty {
            ErrorState(message: "We couldn't load your trips right now.", onRetry: { viewModel.onAction(.retry) })
                .frame(maxHeight: .infinity)
        } else if uiState.currentTabTrips.isEmpty {
            EmptyState(
                title: emptyTitle(uiState.selectedTab),
                description: "Plan a trip to build a day-by-day itinerary of nearby events and specials.",
                icon: LocalBuzzIcons.tripsOutlined,
                primaryActionLabel: uiState.selectedTab == .upcoming ? "Create a trip" : nil,
                onPrimaryAction: uiState.selectedTab == .upcoming ? onCreateTrip : nil
            )
            .frame(maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: LocalBuzzDimens.space12) {
                    ForEach(uiState.currentTabTrips) { card in
                        TripCard(model: card, onClick: { onOpenTrip(card.trip.id) })
                    }
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
    }

    private func emptyTitle(_ tab: TripsTab) -> String {
        switch tab {
        case .upcoming: return "No upcoming trips yet"
        case .past: return "No past trips yet"
        case .archived: return "No archived trips"
        }
    }
}
