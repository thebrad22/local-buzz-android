import SwiftUI

/// Mirrors Android's `AccountSubscriptionScreen` (Account → Subscription).
struct AccountSubscriptionScreen: View {
    @ObservedObject var viewModel: AccountSubscriptionViewModel
    let onUpgrade: () -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.planState == .loading {
                LoadingScreen()
            } else {
                content(state)
            }
        }
        .navigationTitle("Subscription")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.start() }
    }

    private func content(_ state: AccountSubscriptionUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(state.title).font(BusinessTextStyles.titleLarge)
                if state.planState == .billingIssue {
                    Text("There's a problem with your payment method. Update it to keep Pro access.")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.error)
                        .padding(.top, LocalBuzzDimens.space8)
                }
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    if let product = state.productId { infoRow("Product", product) }
                    if state.store != .unknown { infoRow("Purchase source", state.store.displayLabel) }
                    if let expires = state.expiresAt {
                        infoRow(state.renewalState == .willRenew ? "Renews" : "Expires", Self.format(expires))
                    }
                    if let synced = state.lastSyncedAt {
                        infoRow("Last synced", Self.format(synced) + (state.isFromCache ? " (cached)" : ""))
                    }
                }
                .padding(.top, LocalBuzzDimens.space16)

                Divider().padding(.vertical, LocalBuzzDimens.space16)

                if state.planState == .pro || state.planState == .billingIssue {
                    PrimaryButton(
                        text: "Manage subscription",
                        onClick: { if let url = state.manageSubscriptionUrl { ExternalIntents.launchWebsite(url) } },
                        enabled: state.manageSubscriptionUrl != nil
                    )
                } else {
                    PrimaryButton(text: "Upgrade to Pro", onClick: onUpgrade)
                }
                SecondaryButton(
                    text: state.isRestoring ? "Restoring…" : "Restore / sync purchases",
                    onClick: viewModel.restore,
                    enabled: !state.isRestoring
                )
                .padding(.top, LocalBuzzDimens.space8)
                if let message = state.restoreMessage {
                    Text(message).font(LocalBuzzTextStyles.bodyMedium).padding(.top, LocalBuzzDimens.space8)
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func infoRow(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Text(value).font(LocalBuzzTextStyles.bodyLarge)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private static func format(_ date: Date) -> String { date.formatted(date: .abbreviated, time: .omitted) }
}
