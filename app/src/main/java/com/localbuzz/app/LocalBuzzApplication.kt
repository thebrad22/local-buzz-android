package com.localbuzz.app

import android.app.Application
import com.localbuzz.app.core.firebase.FirebaseInitializer
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * [FirebaseInitializer.initialize] is the only Firebase-related call made
 * from here, and it never throws: it no-ops entirely when
 * `google-services.json` is missing, and degrades to
 * [com.localbuzz.app.core.firebase.FirebaseAvailabilityState.Unavailable]
 * if initialization itself fails.
 *
 * [com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator.start]
 * is deliberately **not** called eagerly here — unlike [FirebaseInitializer],
 * it has no "never crash" guarantee: it launches a coroutine that reaches
 * real `FirebaseAuth.getInstance()`, which throws if `FirebaseApp` isn't
 * initialized in the process (confirmed by running the test suite — this
 * doesn't just affect Robolectric, it's a real gap for any build where
 * Firebase isn't available). [RevenueCatEntitlementRepository]'s own `init`
 * block already calls `.start()` as a best-effort trigger the first time
 * anything injects it (paywall/gate access) — see
 * `feature/subscription/INTEGRATION_REQUIREMENTS.md` §5, which documents
 * the eager-`onCreate()` hook as an optional tightening of that timing
 * window, not a requirement. Making it crash-safe is a `RevenueCatIdentityCoordinator`
 * design fix, not something to route around from here.
 */
@HiltAndroidApp
class LocalBuzzApplication : Application() {

    @Inject
    lateinit var firebaseInitializer: FirebaseInitializer

    override fun onCreate() {
        super.onCreate()
        firebaseInitializer.initialize()
    }
}
