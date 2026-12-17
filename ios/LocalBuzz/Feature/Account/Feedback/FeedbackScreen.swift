import SwiftUI

/// Mirrors Android's `FeedbackScreen`.
struct FeedbackScreen: View {
    @ObservedObject var viewModel: FeedbackViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let state = viewModel.uiState
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                Text("Category").font(LocalBuzzTextStyles.titleSmall)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 140), spacing: LocalBuzzDimens.space8)], alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    ForEach(FeedbackCategory.allCases, id: \.self) { category in
                        let selected = state.category == category
                        Button { viewModel.selectCategory(category) } label: {
                            Text(category.displayLabel)
                                .font(LocalBuzzTextStyles.labelLarge)
                                .foregroundStyle(selected ? LocalBuzzColors.onPrimary : LocalBuzzColors.onSurface)
                                .padding(.horizontal, LocalBuzzDimens.space12)
                                .frame(minHeight: 32)
                                .background(Capsule().fill(selected ? LocalBuzzColors.primary : Color.clear))
                                .overlay(Capsule().stroke(LocalBuzzColors.outline))
                        }
                        .buttonStyle(.plain)
                    }
                }
                LocalBuzzTextField(value: Binding(get: { state.subject }, set: viewModel.setSubject), label: "Subject")
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    Text("Details")
                        .font(LocalBuzzTextStyles.label)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    TextEditor(text: Binding(get: { state.details }, set: viewModel.setDetails))
                        .frame(minHeight: 140)
                        .padding(LocalBuzzDimens.space8)
                        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous).stroke(LocalBuzzColors.outline))
                    Text("\(state.details.count)/\(FeedbackViewModel.maxDetails)")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                LabeledCheckbox(
                    isOn: state.includeDiagnosticConsent,
                    label: "Include my app version and build number to help diagnose this",
                    onToggle: { viewModel.setConsent(!state.includeDiagnosticConsent) }
                )
                if let message = state.errorMessage {
                    Text(message).foregroundStyle(LocalBuzzColors.error)
                }
                PrimaryButton(text: "Submit", onClick: viewModel.submit, enabled: state.canSubmit, isLoading: state.isSubmitting)
            }
            .padding(LocalBuzzDimens.space16)
        }
        .navigationTitle("Send feedback")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: state.submitSucceeded) { done in
            if done { onNavigateBack() }
        }
    }
}
