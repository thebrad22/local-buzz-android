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
 * if initialization itself fails. RevenueCat stays behind
 * [com.localbuzz.app.core.billing.SubscriptionManager] and is untouched
 * here — a missing RevenueCat key can never crash app startup either.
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
