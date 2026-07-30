import SwiftUI

struct AddEventScreen: View {
    @ObservedObject var viewModel: AddEventViewModel
    let onNavigateBack: () -> Void
    let onOpenEvent: (String) -> Void

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()
    private static let endDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen(message: "Loading events…")
            } else if uiState.error != nil {
                ErrorState(message: "We couldn't load events.", onRetry: { viewModel.onAction(.retry) })
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                        tripScopeCard(uiState)
                        if let discovery = uiState.discoveryResult, discovery.status != .ok {
                            discoveryStatusCard(discovery)
                        }
                        if uiState.savedEvents.isEmpty && uiState.nearbyEvents.isEmpty {
                            EmptyState(
                                title: uiState.destinationConfigured ? "No LocalBuzz events found" : "Add a destination to discover events",
                                description: uiState.destinationConfigured
                                    ? "We couldn't find published events near this trip's destination."
                                    : "Set a destination with a resolved location on this trip to see nearby events.",
                                icon: LocalBuzzIcons.emptyInbox
                            )
                        }
                        if !uiState.savedEvents.isEmpty {
                            SectionHeader(title: "Your saved events")
                            ForEach(uiState.savedEvents) { event in
                                eventRow(event, uiState: uiState)
                            }
                        }
                        if !uiState.nearbyEvents.isEmpty {
                            SectionHeader(title: "Near your destination")
                            ForEach(uiState.nearbyEvents) { event in
                                eventRow(event, uiState: uiState)
                            }
                        }
                    }
                    .padding(.vertical, LocalBuzzDimens.space8)
                }
            }
        }
        .navigationTitle("Add LocalBuzz Event")
        .alert(
            "", isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(uiState.transientMessage ?? "")
        }
    }

    private func tripScopeCard(_ uiState: AddEventUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(uiState.destinationLabel ?? "No destination set").font(LocalBuzzTextStyles.titleMedium)
            if let start = uiState.tripStartDate, let end = uiState.tripEndDate {
                Text("\(Self.dateFormatter.string(from: start.asUTCDate)) – \(Self.endDateFormatter.string(from: end.asUTCDate))")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            if !uiState.tripInterests.isEmpty {
                Text("Interests: " + uiState.tripInterests.compactMap { InterestCategory(rawValue: $0)?.displayName }.joined(separator: ", "))
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .padding(.horizontal, LocalBuzzDimens.space16)
    }

    private func discoveryStatusCard(_ discovery: ExternalEventDiscoveryResult) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text("Beyond LocalBuzz").font(LocalBuzzTextStyles.titleSmall)
            Text(discovery.message ?? "External event search isn't available right now.")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space4)
    }

    private func eventRow(_ event: Event, uiState: AddEventUiState) -> some View {
        let isAdded = uiState.addedEventIds.contains(event.id)
        let isAdding = uiState.addingEventId == event.id
        return Button(action: { onOpenEvent(event.id) }) {
            HStack {
                VStack(alignment: .leading, spacing: 0) {
                    Text(event.title).font(LocalBuzzTextStyles.titleMedium)
                    if let venue = event.venueName, !venue.isEmpty {
                        Text(venue).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
                Spacer()
                Button(isAdded ? "Added" : isAdding ? "Adding…" : "Add to trip") {
                    viewModel.onAction(.addEvent(event))
                }
                .disabled(isAdded || isAdding)
            }
            .padding(LocalBuzzDimens.space16)
            .background(LocalBuzzColors.surface)
            .clipShape(.localBuzzMedium)
        }
        .buttonStyle(.plain)
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space4)
    }
}
