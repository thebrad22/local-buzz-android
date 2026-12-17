import Foundation

struct PaywallPackageUi: Equatable {
    let packageId: String
    let productId: String
    let title: String
    let priceFormatted: String
    let introOfferText: String?
    let isAnnual: Bool
}

struct SubscriberDetailUi: Equatable {
    let productId: String?
    let renewalState: RenewalState
    let expiresAt: Date?
    let store: SubscriptionStore
    let managementUrl: String?

    /// Where "Manage subscription" goes. iOS adaptation of Android's Play
    /// deep link: App Store subscriptions use RevenueCat's management URL,
    /// falling back to Apple's subscriptions page.
    var manageSubscriptionUrl: String? {
        SubscriptionLinks.manageUrl(store: store, productId: productId, managementUrl: managementUrl)
    }
}

enum SubscriptionLinks {
    static let appStoreSubscriptions = "https://apps.apple.com/account/subscriptions"

    static func manageUrl(store: SubscriptionStore, productId: String?, managementUrl: String?) -> String? {
        switch store {
        case .playStore:
            return productId.map { "https://play.google.com/store/account/subscriptions?sku=\($0)&package=com.localbuzz.app" } ?? managementUrl
        case .appStore:
            return managementUrl ?? appStoreSubscriptions
        default:
            return managementUrl
        }
    }
}

enum PaywallScreenState: Equatable {
    case loading
    case notConfigured
    case offeringsUnavailable(String)
    case needsSubscription([PaywallPackageUi])
    case currentSubscriber(SubscriberDetailUi)
    case billingIssue(SubscriberDetailUi)
}

enum OfferingsLoadState: Equatable {
    case loading
    case loaded(OfferingsSnapshot)
    case failed(String)
}

enum PaywallStateBuilder {
    static func build(entitlement: RevenueCatEntitlementState, offerings: OfferingsLoadState) -> PaywallScreenState {
        switch entitlement {
        case .initializing: return .loading
        case .notConfigured: return .notConfigured
        case let .pro(d): return .currentSubscriber(subscriberDetail(d))
        case let .billingIssue(d): return .billingIssue(subscriberDetail(d))
        case let .error(message): return .offeringsUnavailable(message)
        case .free, .expired:
            switch offerings {
            case .loading: return .loading
            case let .failed(message): return .offeringsUnavailable(message)
            case let .loaded(snapshot):
                let packages = snapshot.currentOfferingId
                    .flatMap { snapshot.offerings[$0] }?
                    .packages.map(packageUi) ?? []
                return .needsSubscription(packages)
            }
        }
    }

    static func subscriberDetail(_ d: EntitlementDetail) -> SubscriberDetailUi {
        SubscriberDetailUi(productId: d.productId, renewalState: d.renewalState, expiresAt: d.expiresAt, store: d.store, managementUrl: d.managementUrl)
    }

    static func packageUi(_ p: PackageSnapshot) -> PaywallPackageUi {
        PaywallPackageUi(
            packageId: p.identifier,
            productId: p.productId,
            title: p.storeProduct.title,
            priceFormatted: p.storeProduct.priceFormatted,
            introOfferText: p.storeProduct.introductoryOfferText,
            isAnnual: p.productId == annualProductId
        )
    }
}

struct SubscriptionUiState {
    var screenState: PaywallScreenState = .loading
    var selectedPackageId: String?
    var isPurchaseInFlight = false
    var isRestoreInFlight = false
    var offlineLastUpdatedAt: Date??
    var infoMessage: String?
    var didConfirmPurchase = false
}

/// Mirrors Android's `SubscriptionViewModel` (the paywall).
@MainActor
final class SubscriptionViewModel: ObservableObject {
    @Published private(set) var uiState = SubscriptionUiState()

    private let repository: RevenueCatEntitlementRepository
    private let analytics: AnalyticsLogger
    private var entitlement: RevenueCatEntitlementState
    private var offerings: OfferingsLoadState = .loading
    private var observeTask: Task<Void, Never>?
    private var started = false

