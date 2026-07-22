package com.localbuzz.app.core.billing

/** Mirrors the `pro` entitlement concept from APP_SPEC.md §5/§7 without
 * depending on any RevenueCat or Firebase type in feature code. */
enum class BillingConfigurationState {
    NOT_CONFIGURED,
    CONFIGURED,
}

data class EntitlementStatus(
    val isProActive: Boolean,
    val configurationState: BillingConfigurationState,
)
