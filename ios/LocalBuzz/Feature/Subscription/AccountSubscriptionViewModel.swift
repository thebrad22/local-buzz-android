import Foundation

enum AccountPlanState: Equatable { case loading, notConfigured, free, pro, billingIssue, expired, error }

struct AccountSubscriptionUiState {
    var planState: AccountPlanState = .loading
    var productId: String?
    var expiresAt: Date?
    var renewalState: RenewalState = .unknown
    var store: SubscriptionStore = .unknown
    var managementUrl: String?
    var lastSyncedAt: Date?
    var isFromCache = false
    var isRestoring = false
    var restoreMessage: String?

    var manageSubscriptionUrl: String? {
        SubscriptionLinks.manageUrl(store: store, productId: productId, managementUrl: managementUrl)
    }

    var title: String {
        switch planState {
        case .pro: return "LocalBuzz Pro"
        case .billingIssue: return "LocalBuzz Pro — billing issue"
        case .expired: return "Subscription expired"
        case .notConfigured: return "Billing not configured"
        case .error: return "Couldn't load subscription status"
        default: return "Free plan"
        }
    }

    static func planState(for state: RevenueCatEntitlementState) -> AccountPlanState {
        switch state {
        case .initializing: return .loading
        case .notConfigured: return .notConfigured
        case .free: return .free
        case .pro: return .pro
        case .billingIssue: return .billingIssue
        case .expired: return .expired
        case .error: return .error
        }
    }
}

/// Mirrors Android's `AccountSubscriptionViewModel` — displays the trusted
/// repository state; purchase itself lives in the paywall.
@MainActor
final class AccountSubscriptionViewModel: ObservableObject {
    @Published private(set) var uiState = AccountSubscriptionUiState()
    private let repository: RevenueCatEntitlementRepository
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) { repository = dependencies.revenueCatRepository }

    deinit { observeTask?.cancel() }

    func start() {
        guard observeTask == nil else { return }
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await state in self.repository.observeState() {
                let detail = state.detailOrNil
                self.uiState.planState = AccountSubscriptionUiState.planState(for: state)
                self.uiState.productId = detail?.productId
                self.uiState.expiresAt = detail?.expiresAt
                self.uiState.renewalState = detail?.renewalState ?? self.uiState.renewalState
                self.uiState.store = detail?.store ?? self.uiState.store
                self.uiState.managementUrl = detail?.managementUrl
                self.uiState.lastSyncedAt = detail?.customerInfoUpdatedAt
                self.uiState.isFromCache = detail?.isFromCache ?? false
            }
        }
    }

    func restore() {
        uiState.isRestoring = true
        Task { [weak self] in
            guard let self else { return }
            let message: String
            switch await self.repository.restore() {
            case .success: message = "Purchases restored."
            case .noPurchasesFound: message = "No previous purchases found for this account."
            case .failed: message = "Couldn't restore purchases — try again."
            }
            self.uiState.isRestoring = false
            self.uiState.restoreMessage = message
        }
    }
}
