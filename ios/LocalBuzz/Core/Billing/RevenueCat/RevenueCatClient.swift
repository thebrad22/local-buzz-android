import Foundation

/// Every RevenueCat type this app touches, isolated behind one small
/// protocol (mirrors Android's `RevenueCatClient`) so everything else is
/// testable with a fake and nothing else imports `RevenueCat`.
protocol RevenueCatClient: AnyObject {
    var isConfigured: Bool { get }
    /// Idempotent.
    func configure(publicApiKey: String, appUserId: String?)
    func logIn(appUserId: String) async -> RevenueCatOutcome<CustomerInfoSnapshot>
    func logOut() async -> RevenueCatOutcome<CustomerInfoSnapshot>
    func getCustomerInfo() async -> RevenueCatOutcome<CustomerInfoSnapshot>
    func getOfferings() async -> RevenueCatOutcome<OfferingsSnapshot>
    func purchase(package: PackageSnapshot) async -> PurchaseOutcome
    func restorePurchases() async -> RevenueCatOutcome<CustomerInfoSnapshot>
    /// Fresh `CustomerInfo` pushed by the SDK on its own (renewal, external change).
    func observeCustomerInfoUpdates() -> AsyncStream<CustomerInfoSnapshot>
}
