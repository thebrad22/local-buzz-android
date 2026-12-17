import Foundation

/// RevenueCat's `pro` entitlement identifier (`APP_SPEC.md` §5/§7) — same
/// identifier as Android; the iOS app entry lives in the same RevenueCat project.
let proEntitlementId = "pro"
/// Same product identifiers as Android; App Store Connect products must be
/// registered under these IDs (store registration is a manual step).
let monthlyProductId = "localbuzz_pro_monthly"
let annualProductId = "localbuzz_pro_yearly"
let defaultOfferingId = "default"

/// Mirrors Android's `SubscriptionStore`.
enum SubscriptionStore: Equatable {
    case playStore, appStore, stripe, rcBilling, promotional, unknown

    var displayLabel: String {
        switch self {
        case .playStore: return "Google Play"
        case .appStore: return "App Store"
        case .stripe: return "Stripe"
        case .rcBilling: return "Web billing"
        case .promotional: return "Promotional"
        case .unknown: return "Unknown"
        }
    }
}

enum RenewalState: Equatable { case willRenew, willNotRenew, unknown }

struct EntitlementDetail: Equatable {
    var activeEntitlementIds: Set<String> = []
    var productId: String?
    var expiresAt: Date?
    var renewalState: RenewalState = .unknown
    var store: SubscriptionStore = .unknown
    var managementUrl: String?
    var customerInfoUpdatedAt: Date?
    var isFromCache = false
}

/// Mirrors Android's sealed `RevenueCatEntitlementState`.
enum RevenueCatEntitlementState: Equatable {
    case initializing
    case notConfigured
    case free(EntitlementDetail)
    case pro(EntitlementDetail)
    /// Still active (grace period) — access is NOT revoked, but the UI must surface it.
    case billingIssue(EntitlementDetail)
    case expired(EntitlementDetail)
    case error(String)

    /// Billing-issue access follows RevenueCat's grace-period `isActive`.
    var isProUnlocked: Bool {
        switch self {
        case .pro, .billingIssue: return true
        default: return false
        }
    }

    /// True while the real answer isn't known yet — gates must show loading,
    /// never flash protected content.
    var isResolving: Bool { self == .initializing }

    var detailOrNil: EntitlementDetail? {
        switch self {
        case let .free(d), let .pro(d), let .billingIssue(d), let .expired(d): return d
        default: return nil
        }
    }

    /// Thin legacy status the Chunk 5/10 callers read.
    var legacyStatus: EntitlementStatus {
        EntitlementStatus(isProActive: isProUnlocked, configurationState: self == .notConfigured ? .notConfigured : .configured)
    }
}

// MARK: Client boundary (plain snapshots — no RevenueCat type escapes `Live…`)

enum RevenueCatErrorCode {
    case networkError, configurationError, notConfigured, storeProblem, purchaseNotAllowed
    case productNotAvailable, receiptAlreadyInUse, invalidCredentials, productAlreadyOwned, unknown
}

struct RevenueCatClientError: Error, Equatable {
    let code: RevenueCatErrorCode
    let message: String
}

enum RevenueCatOutcome<T> {
    case success(T)
    case failure(RevenueCatClientError)
}

enum PurchaseOutcome {
    case success(CustomerInfoSnapshot)
    case cancelled
    case pending
    case alreadyOwned(CustomerInfoSnapshot)
    case failed(RevenueCatClientError)
}

enum RestoreOutcome {
    case success(CustomerInfoSnapshot)
    case noPurchasesFound
    case failed(RevenueCatClientError)
}

struct EntitlementInfoSnapshot: Equatable {
    let identifier: String
    let isActive: Bool
    let willRenew: Bool
    let productIdentifier: String
    let expirationDate: Date?
    let store: SubscriptionStore
    let billingIssueDetectedAt: Date?
}

struct CustomerInfoSnapshot: Equatable {
    let activeEntitlementIds: Set<String>
    let entitlements: [String: EntitlementInfoSnapshot]
    let managementUrl: String?
    let requestDate: Date
    let isFromCache: Bool

    func hasEntitlement(_ id: String) -> Bool { activeEntitlementIds.contains(id) }

    /// Mirrors Android's `CustomerInfoSnapshot.toState()`.
    func toState() -> RevenueCatEntitlementState {
        let pro = entitlements[proEntitlementId]
        let detail = EntitlementDetail(
            activeEntitlementIds: activeEntitlementIds,
            productId: pro?.productIdentifier,
            expiresAt: pro?.expirationDate,
            renewalState: pro.map { $0.willRenew ? .willRenew : .willNotRenew } ?? .unknown,
            store: pro?.store ?? .unknown,
            managementUrl: managementUrl,
            customerInfoUpdatedAt: requestDate,
            isFromCache: isFromCache
        )
        guard let pro else { return .free(detail) }
        if pro.isActive && pro.billingIssueDetectedAt != nil { return .billingIssue(detail) }
        if pro.isActive { return .pro(detail) }
        return .expired(detail)
    }
}

struct StoreProductSnapshot: Equatable {
    let productId: String
    let priceFormatted: String
    let title: String
    let description: String
    /// Pre-formatted trial text (e.g. "7 days free") — never hard-coded in UI.
    let introductoryOfferText: String?
}

struct PackageSnapshot: Equatable {
    let identifier: String
    let productId: String
    let storeProduct: StoreProductSnapshot
}

struct OfferingSnapshot: Equatable {
    let identifier: String
    let packages: [PackageSnapshot]
}

struct OfferingsSnapshot: Equatable {
    let currentOfferingId: String?
    let offerings: [String: OfferingSnapshot]
}

// MARK: Gates

/// Three states so a gate can say "don't know yet" distinctly from "locked".
enum GateState: Equatable { case loading, locked, unlocked }
enum GeminiQuotaTier: Equatable { case loading, free, pro }

enum SubscriptionGates {
    static func gateState(for state: RevenueCatEntitlementState) -> GateState {
        if state.isResolving { return .loading }
        return state.isProUnlocked ? .unlocked : .locked
    }

    static func quotaTier(for state: RevenueCatEntitlementState) -> GeminiQuotaTier {
        if state.isResolving { return .loading }
        return state.isProUnlocked ? .pro : .free
    }
}

enum SubscriptionAnalyticsEvents {
    static let paywallViewed = "paywall_viewed"
    static let packageSelected = "paywall_package_selected"
    static let purchaseStarted = "paywall_purchase_started"
    static let purchaseCancelled = "paywall_purchase_cancelled"
    static let purchaseCompleted = "paywall_purchase_completed"
    static let restoreStarted = "paywall_restore_started"
    static let restoreCompleted = "paywall_restore_completed"
    static let manageSubscriptionOpened = "paywall_manage_subscription_opened"
    static let paramPackageId = "package_id"
    static let paramProductId = "product_id"
}

/// Reads the RevenueCat **public** SDK key from Info.plist (`RevenueCatPublicSDKKey`),
/// same pattern as `MapsAvailability`/`GeminiAvailability` (no Gradle-style
/// secret injection on iOS). Empty ⇒ `.notConfigured`, a distinct state,
/// never "free plan". Never put the secret key here.
enum RevenueCatAvailability {
    static var publicApiKey: String {
        (Bundle.main.object(forInfoDictionaryKey: "RevenueCatPublicSDKKey") as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
    }
}
