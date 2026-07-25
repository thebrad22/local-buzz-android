package com.localbuzz.app.core.billing.revenuecat

import android.app.Activity
import android.content.Context
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Hand-written fake — this codebase's established test convention (no
 * mocking library for SDK-shaped types; see `PROJECT_STATE.md`'s testing
 * conventions). Exists specifically because RevenueCat's real `CustomerInfo`
 * has no public constructor test code can use — see `RevenueCatClient.kt`'s
 * doc comment.
 */
class FakeRevenueCatClient : RevenueCatClient {

    var configureCallCount = 0
        private set
    var lastConfiguredAppUserId: String? = null
        private set
    val loggedInUserIds = mutableListOf<String>()
    var logOutCallCount = 0
        private set

    override var isConfigured: Boolean = false

    var customerInfoResult: RevenueCatOutcome<CustomerInfoSnapshot> = RevenueCatOutcome.Success(freeCustomerInfo())
    var offeringsResult: RevenueCatOutcome<OfferingsSnapshot> = RevenueCatOutcome.Success(defaultOfferings())
    var purchaseResult: PurchaseOutcome = PurchaseOutcome.Cancelled
    var restoreResult: RevenueCatOutcome<CustomerInfoSnapshot> = RevenueCatOutcome.Success(freeCustomerInfo())
    var logInResult: RevenueCatOutcome<CustomerInfoSnapshot> = RevenueCatOutcome.Success(freeCustomerInfo())
    var logOutResult: RevenueCatOutcome<CustomerInfoSnapshot> = RevenueCatOutcome.Success(freeCustomerInfo())

    private val updates = MutableSharedFlow<CustomerInfoSnapshot>(extraBufferCapacity = 16)

    fun emitCustomerInfoUpdate(info: CustomerInfoSnapshot) {
        updates.tryEmit(info)
    }

    override fun configure(context: Context, publicApiKey: String, appUserId: String?) {
        configureCallCount++
        lastConfiguredAppUserId = appUserId
        isConfigured = true
    }

    override suspend fun logIn(appUserId: String): RevenueCatOutcome<CustomerInfoSnapshot> {
        loggedInUserIds.add(appUserId)
        return logInResult
    }

    override suspend fun logOut(): RevenueCatOutcome<CustomerInfoSnapshot> {
        logOutCallCount++
        return logOutResult
    }

    override suspend fun getCustomerInfo(): RevenueCatOutcome<CustomerInfoSnapshot> = customerInfoResult

    override suspend fun getOfferings(): RevenueCatOutcome<OfferingsSnapshot> = offeringsResult

    override suspend fun purchase(activity: Activity, packageToPurchase: PackageSnapshot): PurchaseOutcome = purchaseResult

    override suspend fun restorePurchases(): RevenueCatOutcome<CustomerInfoSnapshot> = restoreResult

    override fun observeCustomerInfoUpdates(): Flow<CustomerInfoSnapshot> = updates

    companion object {
        fun freeCustomerInfo(isFromCache: Boolean = false): CustomerInfoSnapshot = CustomerInfoSnapshot(
            activeEntitlementIds = emptySet(),
            entitlements = emptyMap(),
            managementUrl = null,
            requestDate = Instant.EPOCH,
            isFromCache = isFromCache,
        )

        fun proCustomerInfo(
            productId: String = MONTHLY_PRODUCT_ID,
            billingIssue: Boolean = false,
            expiresAt: Instant? = Instant.EPOCH.plusSeconds(3600),
            isFromCache: Boolean = false,
        ): CustomerInfoSnapshot {
            val entitlement = EntitlementInfoSnapshot(
                identifier = PRO_ENTITLEMENT_ID,
                isActive = true,
                willRenew = true,
                productIdentifier = productId,
                expirationDate = expiresAt,
                store = SubscriptionStore.PLAY_STORE,
                billingIssueDetectedAt = if (billingIssue) Instant.EPOCH else null,
            )
            return CustomerInfoSnapshot(
                activeEntitlementIds = setOf(PRO_ENTITLEMENT_ID),
                entitlements = mapOf(PRO_ENTITLEMENT_ID to entitlement),
                managementUrl = "https://play.google.com/store/account/subscriptions",
                requestDate = Instant.EPOCH,
                isFromCache = isFromCache,
            )
        }

        fun expiredCustomerInfo(productId: String = MONTHLY_PRODUCT_ID): CustomerInfoSnapshot {
            val entitlement = EntitlementInfoSnapshot(
                identifier = PRO_ENTITLEMENT_ID,
                isActive = false,
                willRenew = false,
                productIdentifier = productId,
                expirationDate = Instant.EPOCH,
                store = SubscriptionStore.PLAY_STORE,
                billingIssueDetectedAt = null,
            )
            return CustomerInfoSnapshot(
                activeEntitlementIds = emptySet(),
                entitlements = mapOf(PRO_ENTITLEMENT_ID to entitlement),
                managementUrl = null,
                requestDate = Instant.EPOCH,
                isFromCache = false,
            )
        }

        fun defaultOfferings(): OfferingsSnapshot {
            val monthly = PackageSnapshot(
                identifier = "monthly",
                productId = MONTHLY_PRODUCT_ID,
                storeProduct = StoreProductSnapshot(
                    productId = MONTHLY_PRODUCT_ID,
                    priceFormatted = "$4.99",
                    priceAmountMicros = 4_990_000,
                    currencyCode = "USD",
                    title = "LocalBuzz Pro Monthly",
                    description = "Monthly Pro subscription",
                    introductoryOfferText = null,
                ),
            )
            val annual = PackageSnapshot(
                identifier = "annual",
                productId = ANNUAL_PRODUCT_ID,
                storeProduct = StoreProductSnapshot(
                    productId = ANNUAL_PRODUCT_ID,
                    priceFormatted = "$39.99",
                    priceAmountMicros = 39_990_000,
                    currencyCode = "USD",
                    title = "LocalBuzz Pro Annual",
                    description = "Annual Pro subscription",
                    introductoryOfferText = "7 days free",
                ),
            )
            val offering = OfferingSnapshot(identifier = DEFAULT_OFFERING_ID, packages = listOf(monthly, annual))
            return OfferingsSnapshot(currentOfferingId = DEFAULT_OFFERING_ID, offerings = mapOf(DEFAULT_OFFERING_ID to offering))
        }
    }
}
