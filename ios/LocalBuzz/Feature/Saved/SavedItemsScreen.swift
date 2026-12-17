import SwiftUI

/// Mirrors Android's `SavedItemsScreen`: three tabs (Events/Specials/
/// Businesses), a per-tab sort menu, resolved entity rows, and remove-only
/// "no longer available" rows.
struct SavedItemsScreen: View {
    @ObservedObject var viewModel: SavedViewModel
    let onNavigateBack: () -> Void
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void
    let onOpenBusiness: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            Picker("Saved tab", selection: Binding(
                get: { uiState.selectedTab },
                set: { viewModel.onAction(.selectTab($0)) }
            )) {
                ForEach(SavedTab.allCases, id: \.self) { tab in Text(tab.label).tag(tab) }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.vertical, LocalBuzzDimens.space8)

            if uiState.isLoading {
                LoadingScreen()
            } else if let message = uiState.errorMessage, uiState.currentList.isEmpty {
                ErrorState(message: message, onRetry: { viewModel.onAction(.retry) })
            } else if uiState.currentList.isEmpty {
                EmptyState(
                    title: "Nothing saved yet",
                    description: "Bookmark \(uiState.selectedTab.label.lowercased()) to find them here.",
                    icon: LocalBuzzIcons.emptyInbox
                )
            } else {
                sortRow(uiState)
                ScrollView {
                    LazyVStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(uiState.currentList, id: \.savedItem.id) { entry in
                            row(entry, isUnsavePending: uiState.pendingUnsaveIds.contains(entry.savedItem.id))
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("Saved items")
        .navigationBarTitleDisplayMode(.inline)
        .alert(
            "",
            isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(uiState.transientMessage ?? "")
        }
    }

    private func sortRow(_ uiState: SavedUiState) -> some View {
        let label: String
        switch uiState.selectedTab {
        case .events: label = uiState.eventSort.label
        case .specials: label = uiState.specialSort.label
        case .businesses: label = uiState.businessSort.label
        }
        return HStack {
            Spacer()
            Menu("Sort: \(label)") {
                switch uiState.selectedTab {
                case .events:
                    ForEach(EventSortOption.allCases, id: \.self) { option in
                        Button(option.label) { viewModel.onAction(.changeEventSort(option)) }
                    }
                case .specials:
                    ForEach(SpecialSortOption.allCases, id: \.self) { option in
                        Button(option.label) { viewModel.onAction(.changeSpecialSort(option)) }
                    }
                case .businesses:
                    ForEach(BusinessSortOption.allCases, id: \.self) { option in
                        Button(option.label) { viewModel.onAction(.changeBusinessSort(option)) }
                    }
                }
            }
            .font(LocalBuzzTextStyles.labelLarge)
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space8)
    }

    private func row(_ entry: SavedEntry, isUnsavePending: Bool) -> some View {
        let isOpenable: Bool = { if case .unavailable = entry { return false } else { return true } }()
        return HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                rowContent(entry)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture { if isOpenable { open(entry) } }
            .accessibilityAddTraits(isOpenable ? .isButton : [])
            Button { viewModel.onAction(.unsave(entry)) } label: {
                Image(systemName: LocalBuzzIcons.saved)
                    .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
            }
            .disabled(isUnsavePending)
            .accessibilityLabel("Remove from saved")
        }
        .padding(LocalBuzzDimens.space16)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }

    @ViewBuilder
    private func rowContent(_ entry: SavedEntry) -> some View {
        switch entry {
        case .event(_, let event, let distance):
            Text(event.title).font(LocalBuzzTextStyles.titleSmall)
            Text(Self.eventDateText(event)).font(LocalBuzzTextStyles.bodySmall)
            if event.status == .cancelled {
                Text("Cancelled").font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
            }
            if event.status == .expired {
                Text("Ended").font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            distanceText(distance)
        case .special(_, let special, let businessName, let distance):
            Text(special.title).font(LocalBuzzTextStyles.titleSmall)
            if let businessName { Text(businessName).font(LocalBuzzTextStyles.bodySmall) }
            Text(Self.specialExpirationText(special, now: Date())).font(LocalBuzzTextStyles.bodySmall)
            distanceText(distance)
        case .business(_, let business, let distance):
            Text(business.name).font(LocalBuzzTextStyles.titleSmall)
            Text(business.category).font(LocalBuzzTextStyles.bodySmall)
            distanceText(distance)
        case .unavailable:
            Text("This item is no longer available").font(LocalBuzzTextStyles.titleSmall)
        }
    }

    @ViewBuilder
    private func distanceText(_ distance: Double?) -> some View {
        if let distance {
            Text("\(DistanceFormatter.format(distance)) away").font(LocalBuzzTextStyles.bodySmall)
        }
    }

    private func open(_ entry: SavedEntry) {
        switch entry {
        case .event(_, let event, _): onOpenEvent(event.id)
        case .special(_, let special, _, _): onOpenSpecial(special.id)
        case .business(_, let business, _): onOpenBusiness(business.id)
        case .unavailable: break
        }
    }

    // MARK: Pure helpers (unit-tested in Chunk7DetailTests)

    /// ISO `yyyy-MM-dd` in the event's own zone, matching Android's
    /// `LocalDate.toString()`.
    static func eventDateText(_ event: Event) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = event.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: event.startAt)
    }

    static func specialExpirationText(_ special: Special, now: Date) -> String {
        let zone = special.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        return special.expiresAt > now
            ? SpecialExpirationFormatter.format(expiresAt: special.expiresAt, now: now, zone: zone)
            : "Expired"
    }
}
