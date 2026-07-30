import SwiftUI

struct ItemEditorScreen: View {
    @ObservedObject var viewModel: ItemEditorViewModel
    let onNavigateBack: () -> Void
    let onSaved: () -> Void
    let onDeleted: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen(message: "Loading…")
            } else if uiState.loadError {
                ErrorState(message: "We couldn't load this item.", onRetry: onNavigateBack)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                        if !uiState.isEditMode {
                            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                                Text("Type").font(LocalBuzzTextStyles.titleSmall)
                                HStack(spacing: LocalBuzzDimens.space8) {
                                    ForEach(editableItemTypes, id: \.self) { type in
                                        let selected = uiState.itemType == type
                                        Button(action: { viewModel.onAction(.typeChanged(type)) }) {
                                            Text(type.rawValue.capitalized)
                                                .font(LocalBuzzTextStyles.label)
                                                .padding(.horizontal, LocalBuzzDimens.space16)
                                                .padding(.vertical, LocalBuzzDimens.space8)
                                                .background(selected ? LocalBuzzColors.secondaryContainer : LocalBuzzColors.surfaceVariant)
                                                .foregroundStyle(selected ? LocalBuzzColors.onSecondaryContainer : LocalBuzzColors.onSurfaceVariant)
                                                .clipShape(Capsule())
                                        }
                                    }
                                }
                            }
                        } else if uiState.isFactLocked {
                            Text("This item comes from a LocalBuzz event — only its schedule, fixed status, and notes can be edited here.")
                                .font(LocalBuzzTextStyles.bodySmall)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }

                        LocalBuzzTextField(
                            value: Binding(get: { uiState.title }, set: { viewModel.onAction(.titleChanged($0)) }),
                            label: "Title", errorText: uiState.fieldErrors["title"], enabled: !uiState.isFactLocked
                        )

                        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                            Text("Date").font(LocalBuzzTextStyles.titleSmall)
                            HStack {
                                DatePicker(
                                    "", selection: Binding(get: { uiState.date?.asUTCDate ?? Date() }, set: { viewModel.onAction(.dateChanged(CalendarDate.from(date: $0, zone: TimeZone(identifier: "UTC")!))) }),
                                    displayedComponents: .date
                                )
                                .labelsHidden()
                                .environment(\.timeZone, TimeZone(identifier: "UTC")!)
                                if uiState.date != nil {
                                    Button("Clear") { viewModel.onAction(.dateCleared) }
                                }
                            }
                            if let error = uiState.fieldErrors["date"] { Text(error).foregroundStyle(LocalBuzzColors.error).font(LocalBuzzTextStyles.bodySmall) }
                        }

                        HStack(spacing: LocalBuzzDimens.space8) {
                            LocalBuzzTextField(value: Binding(get: { uiState.startTime ?? "" }, set: { viewModel.onAction(.startTimeChanged($0)) }), label: "Start time", placeholder: "HH:mm", errorText: uiState.fieldErrors["startTime"])
                            LocalBuzzTextField(value: Binding(get: { uiState.endTime ?? "" }, set: { viewModel.onAction(.endTimeChanged($0)) }), label: "End time", placeholder: "HH:mm", errorText: uiState.fieldErrors["endTime"])
                        }

                        LocalBuzzTextField(value: Binding(get: { uiState.venueName }, set: { viewModel.onAction(.venueChanged($0)) }), label: "Venue", enabled: !uiState.isFactLocked)
                        LocalBuzzTextField(value: Binding(get: { uiState.addressLine1 }, set: { viewModel.onAction(.addressLine1Changed($0)) }), label: "Address", enabled: !uiState.isFactLocked)
                        HStack(spacing: LocalBuzzDimens.space8) {
                            LocalBuzzTextField(value: Binding(get: { uiState.city }, set: { viewModel.onAction(.cityChanged($0)) }), label: "City", enabled: !uiState.isFactLocked)
                            LocalBuzzTextField(value: Binding(get: { uiState.state }, set: { viewModel.onAction(.stateChanged($0)) }), label: "State", enabled: !uiState.isFactLocked)
                        }
                        HStack(spacing: LocalBuzzDimens.space8) {
                            LocalBuzzTextField(value: Binding(get: { uiState.latitude }, set: { viewModel.onAction(.latitudeChanged($0)) }), label: "Latitude (optional)", errorText: uiState.fieldErrors["coordinates"], keyboardType: .decimalPad, enabled: !uiState.isFactLocked)
                            LocalBuzzTextField(value: Binding(get: { uiState.longitude }, set: { viewModel.onAction(.longitudeChanged($0)) }), label: "Longitude (optional)", keyboardType: .decimalPad, enabled: !uiState.isFactLocked)
                        }
                        LocalBuzzTextField(value: Binding(get: { uiState.costLabel }, set: { viewModel.onAction(.costLabelChanged($0)) }), label: "Cost (optional)", enabled: !uiState.isFactLocked)
                        LocalBuzzTextField(value: Binding(get: { uiState.notes }, set: { viewModel.onAction(.notesChanged($0)) }), label: "Notes", errorText: uiState.fieldErrors["notes"])

                        HStack {
                            VStack(alignment: .leading, spacing: 0) {
                                Text("Fixed").font(LocalBuzzTextStyles.titleSmall)
                                Text("Fixed items never move during Basic Optimization.")
                                    .font(LocalBuzzTextStyles.bodySmall)
                                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                            Spacer()
                            Toggle("", isOn: Binding(get: { uiState.isFixed }, set: { viewModel.onAction(.isFixedChanged($0)) })).labelsHidden()
                        }

                        if let error = uiState.saveError { Text(error).foregroundStyle(LocalBuzzColors.error) }
                        PrimaryButton(text: "Save", onClick: { viewModel.onAction(.save) }, isLoading: uiState.isSaving)
                        if uiState.isEditMode {
                            Button("Remove from trip", role: .destructive) { viewModel.onAction(.requestDelete) }
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle(uiState.isEditMode ? "Edit item" : "Add item")
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { uiState.pendingDelete }, set: { if !$0 { viewModel.onAction(.dismissDelete) } }),
            title: "Remove this item?", text: "This removes it from your itinerary.", confirmLabel: "Remove", isDestructive: true,
            onConfirm: { viewModel.onAction(.confirmDelete) }, onDismiss: { viewModel.onAction(.dismissDelete) }
        )
        .onChange(of: uiState.didSave) { didSave in if didSave { onSaved() } }
        .onChange(of: uiState.didDelete) { didDelete in if didDelete { onDeleted() } }
    }
}
