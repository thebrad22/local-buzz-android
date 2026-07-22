package com.localbuzz.app.core.firebase

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Release-variant implementation — see the `src/debug/` counterpart. Release
 * builds only ever see Play Integrity here; the debug provider class isn't
 * even on this variant's compile classpath (APP_SPEC.md §8).
 */
internal fun installAppCheckProviderFactory(appCheck: FirebaseAppCheck) {
    appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
}
