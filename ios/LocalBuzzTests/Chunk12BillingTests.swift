import XCTest
@testable import LocalBuzz

final class Chunk12BillingTests: XCTestCase {
    private func entitlement(
        active: Bool = true, willRenew: Bool = true, billingIssue: Date? = nil,
        store: SubscriptionStore = .appStore, id: String = proEntitlementId
    ) -> EntitlementInfoSnapshot {
        EntitlementInfoSnapshot(
            identifier: id, isActive: active, willRenew: willRenew,
            productIdentifier: annualProductId, expirationDate: Date(timeIntervalSince1970: 2_000_000_000),
            store: store, billingIssueDetectedAt: billingIssue
        )
    }

    private func info(_ ents: [EntitlementInfoSnapshot]) -> CustomerInfoSnapshot {
        CustomerInfoSnapshot(
            activeEntitlementIds: Set(ents.filter(\.isActive).map(\.identifier)),
            entitlements: Dictionary(uniqueKeysWithValues: ents.map { ($0.identifier, $0) }),
            managementUrl: nil, requestDate: Date(timeIntervalSince1970: 1), isFromCache: false
        )
    }

    func testCustomerInfoToState() {
        XCTAssertEqual(info([]).toState().detailOrNil?.activeEntitlementIds, [])
        if case .free = info([]).toState() {} else { XCTFail("expected free") }
        if case .pro = info([entitlement()]).toState() {} else { XCTFail("expected pro") }
        if case .billingIssue = info([entitlement(billingIssue: Date())]).toState() {} else { XCTFail("expected billingIssue") }
        if case .expired = info([entitlement(active: false)]).toState() {} else { XCTFail("expected expired") }
    }

    func testRenewalAndStoreMapping() {
        let d = info([entitlement(willRenew: false)]).toState().detailOrNil
        XCTAssertEqual(d?.renewalState, .willNotRenew)
        XCTAssertEqual(d?.store, .appStore)
        XCTAssertEqual(d?.productId, annualProductId)
    }

    func testUnlockAndResolvingSemantics() {
        XCTAssertTrue(RevenueCatEntitlementState.pro(EntitlementDetail()).isProUnlocked)
        XCTAssertTrue(RevenueCatEntitlementState.billingIssue(EntitlementDetail()).isProUnlocked)
        XCTAssertFalse(RevenueCatEntitlementState.expired(EntitlementDetail()).isProUnlocked)
        XCTAssertFalse(RevenueCatEntitlementState.notConfigured.isProUnlocked)
        XCTAssertTrue(RevenueCatEntitlementState.initializing.isResolving)
        XCTAssertFalse(RevenueCatEntitlementState.free(EntitlementDetail()).isResolving)
    }

    func testLegacyStatus() {
        XCTAssertEqual(RevenueCatEntitlementState.notConfigured.legacyStatus.configurationState, .notConfigured)
        XCTAssertEqual(RevenueCatEntitlementState.free(EntitlementDetail()).legacyStatus.configurationState, .configured)
        XCTAssertTrue(RevenueCatEntitlementState.pro(EntitlementDetail()).legacyStatus.isProActive)
    }

    func testGates() {
        XCTAssertEqual(SubscriptionGates.gateState(for: .initializing), .loading)
        XCTAssertEqual(SubscriptionGates.gateState(for: .free(EntitlementDetail())), .locked)
        XCTAssertEqual(SubscriptionGates.gateState(for: .pro(EntitlementDetail())), .unlocked)
        XCTAssertEqual(SubscriptionGates.quotaTier(for: .billingIssue(EntitlementDetail())), .pro)
        XCTAssertEqual(SubscriptionGates.quotaTier(for: .initializing), .loading)
        XCTAssertEqual(SubscriptionGates.quotaTier(for: .error("x")), .free)
    }

    func testPlanBadgeFromState() {
        XCTAssertEqual(PlanBadge.from(state: .billingIssue(EntitlementDetail())), .billingIssue)
        XCTAssertEqual(PlanBadge.from(state: .expired(EntitlementDetail())), .free)
        XCTAssertEqual(PlanBadge.from(state: .initializing), .unknown)
        XCTAssertEqual(PlanBadge.from(state: .pro(EntitlementDetail())), .pro)
    }

    func testPaywallStateBuilder() {
        let pkg = PackageSnapshot(
            identifier: "$rc_annual", productId: annualProductId,
            storeProduct: StoreProductSnapshot(productId: annualProductId, priceFormatted: "$39.99", title: "t", description: "d", introductoryOfferText: "7 days free")
        )
        let offerings = OfferingsSnapshot(
            currentOfferingId: "default",
            offerings: ["default": OfferingSnapshot(identifier: "default", packages: [pkg])]
        )
        XCTAssertEqual(PaywallStateBuilder.build(entitlement: .initializing, offerings: .loading), .loading)
        XCTAssertEqual(PaywallStateBuilder.build(entitlement: .notConfigured, offerings: .loading), .notConfigured)
        XCTAssertEqual(PaywallStateBuilder.build(entitlement: .free(EntitlementDetail()), offerings: .loading), .loading)
        XCTAssertEqual(PaywallStateBuilder.build(entitlement: .free(EntitlementDetail()), offerings: .failed("no")), .offeringsUnavailable("no"))
        guard case let .needsSubscription(packages) = PaywallStateBuilder.build(entitlement: .expired(EntitlementDetail()), offerings: .loaded(offerings)) else {
            return XCTFail("expected needsSubscription")
        }
        XCTAssertEqual(packages.count, 1)
        XCTAssertTrue(packages[0].isAnnual)
        XCTAssertEqual(packages[0].introOfferText, "7 days free")
        if case .currentSubscriber = PaywallStateBuilder.build(entitlement: .pro(EntitlementDetail()), offerings: .loading) {} else { XCTFail() }
    }

    func testManageUrlRouting() {
        XCTAssertEqual(SubscriptionLinks.manageUrl(store: .appStore, productId: "p", managementUrl: "https://x"), "https://x")
        XCTAssertEqual(SubscriptionLinks.manageUrl(store: .appStore, productId: "p", managementUrl: nil), SubscriptionLinks.appStoreSubscriptions)
        XCTAssertEqual(SubscriptionLinks.manageUrl(store: .stripe, productId: "p", managementUrl: nil), nil)
        XCTAssertTrue(SubscriptionLinks.manageUrl(store: .playStore, productId: "p", managementUrl: nil)!.contains("sku=p"))
    }

    func testIntroOfferText() {
        XCTAssertEqual(IntroOfferText.format(isFreeTrial: true, value: 7, unit: .day), "7 days free")
        XCTAssertEqual(IntroOfferText.format(isFreeTrial: true, value: 1, unit: .month), "1 month free")
        XCTAssertNil(IntroOfferText.format(isFreeTrial: false, value: 7, unit: .day))
    }

    func testAccountSubscriptionTitles() {
        var s = AccountSubscriptionUiState()
        s.planState = .billingIssue
        XCTAssertEqual(s.title, "LocalBuzz Pro — billing issue")
        s.planState = .free
        XCTAssertEqual(s.title, "Free plan")
        XCTAssertEqual(AccountSubscriptionUiState.planState(for: .error("x")), .error)
    }
}
