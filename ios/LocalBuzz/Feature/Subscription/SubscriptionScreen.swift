import SwiftUI

/// Mirrors Android's `SubscriptionScreen` (the paywall). Store-specific copy
/// is adapted for the App Store; everything else is verbatim.
struct SubscriptionScreen: View {
    @ObservedObject var viewModel: SubscriptionViewModel
    let onNavigateBack: () -> Void

    private static let benefits = [
        "The Buzz — post and join the conversation",
        "Ad-free experience",
        "Higher Gemini discovery limits",
        "Higher Gemini optimization limits",
        "Premium Explore filters",
        "Supporter badge"
    ]

    var body: some View {
        let state = viewModel.uiState
        VStack(spacing: 0) {
            if let offline = state.offlineLastUpdatedAt {
                Text("Offline — showing the last known status from \(offline.map { $0.formatted(date: .abbreviated, time: .shortened) } ?? "—")")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .padding(LocalBuzzDimens.space8)
                    .frame(maxWidth: .infinity)
                    .background(LocalBuzzColors.surfaceVariant)
            }
            content(state)
        }
        .navigationTitle("LocalBuzz Pro")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.start() }
        .onChange(of: state.didConfirmPurchase) { done in
            if done {
                viewModel.purchaseConfirmedHandled()
                onNavigateBack()
            }
        }
        .businessTransientMessage(state.infoMessage, onShown: viewModel.infoMessageShown)
    }

    @ViewBuilder
    private func content(_ state: SubscriptionUiState) -> some View {
        switch state.screenState {
        case .loading:
            LoadingScreen(message: "Loading LocalBuzz Pro…")
        case .notConfigured:
            VStack(spacing: LocalBuzzDimens.space8) {
                Image(systemName: LocalBuzzIcons.error).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                Text("Billing isn't configured for this build").font(LocalBuzzTextStyles.titleMedium)
                Text("No RevenueCat public key is set in Info.plist (RevenueCatPublicSDKKey). This is expected for local development builds — see REVENUECAT_ANDROID.md.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .multilineTextAlignment(.center)
            }
            .padding(LocalBuzzDimens.space24)
            .frame(maxHeight: .infinity)
        case let .offeringsUnavailable(message):
            ErrorState(
                message: message.isEmpty ? "We couldn't load subscription options" : message,
                onRetry: viewModel.retry
            )
        case let .needsSubscription(packages):
            paywall(packages, state)
        case let .currentSubscriber(detail):
            subscriber(detail, title: "You're a LocalBuzz Pro subscriber", isBillingIssue: false)
        case let .billingIssue(detail):
            subscriber(detail, title: "There's a problem with your payment method", isBillingIssue: true)
        }
    }

    private func paywall(_ packages: [PaywallPackageUi], _ state: SubscriptionUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                Text("Everything you need to be a local insider").font(LocalBuzzTextStyles.titleMedium)
                ForEach(Self.benefits, id: \.self) { benefit in
                    HStack {
                        Image(systemName: "checkmark").foregroundStyle(LocalBuzzColors.secondary)
                        Text(benefit).font(LocalBuzzTextStyles.bodyMedium)
                    }
                }
                if packages.isEmpty {
                    Text("We couldn't load subscription options")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.error)
                }
                ForEach(packages, id: \.packageId) { pkg in
                    packageCard(pkg, selected: pkg.packageId == state.selectedPackageId)
                }
                PrimaryButton(
                    text: "Subscribe",
                    onClick: viewModel.subscribe,
                    enabled: state.selectedPackageId != nil && !state.isPurchaseInFlight,
                    isLoading: state.isPurchaseInFlight
                )
                Text("Subscriptions renew automatically unless cancelled at least 24 hours before the end of the current period. Manage or cancel any time in Settings > Apple ID > Subscriptions.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                SecondaryButton(text: "Restore purchases", onClick: viewModel.restore, enabled: !state.isRestoreInFlight)
                legalLinks
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func packageCard(_ pkg: PaywallPackageUi, selected: Bool) -> some View {
        Button { viewModel.selectPackage(pkg.packageId) } label: {
            HStack(alignment: .top, spacing: LocalBuzzDimens.space8) {
                Image(systemName: selected ? "largecircle.fill.circle" : "circle")
                    .foregroundStyle(selected ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
                VStack(alignment: .leading, spacing: 2) {
                    Text(pkg.isAnnual ? "Annual" : "Monthly").font(LocalBuzzTextStyles.titleMedium)
                    Text(pkg.priceFormatted).font(LocalBuzzTextStyles.bodyMedium)
                    if let intro = pkg.introOfferText {
                        Text(intro).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(LocalBuzzColors.onSurface)
            .padding(LocalBuzzDimens.space16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous)
                    .fill(selected ? LocalBuzzColors.secondary.opacity(0.2) : LocalBuzzColors.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline)
            )
        }
        .buttonStyle(.plain)
    }

    private func subscriber(_ detail: SubscriberDetailUi, title: String, isBillingIssue: Bool) -> some View {
        VStack(spacing: LocalBuzzDimens.space12) {
            Image(systemName: isBillingIssue ? LocalBuzzIcons.error : LocalBuzzIcons.verified)
                .foregroundStyle(isBillingIssue ? LocalBuzzColors.error : LocalBuzzColors.secondary)
            Text(title).font(LocalBuzzTextStyles.titleMedium).multilineTextAlignment(.center)
            if isBillingIssue {
                Text("Your Pro access continues for now, but please update your payment method to avoid losing it.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .multilineTextAlignment(.center)
            }
            if let expires = detail.expiresAt {
                let label: String = {
                    switch detail.renewalState {
                    case .willRenew: return "Renews"
                    case .willNotRenew: return "Expires"
                    case .unknown: return "Valid until"
                    }
                }()
                Text("\(label) \(expires.formatted(date: .abbreviated, time: .omitted))").font(LocalBuzzTextStyles.bodyMedium)
            }
            if let url = detail.manageSubscriptionUrl {
                PrimaryButton(text: "Manage subscription", onClick: {
                    viewModel.manageSubscriptionClicked()
                    ExternalIntents.launchWebsite(url)
                })
            } else if detail.store == .promotional {
                Text("This is a promotional Pro grant — nothing to manage here.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            legalLinks
            Spacer(minLength: 0)
        }
        .padding(LocalBuzzDimens.space24)
    }

    private var legalLinks: some View {
        HStack(spacing: LocalBuzzDimens.space16) {
            Button("Terms") { ExternalIntents.launchWebsite("https://localbuzz.app/terms") }
            Button("Privacy") { ExternalIntents.launchWebsite("https://localbuzz.app/privacy") }
        }
        .font(LocalBuzzTextStyles.labelLarge)
        .foregroundStyle(LocalBuzzColors.primary)
    }
}