    init(dependencies: AppDependencies) {
        repository = dependencies.revenueCatRepository
        analytics = dependencies.analyticsLogger
        entitlement = dependencies.revenueCatRepository.state
    }

    deinit { observeTask?.cancel() }

    func start() {
        guard !started else { return }
        started = true
        analytics.logEvent(SubscriptionAnalyticsEvents.paywallViewed)
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await state in self.repository.observeState() {
                self.entitlement = state
                self.rebuild()
            }
        }
        loadOfferings()
    }

    private func rebuild() {
        uiState.screenState = PaywallStateBuilder.build(entitlement: entitlement, offerings: offerings)
        if let detail = entitlement.detailOrNil, detail.isFromCache {
            uiState.offlineLastUpdatedAt = .some(detail.customerInfoUpdatedAt)
        } else {
            uiState.offlineLastUpdatedAt = nil
        }
    }

    func selectPackage(_ id: String) {
        uiState.selectedPackageId = id
        analytics.logEvent(SubscriptionAnalyticsEvents.packageSelected, params: [SubscriptionAnalyticsEvents.paramPackageId: id])
    }

    func manageSubscriptionClicked() { analytics.logEvent(SubscriptionAnalyticsEvents.manageSubscriptionOpened) }
    func retry() { loadOfferings() }
    func infoMessageShown() { uiState.infoMessage = nil }
    func purchaseConfirmedHandled() { uiState.didConfirmPurchase = false }

    private func loadOfferings() {
        offerings = .loading
        rebuild()
        Task { [weak self] in
            guard let self else { return }
            switch await self.repository.loadOfferings() {
            case let .success(snapshot): self.offerings = .loaded(snapshot)
            case let .failure(error):
                self.offerings = .failed(error.message.isEmpty ? "We couldn't load subscription options" : error.message)
            }
            self.rebuild()
        }
    }

    func subscribe() {
        guard let packageId = uiState.selectedPackageId,
              case let .loaded(snapshot) = offerings,
              let package = snapshot.offerings.values.flatMap(\.packages).first(where: { $0.identifier == packageId })
        else { return }
        uiState.isPurchaseInFlight = true
        analytics.logEvent(SubscriptionAnalyticsEvents.purchaseStarted, params: [SubscriptionAnalyticsEvents.paramPackageId: packageId])
        Task { [weak self] in
            guard let self else { return }
            switch await self.repository.purchase(package) {
            case .success:
                self.analytics.logEvent(SubscriptionAnalyticsEvents.purchaseCompleted, params: [SubscriptionAnalyticsEvents.paramProductId: package.productId])
                // Leave only after CustomerInfo confirms (never on the bare callback).
                self.uiState.didConfirmPurchase = true
            case .cancelled:
                self.analytics.logEvent(SubscriptionAnalyticsEvents.purchaseCancelled)
                self.uiState.infoMessage = "Purchase cancelled."
            case .pending:
                self.uiState.infoMessage = "Your purchase is pending — this can happen with some payment methods. We'll unlock Pro as soon as it's confirmed."
            case .alreadyOwned:
                self.uiState.didConfirmPurchase = true
            case let .failed(error):
                self.uiState.infoMessage = "Purchase failed: \(error.message)"
            }
            self.uiState.isPurchaseInFlight = false
        }
    }

    func restore() {
        uiState.isRestoreInFlight = true
        analytics.logEvent(SubscriptionAnalyticsEvents.restoreStarted)
        Task { [weak self] in
            guard let self else { return }
            let message: String
            switch await self.repository.restore() {
            case .success: message = "Your purchases were restored."
            case .noPurchasesFound:
                message = "No purchases found for this Apple ID. If you subscribed with a different Apple ID, sign in with that account and try again."
            case let .failed(error): message = "Restore failed: \(error.message)"
            }
            self.analytics.logEvent(SubscriptionAnalyticsEvents.restoreCompleted)
            self.uiState.isRestoreInFlight = false
            self.uiState.infoMessage = message
        }
    }
}
