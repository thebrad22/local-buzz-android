import FirebaseRemoteConfig
import Foundation

enum ConfigValueType { case string, number, boolean }

struct ConfigKeySpec {
    let type: ConfigValueType
    var min: Double?
    var max: Double?
    let defaultValue: Any
}

/// Every admin-configurable Remote Config key, its type, safe default and clamp
/// bounds. Mirrors Android's `AppConfigContract` (and the Functions-side
/// `CONFIG_KEY_SPECS`).
enum AppConfigContract {
    static let geminiDiscoveryModel = "geminiDiscoveryModel"
    static let geminiOptimizationModel = "geminiOptimizationModel"
    static let geminiModerationModel = "geminiModerationModel"
    static let freeDiscoveryQuota = "freeDiscoveryQuota"
    static let proDiscoveryQuota = "proDiscoveryQuota"
    static let freeOptimizationQuota = "freeOptimizationQuota"
    static let proOptimizationQuota = "proOptimizationQuota"
    static let buzzSlowModeSeconds = "buzzSlowModeSeconds"
    static let buzzMessageLength = "buzzMessageLength"
    static let profileImageMaxBytes = "profileImageMaxBytes"
    static let businessImageMaxBytes = "businessImageMaxBytes"
    static let buzzImageMaxBytes = "buzzImageMaxBytes"
    static let verificationFileMaxBytes = "verificationFileMaxBytes"
    static let maximumSearchRadius = "maximumSearchRadius"
    static let featureBuzzEnabled = "featureBuzzEnabled"
    static let featureGeminiDiscoveryEnabled = "featureGeminiDiscoveryEnabled"
    static let featureGeminiOptimizationEnabled = "featureGeminiOptimizationEnabled"
    static let featureBusinessRegistrationEnabled = "featureBusinessRegistrationEnabled"
    /// Reuses the existing `maintenanceMode` key (one key per concept).
    static let maintenanceEnabled = "maintenanceMode"
    static let maintenanceMessage = "maintenanceMessage"
    static let minimumSupportedVersion = "minimumSupportedVersion"
    static let recommendedVersion = "recommendedVersion"
    static let sponsoredFrequency = "sponsoredFrequency"
    static let weekendRecommendationFrequency = "weekendRecommendationFrequency"
    static let searchRadiusOptions = "searchRadiusOptions"
    static let defaultSearchRadiusOptions = [5, 10, 25, 50]

    static var currentVersion: String { AppVersionInfo.versionName }

    static let specs: [String: ConfigKeySpec] = {
        [
            geminiDiscoveryModel: ConfigKeySpec(type: .string, defaultValue: "gemini-2.5-flash"),
            geminiOptimizationModel: ConfigKeySpec(type: .string, defaultValue: "gemini-2.5-flash"),
            geminiModerationModel: ConfigKeySpec(type: .string, defaultValue: "gemini-2.5-flash"),
            freeDiscoveryQuota: ConfigKeySpec(type: .number, min: 0, max: 100, defaultValue: 5),
            proDiscoveryQuota: ConfigKeySpec(type: .number, min: 0, max: 1000, defaultValue: 50),
            freeOptimizationQuota: ConfigKeySpec(type: .number, min: 0, max: 100, defaultValue: 2),
            proOptimizationQuota: ConfigKeySpec(type: .number, min: 0, max: 1000, defaultValue: 20),
            buzzSlowModeSeconds: ConfigKeySpec(type: .number, min: 0, max: 300, defaultValue: 5),
            buzzMessageLength: ConfigKeySpec(type: .number, min: 1, max: 2000, defaultValue: 500),
            profileImageMaxBytes: ConfigKeySpec(type: .number, min: 1024, max: 20_000_000, defaultValue: 5_000_000),
            businessImageMaxBytes: ConfigKeySpec(type: .number, min: 1024, max: 20_000_000, defaultValue: 5_000_000),
            buzzImageMaxBytes: ConfigKeySpec(type: .number, min: 1024, max: 20_000_000, defaultValue: 5_000_000),
            verificationFileMaxBytes: ConfigKeySpec(type: .number, min: 1024, max: 20_000_000, defaultValue: 10_000_000),
            maximumSearchRadius: ConfigKeySpec(type: .number, min: 1, max: 200, defaultValue: 50),
            featureBuzzEnabled: ConfigKeySpec(type: .boolean, defaultValue: false),
            featureGeminiDiscoveryEnabled: ConfigKeySpec(type: .boolean, defaultValue: false),
            featureGeminiOptimizationEnabled: ConfigKeySpec(type: .boolean, defaultValue: false),
            featureBusinessRegistrationEnabled: ConfigKeySpec(type: .boolean, defaultValue: false),
            maintenanceEnabled: ConfigKeySpec(type: .boolean, defaultValue: false),
            maintenanceMessage: ConfigKeySpec(type: .string, defaultValue: "LocalBuzz is temporarily down for maintenance. Please try again soon."),
            // Until Remote Config says otherwise, this build is both minimum and recommended.
            minimumSupportedVersion: ConfigKeySpec(type: .string, defaultValue: currentVersion),
            recommendedVersion: ConfigKeySpec(type: .string, defaultValue: currentVersion),
            sponsoredFrequency: ConfigKeySpec(type: .number, min: 1, max: 50, defaultValue: 6),
            weekendRecommendationFrequency: ConfigKeySpec(type: .number, min: 1, max: 50, defaultValue: 3),
        ]
    }()

