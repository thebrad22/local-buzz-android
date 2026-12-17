import Foundation

/// The complete, closed set of analytics events this app may log — mirrors
/// Android's `AnalyticsEvent` and `functions/src/contracts/analytics/schemas.ts`'s
/// `ANALYTICS_EVENT_NAMES` (same 19 literal names). Each case only carries
/// the specific safe params that event supports.
enum AnalyticsEvent: Equatable {
    case onboardingCompleted
    case locationSelected(method: String)
    case feedItemViewed(entityType: String, category: String?, sponsored: Bool)
    case eventSaved(entityType: String)
    case eventShared(entityType: String)
    case directionsOpened(entityType: String, distanceBucket: String?)
    case specialOfferOpened
    case searchSubmitted(category: String?, resultCount: Int)
    case tripCreated
    case externalEventSaved(source: String)
    case optimizationAccepted
    case businessRegistered
    case contentPublished(entityType: String)
    case buzzMessageSent
    case paywallViewed(screen: String?)
    case purchaseOutcome(outcome: String)
    case notificationOpened(category: String?)
    case dataExportRequested
    case accountDeletionRequested

    static let allNames: [String] = [
        "onboarding_completed", "location_selected", "feed_item_viewed", "event_saved", "event_shared",
        "directions_opened", "special_offer_opened", "search_submitted", "trip_created", "external_event_saved",
        "optimization_accepted", "business_registered", "content_published", "buzz_message_sent",
        "paywall_viewed", "purchase_outcome", "notification_opened", "data_export_requested", "account_deletion_requested",
    ]

    var name: String {
        switch self {
        case .onboardingCompleted: return "onboarding_completed"
        case .locationSelected: return "location_selected"
        case .feedItemViewed: return "feed_item_viewed"
        case .eventSaved: return "event_saved"
        case .eventShared: return "event_shared"
        case .directionsOpened: return "directions_opened"
        case .specialOfferOpened: return "special_offer_opened"
        case .searchSubmitted: return "search_submitted"
        case .tripCreated: return "trip_created"
        case .externalEventSaved: return "external_event_saved"
        case .optimizationAccepted: return "optimization_accepted"
        case .businessRegistered: return "business_registered"
        case .contentPublished: return "content_published"
        case .buzzMessageSent: return "buzz_message_sent"
        case .paywallViewed: return "paywall_viewed"
        case .purchaseOutcome: return "purchase_outcome"
        case .notificationOpened: return "notification_opened"
        case .dataExportRequested: return "data_export_requested"
        case .accountDeletionRequested: return "account_deletion_requested"
        }
    }

    func params() -> [String: String] {
        switch self {
        case .onboardingCompleted, .specialOfferOpened, .tripCreated, .optimizationAccepted, .businessRegistered,
             .buzzMessageSent, .dataExportRequested, .accountDeletionRequested:
            return [:]
        case .locationSelected(let method): return ["method": method]
        case .feedItemViewed(let entityType, let category, let sponsored):
            var map = ["entityType": entityType, "sponsored": String(sponsored)]
            if let category { map["category"] = category }
            return map
        case .eventSaved(let entityType), .eventShared(let entityType), .contentPublished(let entityType):
            return ["entityType": entityType]
        case .directionsOpened(let entityType, let distanceBucket):
            var map = ["entityType": entityType]
            if let distanceBucket { map["distanceBucket"] = distanceBucket }
            return map
        case .searchSubmitted(let category, let resultCount):
            var map = ["resultCount": String(resultCount)]
            if let category { map["category"] = category }
            return map
        case .externalEventSaved(let source): return ["source": source]
        case .paywallViewed(let screen): return screen.map { ["screen": $0] } ?? [:]
        case .purchaseOutcome(let outcome): return ["outcome": outcome]
        case .notificationOpened(let category): return category.map { ["category": $0] } ?? [:]
        }
    }
}

/// Defense-in-depth key filter — mirrors Android's `isSensitiveParamKey` and
/// the Functions-side guard. Filters by **key**, not value.
enum SensitiveParamGuard {
    static let sensitiveKeyPatterns = [
        "email", "phone", "address", "dob", "birth", "gender", "name",
        "lat", "lng", "lon", "longitude", "latitude",
        "token", "coupon", "payment", "card", "password", "ssn",
    ]

    static func isSensitiveParamKey(_ key: String) -> Bool {
        let lower = key.lowercased()
        return sensitiveKeyPatterns.contains { lower.contains($0) }
    }
}

/// Three independently togglable collection states (`ANALYTICS_AND_CONFIG.md` §1.4).
struct ConsentState: Equatable {
    var analyticsEnabled = true
    /// Operationally necessary — deliberately NOT gated like analytics/marketing.
    var crashReportingEnabled = true
    var marketingConsent = false
}

protocol ConsentStore {
    func current() -> ConsentState
    func setAnalyticsEnabled(_ enabled: Bool)
    func setCrashReportingEnabled(_ enabled: Bool)
    func setMarketingConsent(_ enabled: Bool)
}

/// `UserDefaults`-backed (Android: DataStore `analytics_consent`).
final class UserDefaultsConsentStore: ConsentStore {
    private let defaults: UserDefaults
    private enum Key {
        static let analytics = "analytics_consent.analytics_enabled"
        static let crash = "analytics_consent.crash_reporting_enabled"
        static let marketing = "analytics_consent.marketing_consent"
    }

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    func current() -> ConsentState {
        let defaultsState = ConsentState()
        return ConsentState(
            analyticsEnabled: defaults.object(forKey: Key.analytics) as? Bool ?? defaultsState.analyticsEnabled,
            crashReportingEnabled: defaults.object(forKey: Key.crash) as? Bool ?? defaultsState.crashReportingEnabled,
            marketingConsent: defaults.object(forKey: Key.marketing) as? Bool ?? defaultsState.marketingConsent
        )
    }

    func setAnalyticsEnabled(_ enabled: Bool) { defaults.set(enabled, forKey: Key.analytics) }
    func setCrashReportingEnabled(_ enabled: Bool) { defaults.set(enabled, forKey: Key.crash) }
    func setMarketingConsent(_ enabled: Bool) { defaults.set(enabled, forKey: Key.marketing) }
}

/// The privacy-guarded analytics entry point: closed event allowlist + consent
/// gating, wrapping the raw `AnalyticsLogger`. Mirrors Android's
/// `PrivacyAnalyticsLogger` (which, like here, is infrastructure — Android's
/// feature code still calls the raw logger today).
protocol PrivacyAnalyticsLogger {
    func logEvent(_ event: AnalyticsEvent)
}

final class DefaultPrivacyAnalyticsLogger: PrivacyAnalyticsLogger {
    private let analyticsLogger: AnalyticsLogger
    private let consentStore: ConsentStore

    init(analyticsLogger: AnalyticsLogger, consentStore: ConsentStore = UserDefaultsConsentStore()) {
        self.analyticsLogger = analyticsLogger
        self.consentStore = consentStore
    }

    func logEvent(_ event: AnalyticsEvent) {
        if !consentStore.current().analyticsEnabled { return }
        let params = event.params().filter { !SensitiveParamGuard.isSensitiveParamKey($0.key) }
        analyticsLogger.logEvent(event.name, params: params)
    }
}
