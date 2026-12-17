import SwiftUI

/// Mirrors Android's `BusinessVerificationScreen`.
struct BusinessVerificationScreen: View {
    @ObservedObject var viewModel: BusinessVerificationViewModel
    let onNavigateBack: () -> Void
    let onSubmitted: () -> Void

    private static let methods: [(BusinessVerificationRequestMethod, String)] = [
        (.domainEmail, "Business-domain email"),
        (.phone, "Phone"),
        (.document, "Proof document"),
        (.manual, "Manual review"),
    ]

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(message: "Couldn't load verification status.", onRetry: { viewModel.onAction(.retry) })
            } else {
                form(uiState)
            }
        }
        .navigationTitle("Verification")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: uiState.didSubmit) { didSubmit in
            if didSubmit { onSubmitted() }
        }
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func form(_ uiState: BusinessVerificationUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(BusinessFormatting.verificationScreenLabel(uiState.currentStatus)).font(LocalBuzzTextStyles.titleMedium)
                Spacer().frame(height: LocalBuzzDimens.space16)
                if uiState.currentStatus == .verified || uiState.currentStatus == .pending {
                    Text("A verification request is already in progress or complete.").font(LocalBuzzTextStyles.bodyMedium)
                } else {
                    requestForm(uiState)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(LocalBuzzDimens.space16)
        }
    }

    @ViewBuilder
    private func requestForm(_ uiState: BusinessVerificationUiState) -> some View {
        Text("Verification method").font(LocalBuzzTextStyles.titleSmall)
        ForEach(Self.methods, id: \.0) { method, label in
            HStack {
                RadioButtonView(isSelected: uiState.selectedMethod == method) { viewModel.onAction(.methodSelected(method)) }
                Text(label).font(LocalBuzzTextStyles.bodyLarge)
            }
        }
        Spacer().frame(height: LocalBuzzDimens.space12)
        switch uiState.selectedMethod {
        case .domainEmail:
            LocalBuzzTextField(
                value: Binding(get: { uiState.businessEmail }, set: { viewModel.onAction(.businessEmailChanged($0)) }),
                label: "Business email"
            )
        case .phone:
            LocalBuzzTextField(
                value: Binding(get: { uiState.businessPhone }, set: { viewModel.onAction(.businessPhoneChanged($0)) }),
                label: "Business phone"
            )
        case .document:
            VStack(alignment: .leading, spacing: 0) {
                PickDocumentButton(text: uiState.documentLocalURL == nil ? "Attach document" : "Replace document") { url, mime in
                    viewModel.onAction(.documentSelected(url, mimeType: mime))
                }
                if uiState.documentLocalURL != nil {
                    Text("Document attached").font(LocalBuzzTextStyles.bodySmall)
                    SecondaryButton(text: "Remove", onClick: { viewModel.onAction(.removeDocument) }, fullWidth: false)
                }
                if let progress = uiState.documentUploadProgress {
                    ProgressView(value: Double(progress))
                }
            }
        case .manual, .unknown:
            EmptyView()
        }
        Spacer().frame(height: LocalBuzzDimens.space12)
        LocalBuzzTextField(
            value: Binding(get: { uiState.notes }, set: { viewModel.onAction(.notesChanged($0)) }),
            label: "Notes (optional)"
        )
        if !uiState.fieldErrors.isEmpty {
            Spacer().frame(height: LocalBuzzDimens.space12)
            FormErrorList(errors: uiState.fieldErrors)
        }
        Spacer().frame(height: LocalBuzzDimens.space16)
        PrimaryButton(text: "Submit for verification", onClick: { viewModel.onAction(.submit) }, isLoading: uiState.isSubmitting)
    }
}
