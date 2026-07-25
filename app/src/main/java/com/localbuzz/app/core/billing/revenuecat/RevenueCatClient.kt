package com.localbuzz.app.core.billing.revenuecat

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Every RevenueCat/Play Billing type this app touches, isolated behind one
 * small interface — no other file in this codebase imports
 * `com.revenuecat.purchases.*` directly. Two reasons:
 *
 * 1. RevenueCat's `CustomerInfo`/`EntitlementInfo`/`StoreProduct` are
 *    concrete SDK classes with no public constructor meant for test code to
 *    build — there is no supported way to hand-construct a "Pro, expires in
 *    30 days" `CustomerInfo` for a unit test. Mapping to plain data classes
 *    ([CustomerInfoSnapshot] etc.) at this one boundary means every other
 *    class in the feature can be tested with [FakeRevenueCatClient] and
 *    zero SDK dependency.
 * 2. It's the single place `Purchases.sharedInstance` (a static singleton)
 *    is touched, so nothing else needs to reason about SDK configuration
 *    order.
 */
interface RevenueCatClient {
    val isConfigured: Boolean

    /** Idempotent — safe to call more than once; the real implementation
     * only calls `Purchases.configure` the first time. */
    fun configure(context: Context, publicApiKey: String, appUserId: String?)

    suspend fun logIn(appUserId: String): RevenueCatOutcome<CustomerInfoSnapshot>
    suspend fun logOut(): RevenueCatOutcome<CustomerInfoSnapshot>

    suspend fun getCustomerInfo(): RevenueCatOutcome<CustomerInfoSnapshot>
    suspend fun getOfferings(): RevenueCatOutcome<OfferingsSnapshot>

    suspend fun purchase(activity: Activity, packageToPurchase: PackageSnapshot): PurchaseOutcome
    suspend fun restorePurchases(): RevenueCatOutcome<CustomerInfoSnapshot>

    /** Pushed whenever the SDK receives a fresh `CustomerInfo` on its own
     * (renewal, external change) — separate from the request/response calls
     * above. */
    fun observeCustomerInfoUpdates(): Flow<CustomerInfoSnapshot>
}

sealed interface RevenueCatOutcome<out T> {
    data class Success<T>(val value: T) : RevenueCatOutcome<T>
    data class Failure(val error: RevenueCatClientError) : RevenueCatOutcome<Nothing>
}

sealed interface PurchaseOutcome {
    data class Success(val customerInfo: CustomerInfoSnapshot) : PurchaseOutcome
    data object Cancelled : PurchaseOutcome
    data object Pending : PurchaseOutcome
    data class AlreadyOwned(val customerInfo: CustomerInfoSnapshot) : PurchaseOutcome
    data class Failed(val error: RevenueCatClientError) : PurchaseOutcome
}

data class RevenueCatClientError(
    val code: RevenueCatErrorCode,
    val message: String,
)

enum class RevenueCatErrorCode {
    NETWORK_ERROR,
    CONFIGURATION_ERROR,
    NOT_CONFIGURED,
    STORE_PROBLEM,
    PURCHASE_NOT_ALLOWED,
    PRODUCT_NOT_AVAILABLE,
    RECEIPT_ALREADY_IN_USE,
    INVALID_CREDENTIALS,
    PRODUCT_ALREADY_OWNED,
    UNKNOWN,
}

data class CustomerInfoSnapshot(
    val activeEntitlementIds: Set<String>,
    val entitlements: Map<String, EntitlementInfoSnapshot>,
    val managementUrl: String?,
    val requestDate: Instant,
    val isFromCache: Boolean,
)

data class EntitlementInfoSnapshot(
    val identifier: String,
    val isActive: Boolean,
    val willRenew: Boolean,
    val productIdentifier: String,
    val expirationDate: Instant?,
    val store: SubscriptionStore,
    val billingIssueDetectedAt: Instant?,
)

data class OfferingsSnapshot(
    val currentOfferingId: String?,
    val offerings: Map<String, OfferingSnapshot>,
)

data class OfferingSnapshot(
    val identifier: String,
    val packages: List<PackageSnapshot>,
)

data class PackageSnapshot(
    val identifier: String,
    val productId: String,
    val storeProduct: StoreProductSnapshot,
)

data class StoreProductSnapshot(
    val productId: String,
    val priceFormatted: String,
    val priceAmountMicros: Long,
    val currencyCode: String,
    val title: String,
    val description: String,
    /** Human-readable trial/intro-offer text (e.g. "7 days free, then
     * $4.99/month") pre-formatted from the store's pricing phases — never a
     * hard-coded string in UI code, per the chunk's "do not hard-code trial
     * terms" requirement. Null when the product has no trial/intro offer. */
    val introductoryOfferText: String?,
)

fun CustomerInfoSnapshot.hasEntitlement(entitlementId: String): Boolean =
    activeEntitlementIds.contains(entitlementId)
