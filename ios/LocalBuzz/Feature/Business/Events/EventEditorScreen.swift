import SwiftUI

/// Mirrors Android's `EventEditorScreen`.
struct EventEditorScreen: View {
    @ObservedObject var viewModel: EventEditorViewModel
    let onNavigateBack: () -> Void
    let onDeleted: () -> Void
    let onDuplicated: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(message: "Couldn't load this event.", onRetry: { viewModel.onAction(.retry) })
            } else if uiState.showPreview {
                preview(uiState)
            } else {
                form(uiState)
            }
        }
        .navigationTitle(uiState.isEditMode ? "Edit Event" : "Create Event")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: uiState.didDelete) { didDelete in
            if didDelete { onDeleted() }
        }
        .onChange(of: uiState.duplicatedEventId) { newId in
            if let newId { onDuplicated(newId) }
        }
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func field(
        _ label: String, _ get: @escaping () -> String, keyboard: UIKeyboardType = .default,
        _ make: @escaping (String) -> EventEditorAction
    ) -> some View {
        LocalBuzzTextField(value: Binding(get: get, set: { viewModel.onAction(make($0)) }), label: label, keyboardType: keyboard)
    }

    private func form(_ s: EventEditorUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                field("Title", { s.title }, { .titleChanged($0) })
                Spacer().frame(height: LocalBuzzDimens.space8)
                MenuSecondaryButton(text: "Category: \(s.category.rawValue)") {
                    ForEach(EventCategory.allCases.filter { $0 != .unknown }, id: \.self) { category in
                        Button(category.rawValue) { viewModel.onAction(.categorySelected(category)) }
                    }
                }
                Spacer().frame(height: LocalBuzzDimens.space8)
                field("Description", { s.description }, { .descriptionChanged($0) })

                Spacer().frame(height: LocalBuzzDimens.space16)
                HStack(spacing: LocalBuzzDimens.space8) {
                    PickImageButton(text: s.imageRemoteUrl == nil ? "Add image" : "Replace image") { viewModel.onAction(.imageSelected($0)) }
                    if s.imageRemoteUrl != nil {
                        SecondaryButton(text: "Remove", onClick: { viewModel.onAction(.removeImage) }, fullWidth: false)
                    }
                }

                Spacer().frame(height: LocalBuzzDimens.space16)
                Text("Venue & location").font(LocalBuzzTextStyles.titleSmall)
                field("Venue name", { s.venueName }, { .venueChanged($0) })
                field("Address", { s.addressLine1 }, { .addressLine1Changed($0) })
                field("City", { s.city }, { .cityChanged($0) })
                field("State", { s.state }, { .stateChanged($0) })
                field("Postal code", { s.postalCode }, { .postalCodeChanged($0) })
                field("Country", { s.country }, { .countryChanged($0) })
                field("Timezone (IANA, e.g. America/Denver)", { s.timezone }, { .timezoneChanged($0) })

                Spacer().frame(height: LocalBuzzDimens.space16)
                Text("Date & time").font(LocalBuzzTextStyles.titleSmall)
                LocalBuzzTextField(
                    value: Binding(
                        get: { s.startAtEpochSeconds.map(String.init) ?? "" },
                        set: { if let seconds = Int64($0) { viewModel.onAction(.startAtChanged(seconds)) } }
                    ),
                    label: "Start (epoch seconds)", keyboardType: .numberPad
                )
                LocalBuzzTextField(
                    value: Binding(
                        get: { s.endAtEpochSeconds.map(String.init) ?? "" },
                        set: { viewModel.onAction(.endAtChanged(Int64($0))) }
                    ),
                    label: "End (epoch seconds, optional)", keyboardType: .numberPad
                )
                field("Recurrence (optional, e.g. \"every Tuesday\")", { s.recurrence }, { .recurrenceChanged($0) })

                Spacer().frame(height: LocalBuzzDimens.space16)
                Text("Cost").font(LocalBuzzTextStyles.titleSmall)
                ForEach(EventEditorScreen.selectableCostTypes, id: \.self) { type in
                    HStack {
                        RadioButtonView(isSelected: s.costType == type) { viewModel.onAction(.costTypeSelected(type)) }
                        Text(type.rawValue).font(LocalBuzzTextStyles.bodyLarge)
                    }
                }
                if s.costType == .fixed || s.costType == .range {
                    field("Minimum price", { s.minPrice }, keyboard: .decimalPad, { .minPriceChanged($0) })
                }
                if s.costType == .range {
                    field("Maximum price", { s.maxPrice }, keyboard: .decimalPad, { .maxPriceChanged($0) })
                    field("Currency (e.g. USD)", { s.currency }, { .currencyChanged($0) })
                }

                Spacer().frame(height: LocalBuzzDimens.space16)
                field("Ticket URL (optional)", { s.ticketUrl }, { .ticketUrlChanged($0) })
                field("Capacity (optional)", { s.capacity }, keyboard: .numberPad, { .capacityChanged($0) })
                field("Age restriction (optional)", { s.ageRestriction }, { .ageRestrictionChanged($0) })
                HStack {
                    Text("Family-friendly").font(LocalBuzzTextStyles.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
                    CheckboxButton(isOn: s.familyFriendly) { viewModel.onAction(.familyFriendlyChanged(!s.familyFriendly)) }
                }

                if !s.fieldErrors.isEmpty {
                    Spacer().frame(height: LocalBuzzDimens.space12)
                    FormErrorList(errors: s.fieldErrors)
                }

                Spacer().frame(height: LocalBuzzDimens.space16)
                HStack(spacing: LocalBuzzDimens.space8) {
                    SecondaryButton(text: "Preview", onClick: { viewModel.onAction(.togglePreview) }, fullWidth: false)
                    SecondaryButton(text: "Save Draft", onClick: { viewModel.onAction(.saveDraft) }, fullWidth: false)
                }
                Spacer().frame(height: LocalBuzzDimens.space8)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: LocalBuzzDimens.space8) {
                        if ContentLifecycle.canPublishEvent(s.status) {
                            PrimaryButton(text: "Publish", onClick: { viewModel.onAction(.publish) }, isLoading: s.isSaving, fullWidth: false)
                        }
                        if ContentLifecycle.canUnpublishEvent(s.status) {
                            SecondaryButton(text: "Unpublish", onClick: { viewModel.onAction(.unpublish) }, fullWidth: false)
                        }
                        if s.isEditMode && ContentLifecycle.canDuplicateEvent(s.status) {
                            SecondaryButton(text: "Duplicate", onClick: { viewModel.onAction(.duplicate) }, fullWidth: false)
                        }
                        if s.isEditMode && ContentLifecycle.canDeleteEvent(s.status) {
                            SecondaryButton(text: "Delete", onClick: { viewModel.onAction(.softDelete) }, fullWidth: false)
                        }
                    }
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    /// `CostType.entries.filter { it != UNKNOWN }`.
    static let selectableCostTypes: [CostType] = [.free, .fixed, .range]

    private func preview(_ s: EventEditorUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(s.title).font(BusinessTextStyles.headlineSmall)
                Text(s.category.rawValue).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                Spacer().frame(height: LocalBuzzDimens.space8)
                Text(s.description).font(LocalBuzzTextStyles.bodyMedium)
                Spacer().frame(height: LocalBuzzDimens.space8)
                Text(s.venueName).font(LocalBuzzTextStyles.bodyMedium)
                Text("\(s.city), \(s.state)").font(LocalBuzzTextStyles.bodySmall)
                Spacer().frame(height: LocalBuzzDimens.space16)
                SecondaryButton(text: "Back to editing", onClick: { viewModel.onAction(.togglePreview) }, fullWidth: false)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(LocalBuzzDimens.space16)
        }
    }
}
