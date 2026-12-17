import SwiftUI

/// Mirrors Android's `SpecialEditorScreen`.
struct SpecialEditorScreen: View {
    @ObservedObject var viewModel: SpecialEditorViewModel
    let onNavigateBack: () -> Void
    let onDeleted: () -> Void
    let onDuplicated: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(message: "Couldn't load this special.", onRetry: { viewModel.onAction(.retry) })
            } else if uiState.showPreview {
                preview(uiState)
            } else {
                form(uiState)
            }
        }
        .navigationTitle(uiState.isEditMode ? "Edit Special" : "Create Special")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: uiState.didDelete) { didDelete in
            if didDelete { onDeleted() }
        }
        .onChange(of: uiState.duplicatedSpecialId) { newId in
            if let newId { onDuplicated(newId) }
        }
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func field(
        _ label: String, _ get: @escaping () -> String, keyboard: UIKeyboardType = .default,
        _ make: @escaping (String) -> SpecialEditorAction
    ) -> some View {
        LocalBuzzTextField(value: Binding(get: get, set: { viewModel.onAction(make($0)) }), label: label, keyboardType: keyboard)
    }

    private func form(_ s: SpecialEditorUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                field("Title", { s.title }, { .titleChanged($0) })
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
                Text("Pricing").font(LocalBuzzTextStyles.titleSmall)
                field("Original price", { s.originalPrice }, keyboard: .decimalPad, { .originalPriceChanged($0) })
                field("Offer price", { s.offerPrice }, keyboard: .decimalPad, { .offerPriceChanged($0) })
                field("Currency (e.g. USD)", { s.currency }, { .currencyChanged($0) })
                field("Coupon code (optional)", { s.couponCode }, { .couponCodeChanged($0) })
                field("Terms (optional)", { s.terms }, { .termsChanged($0) })

                Spacer().frame(height: LocalBuzzDimens.space16)
                Text("Availability window").font(LocalBuzzTextStyles.titleSmall)
                LocalBuzzTextField(
                    value: Binding(
                        get: { s.startsAtEpochSeconds.map(String.init) ?? "" },
                        set: { if let seconds = Int64($0) { viewModel.onAction(.startsAtChanged(seconds)) } }
                    ),
                    label: "Starts (epoch seconds)", keyboardType: .numberPad
                )
                LocalBuzzTextField(
                    value: Binding(
                        get: { s.expiresAtEpochSeconds.map(String.init) ?? "" },
                        set: { if let seconds = Int64($0) { viewModel.onAction(.expiresAtChanged(seconds)) } }
                    ),
                    label: "Expires (epoch seconds)", keyboardType: .numberPad
                )

                Spacer().frame(height: LocalBuzzDimens.space16)
                Text("Redemption").font(LocalBuzzTextStyles.titleSmall)
                field("Redemption URL (optional)", { s.redemptionUrl }, { .redemptionUrlChanged($0) })
                field("Redemption instructions (optional)", { s.redemptionInstructions }, { .redemptionInstructionsChanged($0) })
                HStack {
                    Text("In-store").font(LocalBuzzTextStyles.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
                    CheckboxButton(isOn: s.inStore) { viewModel.onAction(.inStoreChanged(!s.inStore)) }
                }
                HStack {
                    Text("Online").font(LocalBuzzTextStyles.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
                    CheckboxButton(isOn: s.online) { viewModel.onAction(.onlineChanged(!s.online)) }
                }
                field("Quantity cap (optional)", { s.quantityCap }, keyboard: .numberPad, { .quantityCapChanged($0) })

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
                        if ContentLifecycle.canPublishSpecial(s.status) {
                            PrimaryButton(text: "Publish", onClick: { viewModel.onAction(.publish) }, isLoading: s.isSaving, fullWidth: false)
                        }
                        if ContentLifecycle.canUnpublishSpecial(s.status) {
                            SecondaryButton(text: "Unpublish", onClick: { viewModel.onAction(.unpublish) }, fullWidth: false)
                        }
                        if s.isEditMode && ContentLifecycle.canDuplicateSpecial(s.status) {
                            SecondaryButton(text: "Duplicate", onClick: { viewModel.onAction(.duplicate) }, fullWidth: false)
                        }
                        if s.isEditMode && ContentLifecycle.canDeleteSpecial(s.status) {
                            SecondaryButton(text: "Delete", onClick: { viewModel.onAction(.softDelete) }, fullWidth: false)
                        }
                    }
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func preview(_ s: SpecialEditorUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(s.title).font(BusinessTextStyles.headlineSmall)
                Spacer().frame(height: LocalBuzzDimens.space8)
                Text(s.description).font(LocalBuzzTextStyles.bodyMedium)
                Spacer().frame(height: LocalBuzzDimens.space8)
                Text("\(s.originalPrice) -> \(s.offerPrice) \(s.currency)").font(LocalBuzzTextStyles.titleMedium)
                if s.couponCode.blankToNil != nil {
                    Text("Code: \(s.couponCode)").font(LocalBuzzTextStyles.bodyMedium)
                }
                Spacer().frame(height: LocalBuzzDimens.space16)
                SecondaryButton(text: "Back to editing", onClick: { viewModel.onAction(.togglePreview) }, fullWidth: false)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(LocalBuzzDimens.space16)
        }
    }
}
