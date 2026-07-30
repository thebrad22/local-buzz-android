import Foundation

/// Reads the `entitlements/{uid}` Firestore mirror — named `*Mirror*` rather
/// than the spec's literal `EntitlementRepository` to avoid colliding with
/// `Core/Billing`'s `EntitlementRepository` (a later chunk's "is Pro active"
/// interface, currently a no-op). A future chunk backs that interface with
/// this one; today, this is purely the read-only Firestore side
/// (`APP_SPEC.md` §7 — RevenueCat remains the subscription authority, this
/// is just the mirror). Mirrors Android's `EntitlementMirrorRepository`.
protocol EntitlementMirrorRepository {
    func getEntitlement(uid: String) async -> DomainResult<Entitlement>
}
