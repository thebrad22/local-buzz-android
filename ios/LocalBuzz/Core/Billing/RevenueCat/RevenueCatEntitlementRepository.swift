import Foundation

/// Single source of truth for the `pro` entitlement, backed by RevenueCat's
/// `CustomerInfo`. Conforms to the thin `EntitlementRepository` (so Home and
/// the Gemini quota client keep working unchanged) and also exposes the
/// full state. Mirrors Android's `RevenueCatEntitlementRepository`
/// (minus the debug-menu override, which belongs with the Debug screen).
final class RevenueCatEntitlementRepository: EntitlementRepository {
    private let client: RevenueCatClient
    private let identityCoordinator: RevenueCatIdentityCoordinator
    private let publicApiKey: String

    private let lock = NSLock()
    private var _state: RevenueCatEntitlementState
    private var observers: [UUID: AsyncStream<RevenueCatEntitlementState>.Continuation] = [:]
    private var tasks: [Task<Void, Never>] = []
    private var started = false

    init(client: RevenueCatClient, identityCoordinator: RevenueCatIdentityCoordinator, publicApiKey: String) {
        self.client = client
        self.identityCoordinator = identityCoordinator
        self.publicApiKey = publicApiKey
        _state = publicApiKey.isEmpty ? .notConfigured : .initializing
    }

    deinit { tasks.forEach { $0.cancel() } }

    /// Starts identity tracking, the initial refresh and the live update
    /// listener. Idempotent; called once from the composition root.
    func start() {
        let first = lock.withLock { () -> Bool in
            if started { return false }
            started = true
            return true
        }
        guard first else { return }
        identityCoordinator.start()
        guard !publicApiKey.isEmpty else { return }
        let refreshTask = Task { [weak self] in await self?.refresh() }
        // The SDK is only configured after the first sign-in; keep trying to
        // attach the update stream until it is.
        let updatesTask = Task { [weak self] in
            while let self, !Task.isCancelled {
                if self.client.isConfigured {
                    for await info in self.client.observeCustomerInfoUpdates() {
                        self.set(info.toState())
                    }
                    return
                }
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
        lock.withLock { tasks = [refreshTask, updatesTask] }
    }

    var state: RevenueCatEntitlementState { lock.withLock { _state } }

    func observeState() -> AsyncStream<RevenueCatEntitlementState> {
        AsyncStream { continuation in
            let id = UUID()
            let current = lock.withLock { () -> RevenueCatEntitlementState in
                observers[id] = continuation
                return _state
            }
            continuation.yield(current)
            continuation.onTermination = { [weak self] _ in
                self?.lock.withLock { _ = self?.observers.removeValue(forKey: id) }
            }
        }
    }

    // MARK: EntitlementRepository

    func currentStatus() async -> EntitlementStatus { state.legacyStatus }

    func refresh() async {
        if publicApiKey.isEmpty {
            set(.notConfigured)
            return
        }
        switch await client.getCustomerInfo() {
        case let .success(info):
            set(info.toState())
        case let .failure(error):
            // Never clobber a known-good state with a transient error.
            if state == .initializing { set(.error(error.message)) }
        }
    }

    // MARK: Purchase flow

    func loadOfferings() async -> RevenueCatOutcome<OfferingsSnapshot> { await client.getOfferings() }

    func purchase(_ package: PackageSnapshot) async -> PurchaseOutcome {
        let outcome = await client.purchase(package: package)
        switch outcome {
        case let .success(info):
            set(info.toState())
            return outcome
        case let .failed(error) where error.code == .productAlreadyOwned:
            // Re-verify with CustomerInfo rather than trusting the callback.
            if case let .success(refreshed) = await client.getCustomerInfo() {
                set(refreshed.toState())
                return .alreadyOwned(refreshed)
            }
            return outcome
        default:
            return outcome
        }
    }

    func restore() async -> RestoreOutcome {
        switch await client.restorePurchases() {
        case let .success(info):
            set(info.toState())
            return info.hasEntitlement(proEntitlementId) ? .success(info) : .noPurchasesFound
        case let .failure(error):
            return .failed(error)
        }
    }

    private func set(_ newState: RevenueCatEntitlementState) {
        let targets = lock.withLock { () -> [AsyncStream<RevenueCatEntitlementState>.Continuation] in
            _state = newState
            return Array(observers.values)
        }
        targets.forEach { $0.yield(newState) }
    }
}
