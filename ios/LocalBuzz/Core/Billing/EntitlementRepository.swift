import Foundation

/// Mirrors Android's `core.billing.BillingConfigurationState`.
enum BillingConfigurationState {
    case notConfigured
    case configured
}

/// Mirrors Android's `core.billing.EntitlementStatus`.
struct EntitlementStatus {
    let isProActive: Bool
    let configurationState: BillingConfigurationState
}

/// Single source of truth feature code reads to decide whether Pro features
/// are unlocked. Per `APP_SPEC.md` §7, the app never trusts a locally stored
/// boolean for anything privileged — this protocol exists so swapping in the
/// real implementation later (RevenueCat SDK + `entitlements/{uid}` mirror
/// reconciliation, Chunk 12) never touches a feature screen. Named `*Repository`
/// to match Android's exact interface name (distinct from `Domain/Repository/
/// EntitlementMirrorRepository`, which is only the Firestore-mirror read
/// side — see that file's doc comment for why the two are kept separate).
/// Ported here (Chunk 12's territory, not yet run) because Home's sponsored-
/// content ranking needs "is Pro active" — a necessary boundary extension,
/// same category as Chunk 6's `NoOpLocationDiscoveryTrigger` stub.
protocol EntitlementRepository {
    func currentStatus() async -> EntitlementStatus
}

/// No-op implementation used until RevenueCat is wired up (Chunk 12). Always
/// reports Pro as inactive and billing as not configured — never grants free
/// Pro access outside of debug-only tooling. Mirrors Android's
/// `NoOpEntitlementRepository`.
final class NoOpEntitlementRepository: EntitlementRepository {
    func currentStatus() async -> EntitlementStatus {
        EntitlementStatus(isProActive: false, configurationState: .notConfigured)
    }
}
