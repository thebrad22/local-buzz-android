import SwiftUI

/// Reuses Chunk 6's `ExploreGoogleMapView`/`MapsAvailability` (the Google
/// Maps SDK wrapper) rather than reimplementing a second `GMSMapView`
/// bridge, per this chunk's brief ("reuse the wrapper, don't reimplement").
/// Trip item markers are mapped onto `ExploreMapMarker` with a fixed
/// `.events` type (a consistent blue pin) since itinerary items aren't
/// events/specials/businesses and don't need Explore's three-color scheme.
/// Mirrors Android's `TripMapScreen`.
struct TripMapScreen: View {
    @ObservedObject var viewModel: TripMapViewModel
    let onNavigateBack: () -> Void

    @State private var recenterToken = 0

    private static let dayFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            if !uiState.availableDays.isEmpty {
                dayFilterRow(uiState)
            }
            content(uiState)
        }
        .navigationTitle("Trip map")
        .toolbar {
            if MapsAvailability.isConfigured() {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: { viewModel.onAction(.toggleListView) }) {
                        Image(systemName: uiState.showList ? "map" : "list.bullet")
                    }
                    .accessibilityLabel("Toggle list view")
                }
            }
        }
    }

    @ViewBuilder
    private func content(_ uiState: TripMapUiState) -> some View {
        if uiState.isLoading {
            LoadingScreen(message: "Loading map…")
        } else if uiState.error != nil {
            ErrorState(message: "We couldn't load this trip's map.", onRetry: { viewModel.onAction(.retry) })
        } else if !MapsAvailability.isConfigured() {
            mapSetupRequired
        } else if uiState.markers.isEmpty && !uiState.showList {
            EmptyState(title: "No locations to show", description: "Items on this day don't have coordinates yet.", icon: LocalBuzzIcons.distance)
        } else if uiState.showList {
            itemListFallback(uiState.itemsForSelectedScope)
        } else {
            ZStack(alignment: .bottom) {
                tripGoogleMap(uiState)
                if let item = uiState.selectedItem {
                    selectedItemCard(item)
                        .padding(LocalBuzzDimens.space16)
                }
            }
        }
    }

    private func dayFilterRow(_ uiState: TripMapUiState) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: LocalBuzzDimens.space8) {
                dayChip(label: "All days", selected: uiState.selectedDay == nil) { viewModel.onAction(.daySelected(nil)) }
                ForEach(uiState.availableDays, id: \.self) { day in
                    dayChip(label: Self.dayFormatter.string(from: day.asUTCDate), selected: uiState.selectedDay == day) {
                        viewModel.onAction(.daySelected(day))
                    }
                }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.vertical, LocalBuzzDimens.space8)
        }
    }

    private func dayChip(label: String, selected: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            Text(label)
                .font(LocalBuzzTextStyles.label)
                .padding(.horizontal, LocalBuzzDimens.space16)
                .padding(.vertical, LocalBuzzDimens.space8)
                .background(selected ? LocalBuzzColors.secondaryContainer : LocalBuzzColors.surfaceVariant)
                .foregroundStyle(selected ? LocalBuzzColors.onSecondaryContainer : LocalBuzzColors.onSurfaceVariant)
                .clipShape(Capsule())
        }
    }

    private func tripGoogleMap(_ uiState: TripMapUiState) -> some View {
        let markers = uiState.markers.compactMap { item -> ExploreMapMarker? in
            guard let geo = item.geo else { return nil }
            return ExploreMapMarker(id: item.id, position: geo, type: .events, title: item.title, category: nil)
        }
        return ExploreGoogleMapView(
            markers: markers,
            onMarkerTap: { id in viewModel.onAction(.itemSelected(id)) },
            onCameraMoved: { _, _ in },
            recenterToken: recenterToken
        )
    }

    private func selectedItemCard(_ item: TripItem) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(item.title).font(LocalBuzzTextStyles.titleMedium)
            if let venue = item.venueName, !venue.isEmpty {
                Text(venue).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            Text(item.startTime ?? "Time TBD").font(LocalBuzzTextStyles.bodySmall)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
    }

    private func itemListFallback(_ items: [TripItem]) -> some View {
        Group {
            if items.isEmpty {
                EmptyState(title: "No items on this day", description: "Add an item to see it here.", icon: LocalBuzzIcons.emptyInbox)
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                        ForEach(items) { item in
                            VStack(alignment: .leading, spacing: 0) {
                                Text(item.title).font(LocalBuzzTextStyles.titleMedium)
                                Text(item.geo != nil ? (item.venueName ?? "Location set") : "Location unknown")
                                    .font(LocalBuzzTextStyles.bodySmall)
                                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                            .padding(LocalBuzzDimens.space16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(LocalBuzzColors.surface)
                            .clipShape(.localBuzzMedium)
                        }
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                    .padding(.vertical, LocalBuzzDimens.space4)
                }
            }
        }
    }

    private var mapSetupRequired: some View {
        EmptyState(
            title: "Map setup required",
            description: "This build doesn't have a Google Maps API key configured yet. Use the list view to see your itinerary's locations in the meantime.",
            icon: LocalBuzzIcons.distance
        )
    }
}
