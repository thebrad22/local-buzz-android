package com.localbuzz.app.core.billing.revenuecat

/**
 * Event names + param keys for [com.localbuzz.app.core.firebase.AnalyticsLogger].
 * Never log a purchase token, full `CustomerInfo`, a RevenueCat/Stripe
 * secret, an email address, or any payment identifier as a param value —
 * every param here is a package identifier, a boolean, or an enum name,
 * none of which identify a person or a transaction (APP_SPEC.md §8).
 */
object SubscriptionAnalyticsEvents {
    const val PAYWALL_VIEWED = "paywall_viewed"
    const val PACKAGE_SELECTED = "paywall_package_selected"
    const val PURCHASE_STARTED = "paywall_purchase_started"
    const val PURCHASE_CANCELLED = "paywall_purchase_cancelled"
    const val PURCHASE_COMPLETED = "paywall_purchase_completed"
    const val RESTORE_STARTED = "paywall_restore_started"
    const val RESTORE_COMPLETED = "paywall_restore_completed"
    const val MANAGE_SUBSCRIPTION_OPENED = "paywall_manage_subscription_opened"

    const val PARAM_PACKAGE_ID = "package_id"
    const val PARAM_PRODUCT_ID = "product_id"
    const val PARAM_STORE = "store"
    const val PARAM_RESULT = "result"
}
