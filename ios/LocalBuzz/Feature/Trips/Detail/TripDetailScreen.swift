import SwiftUI

struct TripDetailScreen: View {
    @ObservedObject var viewModel: TripDetailViewModel
    let onNavigateBack: () -> Void
    let onEditTrip: () -> Void
    let onOpenMap: () -> Void
    /// Opens the real, source-backed Gemini discovery flow (Chunk 10b) —
    /// per `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1's
    /// "Recommended" integration, this button no longer opens the saved/
    /// nearby-LocalBuzz-events list; see `onAddLocalBuzzEvent` for that.
    let onFindEvents: () -> Void
    let onAddLocalBuzzEvent: () -> Void
    let onOptimize: () -> Void
    let onAddItem: () -> Void
    let onEditItem: (String) -> Void

    @State private var calendarFieldsToPresent: CalendarIntentFields?

    private static let headerDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()
    private static let headerEndDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()
    private static let dayHeaderFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "EEEE, MMM d"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        let uiState = viewModel.uiState
        content(uiState)
            .navigationTitle(uiState.trip?.name ?? "Trip")
            .toolbar {
                if uiState.trip != nil {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        HStack {
                            Button(action: shareTrip) { Image(systemName: LocalBuzzIcons.share) }
                                .accessibilityLabel("Share trip")
                            Button(action: onOpenMap) { Image(systemName: "map") }
                                .accessibilityLabel("View map")
                            Button(action: onEditTrip) { Image(systemName: "pencil") }
                                .accessibilityLabel("Edit trip")
                        }
                    }
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if uiState.trip != nil {
                    Button(action: onAddItem) {
                        Image(systemName: "plus")
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundStyle(LocalBuzzColors.onPrimary)
                            .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                            .background(LocalBuzzColors.primary)
                            .clipShape(Circle())
                            .shadow(radius: 4)
                    }
                    .padding(LocalBuzzDimens.space16)
                    .accessibilityLabel("Add item")
                }
            }
            .localBuzzConfirmationDialog(
                isPresented: Binding(get: { uiState.pendingDeleteItemId != nil }, set: { if !$0 { viewModel.onAction(.dismissDeleteItem) } }),
                title: "Remove this item?",
                text: "This removes it from your itinerary. This can't be undone.",
                confirmLabel: "Remove",
                isDestructive: true,
                onConfirm: { viewModel.onAction(.confirmDeleteItem) },
                onDismiss: { viewModel.onAction(.dismissDeleteItem) }
            )
            .alert(
                "",
                isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
            ) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(uiState.transientMessage ?? "")
            }
            .sheet(item: $calendarFieldsToPresent) { fields in
                CalendarEventEditView(fields: fields, onFinished: { calendarFieldsToPresent = nil })
            }
    }

    @ViewBuilder
    private func content(_ uiState: TripDetailUiState) -> some View {
        if uiState.isLoading && uiState.trip == nil {
            LoadingScreen(message: "Loading trip…")
        } else if uiState.error != nil && uiState.trip == nil {
            ErrorState(message: "We couldn't load this trip.", onRetry: { viewModel.onAction(.retry) })
        } else if let trip = uiState.trip {
            VStack(spacing: 0) {
                if uiState.isOffline {
                    OfflineBanner(message: "You're offline — showing saved trip data")
                }
                tripHeader(trip)
                if !uiState.hasAnyItems {
                    EmptyState(
                        title: "No items yet",
                        description: "Add LocalBuzz events, or custom items like meals and travel, to build your itinerary.",
                        icon: LocalBuzzIcons.tripsOutlined,
                        primaryActionLabel: "Add an item",
                        onPrimaryAction: onAddItem
                    )
                    .frame(maxHeight: .infinity)
                } else {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                            ForEach(uiState.days) { day in
                                daySectionHeader(day.date)
                                if day.items.isEmpty {
                                    Text("Nothing planned yet.")
                                        .font(LocalBuzzTextStyles.bodyMedium)
                                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                                        .padding(.horizontal, LocalBuzzDimens.space16)
                                        .padding(.vertical, LocalBuzzDimens.space8)
                                } else {
                                    ForEach(Array(day.items.enumerated()), id: \.element.id) { index, model in
                                        ItineraryItemCard(
                                            model: model,
                                            onClick: { onEditItem(model.item.id) },
                                            onMoveUp: index > 0 ? { viewModel.onAction(.moveItemUp(itemId: model.item.id)) } : nil,
                                            onMoveDown: index < day.items.count - 1 ? { viewModel.onAction(.moveItemDown(itemId: model.item.id)) } : nil,
                                            onDelete: { viewModel.onAction(.requestDeleteItem(itemId: model.item.id)) },
                                            onAddToCalendar: { addToCalendar(model.item, trip: trip) }
                                        )
                                        .padding(.horizontal, LocalBuzzDimens.space16)
                                        .padding(.vertical, LocalBuzzDimens.space4)
                                    }
                                }
                            }
                            if !uiState.unscheduledItems.isEmpty {
                                daySectionHeader(nil)
                                ForEach(uiState.unscheduledItems) { model in
                                    ItineraryItemCard(
                                        model: model, onClick: { onEditItem(model.item.id) }, onMoveUp: nil, onMoveDown: nil,
                                        onDelete: { viewModel.onAction(.requestDeleteItem(itemId: model.item.id)) }, onAddToCalendar: {}
                                    )
                                    .padding(.horizontal, LocalBuzzDimens.space16)
                                    .padding(.vertical, LocalBuzzDimens.space4)
                                }
                            }
                        }
                        .padding(.bottom, LocalBuzzDimens.space32)
                    }
                }
            }
        }
    }

    private func tripHeader(_ trip: Trip) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            if let destination = trip.destinationLabel, !destination.isEmpty {
                Text(destination).font(LocalBuzzTextStyles.bodyLarge)
            }
            Text("\(Self.headerDateFormatter.string(from: trip.startDate.asUTCDate)) – \(Self.headerEndDateFormatter.string(from: trip.endDate.asUTCDate))")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            HStack(spacing: LocalBuzzDimens.space8) {
                SecondaryButton(text: "Find Events", onClick: onFindEvents, fullWidth: false, icon: "magnifyingglass")
                SecondaryButton(text: "Optimize", onClick: onOptimize, fullWidth: false, icon: "sparkles")
            }
            .padding(.top, LocalBuzzDimens.space8)
            SecondaryButton(text: "Add LocalBuzz Event", onClick: onAddLocalBuzzEvent, fullWidth: false, icon: LocalBuzzIcons.tripsOutlined)
                .padding(.top, LocalBuzzDimens.space8)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func daySectionHeader(_ date: CalendarDate?) -> some View {
        Text(date.map { Self.dayHeaderFormatter.string(from: $0.asUTCDate) } ?? "Unscheduled")
            .font(LocalBuzzTextStyles.titleMedium)
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.vertical, LocalBuzzDimens.space8)
            .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func shareTrip() {
        guard let trip = viewModel.uiState.trip else { return }
        let days = viewModel.uiState.days.map { DayGrouper.Day(date: $0.date, items: $0.items.map { $0.item }) }
        ExternalIntents.launchShare(text: TripShareTextBuilder.buildTripShareText(trip: trip, days: days))
    }

    private func addToCalendar(_ item: TripItem, trip: Trip) {
        calendarFieldsToPresent = ItineraryCalendarFields.buildFields(item: item, fallbackTimezone: trip.timezone)
    }
}