    /// Clamps a numeric value into its key's `[min, max]`; unknown/non-numeric keys pass through.
    static func clampNumeric(_ key: String, _ value: Int64) -> Int64 {
        guard let spec = specs[key], spec.type == .number else { return value }
        let lower = spec.min.map { Int64($0) } ?? Int64.min
        let upper = spec.max.map { Int64($0) } ?? Int64.max
        return Swift.min(Swift.max(value, lower), upper)
    }
}

/// Type-safe snapshot of every admin-configurable value.
struct AppConfigSnapshot: Equatable {
    var geminiDiscoveryModel: String
    var geminiOptimizationModel: String
    var geminiModerationModel: String
    var freeDiscoveryQuota: Int64
    var proDiscoveryQuota: Int64
    var freeOptimizationQuota: Int64
    var proOptimizationQuota: Int64
    var buzzSlowModeSeconds: Int64
    var buzzMessageLength: Int64
    var profileImageMaxBytes: Int64
    var businessImageMaxBytes: Int64
    var buzzImageMaxBytes: Int64
    var verificationFileMaxBytes: Int64
    var maximumSearchRadius: Int64
    var searchRadiusOptions: [Int]
    var featureBuzzEnabled: Bool
    var featureGeminiDiscoveryEnabled: Bool
    var featureGeminiOptimizationEnabled: Bool
    var featureBusinessRegistrationEnabled: Bool
    var maintenanceEnabled: Bool
    var maintenanceMessage: String
    var minimumSupportedVersion: String
    var recommendedVersion: String
    var sponsoredFrequency: Int64
    var weekendRecommendationFrequency: Int64

    static func localDefaults() -> AppConfigSnapshot {
        let specs = AppConfigContract.specs
        func string(_ key: String) -> String { specs[key]?.defaultValue as? String ?? "" }
        func long(_ key: String) -> Int64 { Int64(specs[key]?.defaultValue as? Int ?? 0) }
        func bool(_ key: String) -> Bool { specs[key]?.defaultValue as? Bool ?? false }
        return AppConfigSnapshot(
            geminiDiscoveryModel: string(AppConfigContract.geminiDiscoveryModel),
            geminiOptimizationModel: string(AppConfigContract.geminiOptimizationModel),
            geminiModerationModel: string(AppConfigContract.geminiModerationModel),
            freeDiscoveryQuota: long(AppConfigContract.freeDiscoveryQuota),
            proDiscoveryQuota: long(AppConfigContract.proDiscoveryQuota),
            freeOptimizationQuota: long(AppConfigContract.freeOptimizationQuota),
            proOptimizationQuota: long(AppConfigContract.proOptimizationQuota),
            buzzSlowModeSeconds: long(AppConfigContract.buzzSlowModeSeconds),
            buzzMessageLength: long(AppConfigContract.buzzMessageLength),
            profileImageMaxBytes: long(AppConfigContract.profileImageMaxBytes),
            businessImageMaxBytes: long(AppConfigContract.businessImageMaxBytes),
            buzzImageMaxBytes: long(AppConfigContract.buzzImageMaxBytes),
            verificationFileMaxBytes: long(AppConfigContract.verificationFileMaxBytes),
            maximumSearchRadius: long(AppConfigContract.maximumSearchRadius),
            searchRadiusOptions: AppConfigContract.defaultSearchRadiusOptions,
            featureBuzzEnabled: bool(AppConfigContract.featureBuzzEnabled),
            featureGeminiDiscoveryEnabled: bool(AppConfigContract.featureGeminiDiscoveryEnabled),
            featureGeminiOptimizationEnabled: bool(AppConfigContract.featureGeminiOptimizationEnabled),
            featureBusinessRegistrationEnabled: bool(AppConfigContract.featureBusinessRegistrationEnabled),
            maintenanceEnabled: bool(AppConfigContract.maintenanceEnabled),
            maintenanceMessage: string(AppConfigContract.maintenanceMessage),
            minimumSupportedVersion: string(AppConfigContract.minimumSupportedVersion),
            recommendedVersion: string(AppConfigContract.recommendedVersion),
            sponsoredFrequency: long(AppConfigContract.sponsoredFrequency),
            weekendRecommendationFrequency: long(AppConfigContract.weekendRecommendationFrequency)
        )
    }
}

