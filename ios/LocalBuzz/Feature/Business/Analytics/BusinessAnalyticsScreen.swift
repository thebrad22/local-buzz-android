import SwiftUI

/// Mirrors Android's `BusinessAnalyticsScreen`.
struct BusinessAnalyticsScreen: View {
    @ObservedObject var viewModel: BusinessAnalyticsViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(
                    message: "We couldn't load analytics — this may require a pending rules update (see INTEGRATION_REQUIREMENTS.md).",
                    onRetry: { viewModel.onAction(.retry) }
                )
            } else if uiState.rows.isEmpty {
                EmptyState(
                    title: "No content yet",
                    description: "Publish an event or special to start seeing analytics.",
                    icon: LocalBuzzIcons.business
                )
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(uiState.rows, id: \.key) { row in analyticsCard(row) }
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("Analytics")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func analyticsCard(_ row: AnalyticsRow) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(row.title).font(LocalBuzzTextStyles.titleMedium)
            Text(row.entityType.cardCaption)
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            if let summary = row.summary {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Impressions/detail views: \(summary.detailViews)")
                    Text("Saves: \(summary.saves)")
                    Text("Shares: \(summary.shares)")
                    Text("Directions: \(summary.directions)")
                    Text("Ticket opens: \(summary.ticketOpens)")
                    Text("Offer opens: \(summary.offerOpens)")
                }
                .font(LocalBuzzTextStyles.bodySmall)
            } else {
                Text("Analytics unavailable.").font(LocalBuzzTextStyles.bodySmall)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space16)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
        .padding(.vertical, 6)
    }
}
