package com.localbuzz.app.core.billing

/** Result of attempting a purchase/restore action through the subscription
 * SDK. Modeled now so the Subscription screen has a real (if inert) contract
 * to call, instead of a hard-coded disabled button with no backing type. */
sealed interface BillingActionResult {
    data object NotConfigured : BillingActionResult
    data class Failed(val message: String) : BillingActionResult
    data object Success : BillingActionResult
}

/**
 * Thin wrapper feature code calls to purchase/restore. Backed by RevenueCat
 * in a later chunk; for now [NoOpSubscriptionManager] always reports
 * "billing not configured" per APP_SPEC.md §7 (no fake production key, no
 * RevenueCat.configure() call with an empty string).
 */
interface SubscriptionManager {
    val isBillingConfigured: Boolean
    suspend fun purchaseMonthly(): BillingActionResult
    suspend fun purchaseAnnual(): BillingActionResult
    suspend fun restorePurchases(): BillingActionResult
}

class NoOpSubscriptionManager @javax.inject.Inject constructor() : SubscriptionManager {
    override val isBillingConfigured: Boolean = false

    override suspend fun purchaseMonthly(): BillingActionResult = BillingActionResult.NotConfigured
    override suspend fun purchaseAnnual(): BillingActionResult = BillingActionResult.NotConfigured
    override suspend fun restorePurchases(): BillingActionResult = BillingActionResult.NotConfigured
}