protocol AppConfigRepository {
    /// Synchronous, from defaults / last-fetched cache — never blocks, never throws.
    func currentValues() -> AppConfigSnapshot
    /// Fetch + activate. Failures are swallowed; the last-known valid config stays.
    func refresh() async
}

/// Mirrors Android's `DefaultAppConfigRepository` over Firebase Remote Config.
final class DefaultAppConfigRepository: AppConfigRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let remoteConfig: () -> RemoteConfig
    private var defaultsApplied = false

    init(firebaseAvailability: FirebaseAvailability, remoteConfig: @escaping () -> RemoteConfig = { RemoteConfig.remoteConfig() }) {
        self.firebaseAvailability = firebaseAvailability
        self.remoteConfig = remoteConfig
        applyDefaultsIfNeeded()
    }

    private func applyDefaultsIfNeeded() {
        guard firebaseAvailability.isConfigured, !defaultsApplied else { return }
        defaultsApplied = true
        var defaults: [String: NSObject] = [:]
        for (key, spec) in AppConfigContract.specs {
            if let value = spec.defaultValue as? String { defaults[key] = value as NSString }
            else if let value = spec.defaultValue as? Bool { defaults[key] = NSNumber(value: value) }
            else if let value = spec.defaultValue as? Int { defaults[key] = NSNumber(value: value) }
        }
        defaults[AppConfigContract.searchRadiusOptions] = AppConfigContract.defaultSearchRadiusOptions.map(String.init).joined(separator: ",") as NSString
        remoteConfig().setDefaults(defaults)
    }

    func currentValues() -> AppConfigSnapshot {
        guard firebaseAvailability.isConfigured else { return .localDefaults() }
        let config = remoteConfig()
        func long(_ key: String) -> Int64 { AppConfigContract.clampNumeric(key, config.configValue(forKey: key).numberValue.int64Value) }
        func string(_ key: String) -> String {
            let value = config.configValue(forKey: key).stringValue ?? ""
            return value.isEmpty ? (AppConfigContract.specs[key]?.defaultValue as? String ?? "") : value
        }
        func bool(_ key: String) -> Bool { config.configValue(forKey: key).boolValue }

        let radiusOptions = string(AppConfigContract.searchRadiusOptions)
            .split(separator: ",").compactMap { Int($0.trimmingCharacters(in: .whitespaces)) }
        return AppConfigSnapshot(
            geminiDiscoveryModel: string(AppConfigContract.geminiDiscoveryModel),
            geminiOptimizationModel: string(AppConfigContract.geminiOptimizationModel),
            geminiModerationModel: string(AppConfigContract.geminiModerationModel),
            freeDiscoveryQuota: long(AppConfigContract.freeDiscoveryQuota),
            proDiscoveryQuota: long(AppConfigContract.proDiscoveryQuota),
            freeOptimizationQuota: long(AppConfigContract.freeOptimizationQuota),
            proOptimizationQuota: long(AppConfigContract.proOptimizationQuota),
            buzzSlowModeSeconds: long(AppConfigContract.buzzSlowModeSeconds),
            buzzMessageLength: long(AppConfigContract.buzzMessageLength),
            profileImageMaxBytes: long(AppConfigContract.profileImageMaxBytes),
            businessImageMaxBytes: long(AppConfigContract.businessImageMaxBytes),
            buzzImageMaxBytes: long(AppConfigContract.buzzImageMaxBytes),
            verificationFileMaxBytes: long(AppConfigContract.verificationFileMaxBytes),
            maximumSearchRadius: long(AppConfigContract.maximumSearchRadius),
            searchRadiusOptions: radiusOptions.isEmpty ? AppConfigContract.defaultSearchRadiusOptions : radiusOptions,
            featureBuzzEnabled: bool(AppConfigContract.featureBuzzEnabled),
            featureGeminiDiscoveryEnabled: bool(AppConfigContract.featureGeminiDiscoveryEnabled),
            featureGeminiOptimizationEnabled: bool(AppConfigContract.featureGeminiOptimizationEnabled),
            featureBusinessRegistrationEnabled: bool(AppConfigContract.featureBusinessRegistrationEnabled),
            maintenanceEnabled: bool(AppConfigContract.maintenanceEnabled),
            maintenanceMessage: string(AppConfigContract.maintenanceMessage),
            minimumSupportedVersion: string(AppConfigContract.minimumSupportedVersion),
            recommendedVersion: string(AppConfigContract.recommendedVersion),
            sponsoredFrequency: long(AppConfigContract.sponsoredFrequency),
            weekendRecommendationFrequency: long(AppConfigContract.weekendRecommendationFrequency)
        )
    }

    func refresh() async {
        guard firebaseAvailability.isConfigured else { return }
        let config = remoteConfig()
        #if DEBUG
        config.configSettings.minimumFetchInterval = 0
        #else
        config.configSettings.minimumFetchInterval = 3600
        #endif
        do {
            _ = try await config.fetch()
            _ = try await config.activate()
        } catch {
            // Never surfaced — the last-known valid config (or defaults) stays active.
        }
    }
}

