package com.localbuzz.app.core.billing.revenuecat

import java.time.Instant

/** RevenueCat's `pro` entitlement identifier (APP_SPEC.md §5/§7). */
const val PRO_ENTITLEMENT_ID: String = "pro"

const val MONTHLY_PRODUCT_ID: String = "localbuzz_pro_monthly"
const val ANNUAL_PRODUCT_ID: String = "localbuzz_pro_yearly"
const val DEFAULT_OFFERING_ID: String = "default"

/** Where a subscription's purchase originated — drives which "Manage
 * subscription" destination the paywall routes to. */
enum class SubscriptionStore {
    PLAY_STORE,
    APP_STORE,
    STRIPE,
    RC_BILLING,
    PROMOTIONAL,
    UNKNOWN,
}

enum class RenewalState {
    WILL_RENEW,
    WILL_NOT_RENEW,
    UNKNOWN,
}

/**
 * Full-detail snapshot of the `pro` entitlement, built from RevenueCat's
 * `CustomerInfo`. This is intentionally separate from
 * [com.localbuzz.app.core.billing.EntitlementStatus] (Chunk 1's thin
 * `isProActive`/`configurationState` pair) rather than an extension of it —
 * that file lives outside this chunk's file ownership
 * (`core/billing/revenuecat/` only), so [RevenueCatEntitlementRepository]
 * maps this richer type *down* to the existing thin one for
 * `EntitlementRepository` conformance, and exposes this type directly for
 * anything (the paywall, feature gates) that needs the extra detail. See
 * `REVENUECAT_ANDROID.md` §2.
 */
sealed interface RevenueCatEntitlementState {

    /** SDK not yet configured and no cached `CustomerInfo` available yet. */
    data object Initializing : RevenueCatEntitlementState

    /** No public SDK key configured for this build (missing
     * `REVENUECAT_PUBLIC_SDK_KEY` in `local.properties`) — never treated as
     * "free trial ended", always surfaced as a distinct debug-only state. */
    data object NotConfigured : RevenueCatEntitlementState

    /** Configured, no active `pro` entitlement, nothing to display beyond
     * "not subscribed". */
    data class Free(val detail: EntitlementDetail) : RevenueCatEntitlementState

    /** Active, healthy `pro` entitlement. */
    data class Pro(val detail: EntitlementDetail) : RevenueCatEntitlementState

    /** Entitlement is still within its billing-retry grace period —
     * RevenueCat's `CustomerInfo.entitlements[pro].isActive` remains `true`
     * during this window, so access is NOT revoked, but the UI must surface
     * the problem so the user can fix their payment method. */
    data class BillingIssue(val detail: EntitlementDetail) : RevenueCatEntitlementState

    /** Entitlement lapsed (cancelled and the period ended, or grace period
     * exhausted) — access is revoked, distinct from [Free] so the paywall
     * can offer a "resubscribe" framing instead of a first-time pitch. */
    data class Expired(val detail: EntitlementDetail) : RevenueCatEntitlementState

    /** Fetching/refreshing `CustomerInfo` failed (e.g. network error) and no
     * usable cached value exists to fall back to. */
    data class Error(val message: String) : RevenueCatEntitlementState
}

/**
 * Rich entitlement fields the paywall / manage-subscription UI need beyond a
 * plain boolean. All fields are nullable/defaulted so a [Free] snapshot
 * (never had `pro`) can still be constructed.
 */
data class EntitlementDetail(
    val activeEntitlementIds: Set<String> = emptySet(),
    val productId: String? = null,
    val expiresAt: Instant? = null,
    val renewalState: RenewalState = RenewalState.UNKNOWN,
    val store: SubscriptionStore = SubscriptionStore.UNKNOWN,
    val managementUrl: String? = null,
    val customerInfoUpdatedAt: Instant? = null,
    /** True when this snapshot was served from RevenueCat's on-device cache
     * (no successful network refresh yet this session) — the offline/
     * "last known state" indicator reads this. */
    val isFromCache: Boolean = false,
)

/** Convenience accessor so call sites (feature gates, UI) don't need an
 * exhaustive `when` just to ask "is Pro unlocked right now". Billing-issue
 * access intentionally follows RevenueCat's own grace-period `isActive`
 * value (still counted as unlocked here) per the chunk spec. */
val RevenueCatEntitlementState.isProUnlocked: Boolean
    get() = this is RevenueCatEntitlementState.Pro || this is RevenueCatEntitlementState.BillingIssue

/** True while the real answer isn't known yet — callers gating protected
 * content must treat this as "keep showing a loading state", never as
 * implicitly locked or unlocked, so a slow first launch never flashes
 * protected content before locking it back down. */
val RevenueCatEntitlementState.isResolving: Boolean
    get() = this is RevenueCatEntitlementState.Initializing

val RevenueCatEntitlementState.detailOrNull: EntitlementDetail?
    get() = when (this) {
        is RevenueCatEntitlementState.Free -> detail
        is RevenueCatEntitlementState.Pro -> detail
        is RevenueCatEntitlementState.BillingIssue -> detail
        is RevenueCatEntitlementState.Expired -> detail
        else -> null
    }
