import SwiftUI

/// Mirrors Android's `MyBusinessesScreen` (`feature/business/list`).
struct MyBusinessesScreen: View {
    @ObservedObject var viewModel: MyBusinessesViewModel
    let onNavigateBack: () -> Void
    let onRegisterBusiness: () -> Void
    let onOpenBusiness: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if let error = uiState.error {
                ErrorState(
                    message: error == .offline
                        ? "You're offline. Connect to see your businesses."
                        : "We couldn't load your businesses.",
                    onRetry: { viewModel.onAction(.retry) }
                )
            } else if uiState.businesses.isEmpty {
                EmptyState(
                    title: "No businesses yet",
                    description: "Register your business to publish events and specials on LocalBuzz.",
                    icon: LocalBuzzIcons.business,
                    primaryActionLabel: "Register a business",
                    onPrimaryAction: onRegisterBusiness
                )
            } else {
                ScrollView {
                    LazyVStack(spacing: LocalBuzzDimens.space12) {
                        ForEach(uiState.businesses, id: \.business.id) { summary in
                            BusinessSummaryCard(summary: summary) { onOpenBusiness(summary.business.id) }
                        }
                        PrimaryButton(text: "Register another business", onClick: onRegisterBusiness)
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("My Businesses")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct BusinessSummaryCard: View {
    let summary: BusinessSummary
    let onClick: () -> Void

    var body: some View {
        Button(action: onClick) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                Text(summary.business.name).font(LocalBuzzTextStyles.titleMedium)
                Text("\(summary.business.category) · \(summary.role.label)").font(LocalBuzzTextStyles.bodySmall)
                Text(BusinessFormatting.cardVerificationLabel(summary.business.verificationStatus))
                    .font(LocalBuzzTextStyles.bodySmall)
                Text("\(summary.activeCount) active · \(summary.draftCount) drafts").font(LocalBuzzTextStyles.bodySmall)
            }
            .foregroundStyle(LocalBuzzColors.onSurface)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(LocalBuzzDimens.space16)
            .background(LocalBuzzColors.surface)
            .clipShape(.localBuzzMedium)
            .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
        }
        .buttonStyle(.plain)
    }
}