/// Pure maintenance-mode decision. Admin bypass only via trusted authorization.
enum MaintenanceGate {
    static func shouldBlock(_ snapshot: AppConfigSnapshot, isAdmin: Bool) -> Bool { snapshot.maintenanceEnabled && !isAdmin }
    static func message(_ snapshot: AppConfigSnapshot) -> String { snapshot.maintenanceMessage }
}

enum VersionStatus { case supported, recommendedUpdate, requiredUpdate }

struct SemanticVersion: Comparable, Equatable {
    let major: Int
    let minor: Int
    let patch: Int

    static func < (lhs: SemanticVersion, rhs: SemanticVersion) -> Bool {
        (lhs.major, lhs.minor, lhs.patch) < (rhs.major, rhs.minor, rhs.patch)
    }

    /// `nil` for a malformed string — never throws, so a bad remote value can't break gating.
    static func parse(_ value: String) -> SemanticVersion? {
        var core = value.trimmingCharacters(in: .whitespaces)
        if let index = core.firstIndex(of: "-") { core = String(core[..<index]) }
        if let index = core.firstIndex(of: "+") { core = String(core[..<index]) }
        let parts = core.split(separator: ".", omittingEmptySubsequences: false)
        guard (1...3).contains(parts.count) else { return nil }
        var numbers: [Int] = []
        for part in parts {
            guard let number = Int(part) else { return nil }
            numbers.append(number)
        }
        return SemanticVersion(
            major: numbers.indices.contains(0) ? numbers[0] : 0,
            minor: numbers.indices.contains(1) ? numbers[1] : 0,
            patch: numbers.indices.contains(2) ? numbers[2] : 0
        )
    }
}

enum VersionGate {
    /// Falls back to `.supported` whenever a remote value fails to parse.
    static func evaluate(currentVersion: String, snapshot: AppConfigSnapshot) -> VersionStatus {
        guard let current = SemanticVersion.parse(currentVersion) else { return .supported }
        if let minimum = SemanticVersion.parse(snapshot.minimumSupportedVersion), current < minimum { return .requiredUpdate }
        if let recommended = SemanticVersion.parse(snapshot.recommendedVersion), current < recommended { return .recommendedUpdate }
        return .supported
    }
}
