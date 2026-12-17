import Foundation
import RevenueCat

/// The only file that imports the RevenueCat SDK. Mirrors Android's
/// `LiveRevenueCatClient`. API usage targets purchases-ios 5.x (pinned
/// 5.24.0) and is unverified against a compiler.
final class LiveRevenueCatClient: RevenueCatClient {
    private let lock = NSLock()
    private var configured = false
    /// Real SDK `Package`s from the last offerings fetch, keyed by identifier
    /// (a snapshot alone can't be purchased).
    private var packages: [String: Package] = [:]

    var isConfigured: Bool { lock.withLock { configured } }

    func configure(publicApiKey: String, appUserId: String?) {
        lock.lock(); defer { lock.unlock() }
        guard !configured else { return }
        Purchases.configure(withAPIKey: publicApiKey, appUserID: appUserId)
        configured = true
    }

    func logIn(appUserId: String) async -> RevenueCatOutcome<CustomerInfoSnapshot> {
        guard isConfigured else { return Self.notConfigured() }
        do {
            let result = try await Purchases.shared.logIn(appUserId)
            return .success(result.customerInfo.toSnapshot())
        } catch { return .failure(error.toClientError()) }
    }

    func logOut() async -> RevenueCatOutcome<CustomerInfoSnapshot> {
        guard isConfigured else { return Self.notConfigured() }
        do { return .success(try await Purchases.shared.logOut().toSnapshot()) }
        catch { return .failure(error.toClientError()) }
    }

    func getCustomerInfo() async -> RevenueCatOutcome<CustomerInfoSnapshot> {
        guard isConfigured else { return Self.notConfigured() }
        do { return .success(try await Purchases.shared.customerInfo().toSnapshot()) }
        catch { return .failure(error.toClientError()) }
    }

    func getOfferings() async -> RevenueCatOutcome<OfferingsSnapshot> {
        guard isConfigured else { return Self.notConfigured() }
        do {
            let offerings = try await Purchases.shared.offerings()
            var cache: [String: Package] = [:]
            var snapshots: [String: OfferingSnapshot] = [:]
            for (id, offering) in offerings.all {
                for package in offering.availablePackages { cache[package.identifier] = package }
                snapshots[id] = OfferingSnapshot(identifier: id, packages: offering.availablePackages.map { $0.toSnapshot() })
            }
            lock.withLock { packages = cache }
            return .success(OfferingsSnapshot(currentOfferingId: offerings.current?.identifier, offerings: snapshots))
        } catch { return .failure(error.toClientError()) }
    }

    func purchase(package: PackageSnapshot) async -> PurchaseOutcome {
        guard isConfigured else { return .failed(RevenueCatClientError(code: .notConfigured, message: "RevenueCat isn't configured.")) }
        guard let real = lock.withLock({ packages[package.identifier] }) else {
            return .failed(RevenueCatClientError(code: .productNotAvailable, message: "That subscription option is no longer available."))
        }
        do {
            let result = try await Purchases.shared.purchase(package: real)
            if result.userCancelled { return .cancelled }
            return .success(result.customerInfo.toSnapshot())
        } catch let error as ErrorCode {
            switch error {
            case .purchaseCancelledError: return .cancelled
            case .paymentPendingError: return .pending
            default: return .failed(error.toClientError())
            }
        } catch { return .failed(error.toClientError()) }
    }

    func restorePurchases() async -> RevenueCatOutcome<CustomerInfoSnapshot> {
        guard isConfigured else { return Self.notConfigured() }
        do { return .success(try await Purchases.shared.restorePurchases().toSnapshot()) }
        catch { return .failure(error.toClientError()) }
    }

    func observeCustomerInfoUpdates() -> AsyncStream<CustomerInfoSnapshot> {
        AsyncStream { continuation in
            guard isConfigured else { continuation.finish(); return }
            let task = Task {
                for await info in Purchases.shared.customerInfoStream {
                    continuation.yield(info.toSnapshot())
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    private static func notConfigured<T>() -> RevenueCatOutcome<T> {
        .failure(RevenueCatClientError(code: .notConfigured, message: "RevenueCat isn't configured."))
    }
}

// MARK: SDK → snapshot mapping

private extension Error {
    func toClientError() -> RevenueCatClientError {
        let code: RevenueCatErrorCode
        if let rc = self as? ErrorCode {
            switch rc {
            case .networkError, .offlineConnectionError: code = .networkError
            case .configurationError: code = .configurationError
            case .storeProblemError: code = .storeProblem
            case .purchaseNotAllowedError: code = .purchaseNotAllowed
            case .productNotAvailableForPurchaseError: code = .productNotAvailable
            case .receiptAlreadyInUseError: code = .receiptAlreadyInUse
            case .invalidCredentialsError: code = .invalidCredentials
            case .productAlreadyPurchasedError: code = .productAlreadyOwned
            default: code = .unknown
            }
        } else {
            code = .unknown
        }
        return RevenueCatClientError(code: code, message: localizedDescription)
    }
}

private extension CustomerInfo {
    func toSnapshot() -> CustomerInfoSnapshot {
        CustomerInfoSnapshot(
            activeEntitlementIds: Set(entitlements.active.keys),
            entitlements: entitlements.all.mapValues { $0.toSnapshot() },
            managementUrl: managementURL?.absoluteString,
            requestDate: requestDate,
            // The SDK doesn't expose cache provenance; treated as fresh.
            isFromCache: false
        )
    }
}

private extension EntitlementInfo {
    func toSnapshot() -> EntitlementInfoSnapshot {
        EntitlementInfoSnapshot(
            identifier: identifier,
            isActive: isActive,
            willRenew: willRenew,
            productIdentifier: productIdentifier,
            expirationDate: expirationDate,
            store: store.toSnapshot(),
            billingIssueDetectedAt: billingIssueDetectedAt
        )
    }
}

private extension Store {
    func toSnapshot() -> SubscriptionStore {
        switch self {
        case .appStore, .macAppStore: return .appStore
        case .playStore: return .playStore
        case .stripe: return .stripe
        case .rcBilling: return .rcBilling
        case .promotional: return .promotional
        default: return .unknown
        }
    }
}

private extension Package {
    func toSnapshot() -> PackageSnapshot {
        PackageSnapshot(
            identifier: identifier,
            productId: storeProduct.productIdentifier,
            storeProduct: StoreProductSnapshot(
                productId: storeProduct.productIdentifier,
                priceFormatted: storeProduct.localizedPriceString,
                title: storeProduct.localizedTitle,
                description: storeProduct.localizedDescription,
                introductoryOfferText: storeProduct.introductoryDiscount.flatMap { IntroOfferText.format(
                    isFreeTrial: $0.paymentMode == .freeTrial,
                    value: $0.subscriptionPeriod.value,
                    unit: $0.subscriptionPeriod.unit.introUnit
                ) }
            )
        )
    }
}

private extension SubscriptionPeriod.Unit {
    var introUnit: IntroOfferText.Unit {
        switch self {
        case .day: return .day
        case .week: return .week
        case .month: return .month
        case .year: return .year
        @unknown default: return .day
        }
    }
}
