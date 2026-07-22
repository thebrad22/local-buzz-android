package com.localbuzz.app.core.firebase

import com.localbuzz.app.BuildConfig

/**
 * Firebase Emulator Suite connection details for debug builds (see
 * FIREBASE_SETUP.md / PROJECT_STATE.md for the full port table — these must
 * stay in sync with root `firebase.json`).
 *
 * Kept as plain, context-free constants/properties (no Android `Context`)
 * so the emulator-mode decision logic is trivially unit-testable.
 */
object FirebaseEnvironment {

    /**
     * The Android Emulator's alias for the host machine's `localhost`.
     * Using `localhost` from inside the Android Emulator would resolve to
     * the emulated device itself, not the host running the Firebase
     * emulators — this is the one correct value for that scenario.
     *
     * Physical devices need the host machine's real LAN IP or a secure
     * tunnel instead; that isn't hard-coded here since it's
     * developer/network-specific (see FIREBASE_SETUP.md).
     */
    const val ANDROID_EMULATOR_HOST: String = "10.0.2.2"

    const val AUTH_EMULATOR_PORT: Int = 9099
    const val FIRESTORE_EMULATOR_PORT: Int = 8080
    const val FUNCTIONS_EMULATOR_PORT: Int = 5001
    const val STORAGE_EMULATOR_PORT: Int = 9199

    /**
     * True only for debug builds ([BuildConfig.IS_EMULATOR_MODE_AVAILABLE]
     * is hard-coded `false` for release in app/build.gradle.kts, independent
     * of any local setting) **and** the local opt-in
     * (`LOCALBUZZ_USE_FIREBASE_EMULATORS` in local.properties) is set.
     * Release builds can never satisfy this — there is no runtime UI or
     * stored preference that can flip [BuildConfig.IS_EMULATOR_MODE_AVAILABLE].
     */
    val shouldUseEmulators: Boolean =
        BuildConfig.IS_EMULATOR_MODE_AVAILABLE && BuildConfig.LOCALBUZZ_USE_FIREBASE_EMULATORS_REQUESTED
}
