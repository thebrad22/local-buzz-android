package com.localbuzz.app.core.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import dagger.Lazy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Performs the one-time Firebase setup that has to happen before any other
 * Firebase API is touched: installing an App Check provider, pointing SDKs
 * at the Emulator Suite in debug builds (must happen before first use of
 * each SDK instance), and configuring Firestore's offline cache. Call
 * [initialize] exactly once, as early as possible (see
 * [com.localbuzz.app.LocalBuzzApplication]).
 *
 * Never throws — every failure degrades to
 * [FirebaseAvailabilityState.Unavailable] with a short, safe summary
 * (APP_SPEC.md §6, §9: never crash on missing/broken backend config).
 */
@Singleton
class FirebaseInitializer @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val authLazy: Lazy<FirebaseAuth>,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val storageLazy: Lazy<FirebaseStorage>,
) {
    private val _state = MutableStateFlow<FirebaseAvailabilityState>(FirebaseAvailabilityState.NotConfigured)
    val state: StateFlow<FirebaseAvailabilityState> = _state.asStateFlow()

    fun initialize() {
        if (!firebaseAvailability.isConfigured) {
            _state.value = FirebaseAvailabilityState.NotConfigured
            return
        }

        _state.value = FirebaseAvailabilityState.Initializing
        try {
            installAppCheckProvider()
            configureFirestorePersistence()

            val useEmulators = FirebaseEnvironment.shouldUseEmulators
            if (useEmulators) {
                connectEmulators()
            }
            _state.value = FirebaseAvailabilityState.Available(usingEmulators = useEmulators)
        } catch (error: IllegalStateException) {
            // Thrown when FirebaseApp itself never actually initialized despite
            // isConfigured being true (e.g. a malformed google-services.json).
            Log.w(TAG, "Firebase initialization failed", error)
            _state.value = FirebaseAvailabilityState.Unavailable("Firebase failed to initialize.")
        } catch (error: RuntimeException) {
            Log.w(TAG, "Firebase initialization failed", error)
            _state.value = FirebaseAvailabilityState.Unavailable("Firebase failed to initialize.")
        }
    }

    private fun installAppCheckProvider() {
        // installAppCheckProviderFactory() itself is implemented once per
        // build variant (src/debug/ vs src/release/), not branched here —
        // `firebase-appcheck-debug` is a debugImplementation-only dependency
        // (app/build.gradle.kts), so the debug provider class isn't even on
        // a release build's compile classpath, let alone shipped in one
        // (APP_SPEC.md §8: debug bypasses must never function in release).
        installAppCheckProviderFactory(Firebase.appCheck)
    }

    private fun configureFirestorePersistence() {
        // Current (non-deprecated) cache-settings API. Building settings is
        // synchronous and purely local — it never blocks on a network
        // round-trip, so this can't slow down app startup.
        firestoreLazy.get().firestoreSettings = firestoreSettings {
            setLocalCacheSettings(persistentCacheSettings { })
        }
    }

    private fun connectEmulators() {
        val host = FirebaseEnvironment.ANDROID_EMULATOR_HOST
        authLazy.get().useEmulator(host, FirebaseEnvironment.AUTH_EMULATOR_PORT)
        firestoreLazy.get().useEmulator(host, FirebaseEnvironment.FIRESTORE_EMULATOR_PORT)
        functionsLazy.get().useEmulator(host, FirebaseEnvironment.FUNCTIONS_EMULATOR_PORT)
        storageLazy.get().useEmulator(host, FirebaseEnvironment.STORAGE_EMULATOR_PORT)
    }

    private companion object {
        const val TAG = "FirebaseInitializer"
    }
}
