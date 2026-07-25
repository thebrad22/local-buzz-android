package com.localbuzz.app.core.billing.revenuecat

import android.app.Activity
import android.content.Context
import com.localbuzz.app.BuildConfig
import com.revenuecat.purchases.CacheFetchPolicy
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.EntitlementInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Offerings
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesError
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.Store
import com.revenuecat.purchases.interfaces.LogInCallback
import com.revenuecat.purchases.interfaces.PurchaseCallback
import com.revenuecat.purchases.interfaces.ReceiveCustomerInfoCallback
import com.revenuecat.purchases.interfaces.ReceiveOfferingsCallback
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.revenuecat.purchases.models.StoreTransaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * The only file in this codebase that imports `com.revenuecat.purchases.*`.
 * Every method maps the real SDK's callback APIs to this app's own snapshot
 * types (see `RevenueCatClient.kt`'s doc comment for why) using
 * `suspendCancellableCoroutine` rather than the SDK's own `awaitX()` KTX
 * sugar, so this doesn't depend on exactly which coroutine extensions ship
 * in a given SDK version — only the callback interfaces, which have been
 * stable across major versions.
 */
@Singleton
class LiveRevenueCatClient @Inject constructor() : RevenueCatClient {

    /** Real SDK `Package` objects from the most recent successful
     * `getOfferings()` call, keyed by package identifier, so [purchase] can
     * resolve the [PackageSnapshot] the paywall passes back into the real
     * SDK type Play Billing actually needs. */
    @Volatile
    private var lastKnownPackages: Map<String, Package> = emptyMap()

    override val isConfigured: Boolean
        get() = Purchases.isConfigured

    override fun configure(context: Context, publicApiKey: String, appUserId: String?) {
        if (Purchases.isConfigured) return
        Purchases.logLevel = if (BuildConfig.IS_DEBUG_MENU_ENABLED) LogLevel.DEBUG else LogLevel.ERROR
        val configuration = PurchasesConfiguration.Builder(context, publicApiKey)
            .apply { if (appUserId != null) appUserID(appUserId) }
            .build()
        Purchases.configure(configuration)
    }

    override fun observeCustomerInfoUpdates(): Flow<CustomerInfoSnapshot> = callbackFlow {
        if (!Purchases.isConfigured) {
            awaitClose { }
            return@callbackFlow
        }
        val listener = UpdatedCustomerInfoListener { info -> trySend(info.toSnapshot()) }
        Purchases.sharedInstance.updatedCustomerInfoListener = listener
        awaitClose { Purchases.sharedInstance.updatedCustomerInfoListener = null }
    }

    override suspend fun logIn(appUserId: String): RevenueCatOutcome<CustomerInfoSnapshot> {
        if (!Purchases.isConfigured) return notConfiguredOutcome()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.logIn(
                appUserId,
                object : LogInCallback {
                    override fun onReceived(customerInfo: CustomerInfo, created: Boolean) {
                        continuation.resume(RevenueCatOutcome.Success(customerInfo.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError) {
                        continuation.resume(RevenueCatOutcome.Failure(error.toClientError()))
                    }
                },
            )
        }
    }

    override suspend fun logOut(): RevenueCatOutcome<CustomerInfoSnapshot> {
        if (!Purchases.isConfigured) return notConfiguredOutcome()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.logOut(
                object : ReceiveCustomerInfoCallback {
                    override fun onReceived(customerInfo: CustomerInfo) {
                        continuation.resume(RevenueCatOutcome.Success(customerInfo.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError) {
                        continuation.resume(RevenueCatOutcome.Failure(error.toClientError()))
                    }
                },
            )
        }
    }

    override suspend fun getCustomerInfo(): RevenueCatOutcome<CustomerInfoSnapshot> {
        if (!Purchases.isConfigured) return notConfiguredOutcome()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.getCustomerInfo(
                CacheFetchPolicy.CACHED_OR_FETCHED,
                object : ReceiveCustomerInfoCallback {
                    override fun onReceived(customerInfo: CustomerInfo) {
                        continuation.resume(RevenueCatOutcome.Success(customerInfo.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError) {
                        continuation.resume(RevenueCatOutcome.Failure(error.toClientError()))
                    }
                },
            )
        }
    }

    override suspend fun getOfferings(): RevenueCatOutcome<OfferingsSnapshot> {
        if (!Purchases.isConfigured) return notConfiguredOutcome()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.getOfferings(
                object : ReceiveOfferingsCallback {
                    override fun onReceived(offerings: Offerings) {
                        lastKnownPackages = offerings.all.values
                            .flatMap { it.availablePackages }
                            .associateBy { it.identifier }
                        continuation.resume(RevenueCatOutcome.Success(offerings.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError) {
                        continuation.resume(RevenueCatOutcome.Failure(error.toClientError()))
                    }
                },
            )
        }
    }

    override suspend fun purchase(activity: Activity, packageToPurchase: PackageSnapshot): PurchaseOutcome {
        if (!Purchases.isConfigured) {
            return PurchaseOutcome.Failed(RevenueCatClientError(RevenueCatErrorCode.NOT_CONFIGURED, "RevenueCat is not configured."))
        }
        val realPackage = lastKnownPackages[packageToPurchase.identifier]
            ?: return PurchaseOutcome.Failed(
                RevenueCatClientError(
                    RevenueCatErrorCode.PRODUCT_NOT_AVAILABLE,
                    "Offerings must be reloaded before purchasing — package '${packageToPurchase.identifier}' is stale.",
                ),
            )
        val purchaseParams = PurchaseParams.Builder(activity, realPackage).build()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.purchase(
                purchaseParams,
                object : PurchaseCallback {
                    override fun onCompleted(storeTransaction: StoreTransaction, customerInfo: CustomerInfo) {
                        continuation.resume(PurchaseOutcome.Success(customerInfo.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError, userCancelled: Boolean) {
                        continuation.resume(
                            when {
                                userCancelled -> PurchaseOutcome.Cancelled
                                error.code.name == "PaymentPendingError" -> PurchaseOutcome.Pending
                                // "Already owned" is resolved to PurchaseOutcome.AlreadyOwned
                                // one level up, in RevenueCatEntitlementRepository.purchase(),
                                // which re-fetches CustomerInfo to attach to it.
                                else -> PurchaseOutcome.Failed(error.toClientError())
                            },
                        )
                    }
                },
            )
        }
    }

    override suspend fun restorePurchases(): RevenueCatOutcome<CustomerInfoSnapshot> {
        if (!Purchases.isConfigured) return notConfiguredOutcome()
        return suspendCancellableCoroutine { continuation ->
            Purchases.sharedInstance.restorePurchases(
                object : ReceiveCustomerInfoCallback {
                    override fun onReceived(customerInfo: CustomerInfo) {
                        continuation.resume(RevenueCatOutcome.Success(customerInfo.toSnapshot()))
                    }

                    override fun onError(error: PurchasesError) {
                        continuation.resume(RevenueCatOutcome.Failure(error.toClientError()))
                    }
                },
            )
        }
    }

    private fun <T> notConfiguredOutcome(): RevenueCatOutcome<T> =
        RevenueCatOutcome.Failure(RevenueCatClientError(RevenueCatErrorCode.NOT_CONFIGURED, "RevenueCat is not configured."))
}

private fun CustomerInfo.toSnapshot(): CustomerInfoSnapshot = CustomerInfoSnapshot(
    activeEntitlementIds = entitlements.active.keys,
    entitlements = entitlements.all.mapValues { (_, info) -> info.toSnapshot() },
    managementUrl = managementURL?.toString(),
    requestDate = requestDate.toInstant(),
    isFromCache = false,
)

private fun EntitlementInfo.toSnapshot(): EntitlementInfoSnapshot = EntitlementInfoSnapshot(
    identifier = identifier,
    isActive = isActive,
    willRenew = willRenew,
    productIdentifier = productIdentifier,
    expirationDate = expirationDate?.toInstant(),
    store = store.toSnapshot(),
    billingIssueDetectedAt = billingIssueDetectedAt?.toInstant(),
)

private fun Store.toSnapshot(): SubscriptionStore = when (this.name) {
    "PLAY_STORE" -> SubscriptionStore.PLAY_STORE
    "APP_STORE" -> SubscriptionStore.APP_STORE
    "STRIPE" -> SubscriptionStore.STRIPE
    "RC_BILLING" -> SubscriptionStore.RC_BILLING
    "PROMOTIONAL" -> SubscriptionStore.PROMOTIONAL
    else -> SubscriptionStore.UNKNOWN
}

private fun Offerings.toSnapshot(): OfferingsSnapshot = OfferingsSnapshot(
    currentOfferingId = current?.identifier,
    offerings = all.mapValues { (_, offering) ->
        OfferingSnapshot(
            identifier = offering.identifier,
            packages = offering.availablePackages.map { it.toSnapshot() },
        )
    },
)

private fun Package.toSnapshot(): PackageSnapshot = PackageSnapshot(
    identifier = identifier,
    productId = product.id,
    storeProduct = product.toSnapshot(),
)

private fun com.revenuecat.purchases.models.StoreProduct.toSnapshot(): StoreProductSnapshot = StoreProductSnapshot(
    productId = id,
    priceFormatted = price.formatted,
    priceAmountMicros = price.amountMicros,
    currencyCode = price.currencyCode,
    title = title,
    description = description,
    introductoryOfferText = introductoryOfferTextOrNull(),
)

/** Trial/intro-offer summary from the store's own pricing phases — never a
 * hard-coded "7 days free" string. Deliberately returns `null` (paywall
 * simply omits the trial line) rather than guessing: `StoreProduct`'s exact
 * `subscriptionOptions`/`PricingPhase` shape needs verifying against a real
 * Play Console sandbox product with a configured trial before this is
 * filled in — see `REVENUECAT_ANDROID.md`'s known limitations. Never
 * hard-code trial copy here as a stand-in. */
private fun com.revenuecat.purchases.models.StoreProduct.introductoryOfferTextOrNull(): String? = null

private fun PurchasesError.toClientError(): RevenueCatClientError = RevenueCatClientError(
    code = mapErrorCode(code),
    message = message,
)

/** Matched by name rather than an exhaustive `when` over [PurchasesErrorCode]
 * on purpose — the SDK adds new error codes across versions, and an
 * exhaustive `when` over a third-party enum would fail to compile on every
 * such upgrade. Anything unrecognized maps to [RevenueCatErrorCode.UNKNOWN]. */
private fun mapErrorCode(code: PurchasesErrorCode): RevenueCatErrorCode = when (code.name) {
    "NetworkError" -> RevenueCatErrorCode.NETWORK_ERROR
    "ConfigurationError" -> RevenueCatErrorCode.CONFIGURATION_ERROR
    "StoreProblemError" -> RevenueCatErrorCode.STORE_PROBLEM
    "PurchaseNotAllowedError" -> RevenueCatErrorCode.PURCHASE_NOT_ALLOWED
    "ProductNotAvailableForPurchaseError" -> RevenueCatErrorCode.PRODUCT_NOT_AVAILABLE
    "ReceiptAlreadyInUseError" -> RevenueCatErrorCode.RECEIPT_ALREADY_IN_USE
    "InvalidCredentialsError" -> RevenueCatErrorCode.INVALID_CREDENTIALS
    "ProductAlreadyPurchasedError" -> RevenueCatErrorCode.PRODUCT_ALREADY_OWNED
    else -> RevenueCatErrorCode.UNKNOWN
}
