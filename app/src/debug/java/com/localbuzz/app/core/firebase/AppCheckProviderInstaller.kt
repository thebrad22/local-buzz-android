package com.localbuzz.app.core.firebase

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug-variant implementation. `firebase-appcheck-debug` is only a
 * `debugImplementation` dependency (app/build.gradle.kts) — this file lives
 * in `src/debug/` specifically so the debug provider class is never even on
 * the release compile classpath, let alone shipped in a release build
 * (APP_SPEC.md §8: debug bypasses must never function in release).
 */
internal fun installAppCheckProviderFactory(appCheck: FirebaseAppCheck) {
    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
}
