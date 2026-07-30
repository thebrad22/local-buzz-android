import SwiftUI

struct EditTripScreen: View {
    @ObservedObject var viewModel: EditTripViewModel
    let onNavigateBack: () -> Void
    let onSaved: () -> Void
    let onDeleted: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen(message: "Loading…")
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                        LocalBuzzTextField(value: Binding(get: { uiState.name }, set: { viewModel.onAction(.nameChanged($0)) }), label: "Trip name", errorText: uiState.fieldErrors["name"])

                        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                            Text("Start date").font(LocalBuzzTextStyles.titleSmall)
                            DatePicker(
                                "", selection: Binding(get: { uiState.startDate?.asUTCDate ?? Date() }, set: { viewModel.onAction(.startDateChanged(CalendarDate.from(date: $0, zone: TimeZone(identifier: "UTC")!))) }),
                                displayedComponents: .date
                            )
                            .labelsHidden()
                            .environment(\.timeZone, TimeZone(identifier: "UTC")!)
                        }
                        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                            Text("End date").font(LocalBuzzTextStyles.titleSmall)
                            DatePicker(
                                "", selection: Binding(get: { uiState.endDate?.asUTCDate ?? Date() }, set: { viewModel.onAction(.endDateChanged(CalendarDate.from(date: $0, zone: TimeZone(identifier: "UTC")!))) }),
                                displayedComponents: .date
                            )
                            .labelsHidden()
                            .environment(\.timeZone, TimeZone(identifier: "UTC")!)
                            if let error = uiState.fieldErrors["endDate"] { Text(error).foregroundStyle(LocalBuzzColors.error).font(LocalBuzzTextStyles.bodySmall) }
                        }

                        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                            Text("Interests").font(LocalBuzzTextStyles.titleSmall)
                            FilterChipRow(
                                options: InterestCategory.allCases.map { FilterChipOption(id: $0.rawValue, label: $0.displayName) },
                                selectedIds: uiState.interests,
                                onToggle: { viewModel.onAction(.interestToggled($0.id)) }
                            )
                        }

                        HStack {
                            Text("Archive this trip").font(LocalBuzzTextStyles.titleSmall)
                            Spacer()
                            Toggle("", isOn: Binding(get: { uiState.status == .archived }, set: { _ in viewModel.onAction(.archiveToggled) }))
                                .labelsHidden()
                        }

                        if let error = uiState.saveError {
                            Text(error).foregroundStyle(LocalBuzzColors.error)
                        }
                        PrimaryButton(text: "Save changes", onClick: { viewModel.onAction(.save) }, isLoading: uiState.isSaving)
                        Button("Delete trip", role: .destructive) { viewModel.onAction(.requestDelete) }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("Edit trip")
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { uiState.pendingDelete }, set: { if !$0 { viewModel.onAction(.dismissDelete) } }),
            title: "Delete this trip?",
            text: "This permanently deletes the trip and its entire itinerary. This can't be undone.",
            confirmLabel: "Delete",
            isDestructive: true,
            onConfirm: { viewModel.onAction(.confirmDelete) },
            onDismiss: { viewModel.onAction(.dismissDelete) }
        )
        .onChange(of: uiState.didSave) { didSave in if didSave { onSaved() } }
        .onChange(of: uiState.didDelete) { didDelete in if didDelete { onDeleted() } }
    }
}
