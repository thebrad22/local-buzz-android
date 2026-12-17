import SwiftUI

/// Mirrors Android's `InterestsScreen`.
struct InterestsScreen: View {
    @ObservedObject var viewModel: InterestsViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else {
                content(state)
            }
        }
        .navigationTitle("Interests")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.load() }
        .onChange(of: state.saveSucceeded) { done in
            if done { onNavigateBack() }
        }
    }

    private func content(_ state: InterestsUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                SectionHeader(
                    title: "What are you into?",
                    subtitle: "Feeds your Home recommendations. Pick as many as you like."
                )
                HStack {
                    Button("Select all", action: viewModel.selectAll)
                    Button("Clear all", action: viewModel.clearAll)
                }
                .font(LocalBuzzTextStyles.labelLarge)
                .foregroundStyle(LocalBuzzColors.primary)

                LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: LocalBuzzDimens.space8)], alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    ForEach(InterestCategory.allCases, id: \.self) { category in
                        let selected = state.selected.contains(category.rawValue)
                        Button { viewModel.toggle(category) } label: {
                            HStack(spacing: LocalBuzzDimens.space4) {
                                if selected { Image(systemName: "checkmark") }
                                Text(category.displayName)
                            }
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

                if let message = state.errorMessage {
                    Text(message)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.error)
                }
                PrimaryButton(text: "Save", onClick: viewModel.save, enabled: !state.isSaving, isLoading: state.isSaving)
                Button("Cancel", action: onNavigateBack)
                    .font(LocalBuzzTextStyles.labelLarge)
                    .foregroundStyle(LocalBuzzColors.primary)
                    .frame(maxWidth: .infinity)
            }
            .padding(LocalBuzzDimens.space16)
        }
    }
}
