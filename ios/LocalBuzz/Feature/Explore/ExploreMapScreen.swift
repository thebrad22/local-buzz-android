import SwiftUI

/// Google Maps mode: markers built from the same `FeedItem` list list mode
/// renders, marker tap → bottom card → "View details", map tap deselects,
/// "Search this area" once the camera has moved and settled. Mirrors
/// Android's `feature.explore.ExploreMapScreen`.
struct ExploreMapScreen: View {
    @ObservedObject var viewModel: ExploreViewModel
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void

    @State private var recenterToken = 0
    @State private var pendingSearchCenter: (lat: Double, lng: Double)?

    var body: some View {
        let uiState = viewModel.uiState
        ZStack {
            if uiState.offlineState == .offlineNoCache {
                VStack {
                    OfflineBanner(message: "Map results may be out of date")
                    Spacer()
                }
            }

            if !MapsAvailability.isConfigured() {
                EmptyState(
                    title: "Map setup required",
                    description: "The Google Maps API key hasn't been configured for this build yet.",
                    primaryActionLabel: "Switch to list",
                    onPrimaryAction: { viewModel.onAction(.displayModeChanged(.list)) }
                )
            } else if case .initialLoading = uiState.resultsStatus {
                ProgressView()
            } else {
                mapContent(uiState)
            }
        }
        .navigationTitle("Map")
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button {
                    viewModel.onAction(.displayModeChanged(.list))
                } label: {
                    Label("List", systemImage: "list.bullet")
                }
            }
        }
    }

    @ViewBuilder
    private func mapContent(_ uiState: ExploreUiState) -> some View {
        let items: [FeedItem] = {
            if case .content(let items, _, _) = uiState.resultsStatus { return items }
            return []
        }()
        let markers = items.toMapMarkers()

        ZStack(alignment: .bottom) {
            ExploreGoogleMapView(
                markers: markers,
                onMarkerTap: { id in viewModel.onAction(.markerSelected(id)) },
                onCameraMoved: { lat, lng in pendingSearchCenter = (lat, lng) },
                recenterToken: recenterToken
            )
            .ignoresSafeArea(edges: .bottom)

            if markers.isEmpty {
                EmptyState(title: "No results here", description: "Try a different area or clear your filters.")
            }

            VStack {
                if let pendingSearchCenter {
                    Button("Search this area") {
                        viewModel.onAction(.searchThisArea(latitude: pendingSearchCenter.lat, longitude: pendingSearchCenter.lng))
                        self.pendingSearchCenter = nil
                    }
                    .buttonStyle(.borderedProminent)
                    .padding(.top, LocalBuzzDimens.space12)
                }
                Spacer()
            }

            if let selectedId = uiState.selectedMapItemId, let selectedItem = items.first(where: { $0.id == selectedId }) {
                selectedResultCard(selectedItem)
                    .padding(LocalBuzzDimens.space16)
            }
        }
        .overlay(alignment: .bottomTrailing) {
            Button {
                recenterToken += 1
                pendingSearchCenter = nil
            } label: {
                Image(systemName: "location.fill")
                    .padding()
                    .background(LocalBuzzColors.surface)
                    .clipShape(Circle())
            }
            .padding(LocalBuzzDimens.space16)
            .accessibilityLabel("Recenter")
        }
    }

    private func selectedResultCard(_ item: FeedItem) -> some View {
        let title: String
        switch item {
        case .event(let e): title = e.event.title
        case .special(let s): title = s.special.title
        case .business(let b): title = b.business.name
        }
        return VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(title).font(LocalBuzzTextStyles.titleMedium)
            Text(DistanceFormatter.format(item.distanceMiles)).font(LocalBuzzTextStyles.bodyMedium)
            HStack {
                Spacer()
                Button("View details") {
                    switch item {
                    case .event(let e): onOpenEvent(e.event.id)
                    case .special(let s): onOpenSpecial(s.special.id)
                    case .business(let b): onOpenBusiness(b.business.id)
                    }
                }
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
    }
}
