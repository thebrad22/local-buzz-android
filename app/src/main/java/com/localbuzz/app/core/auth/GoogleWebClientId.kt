package com.localbuzz.app.core.auth

import android.content.Context
import com.localbuzz.app.BuildConfig

/**
 * Resolves the google-services-Gradle-plugin-generated
 * `R.string.default_web_client_id` resource **by name at runtime**, never
 * via a compile-time `R.string.default_web_client_id` reference.
 *
 * That resource is only generated when `google-services.json` exists
 * (`app/build.gradle.kts` only applies the Google Services plugin
 * conditionally — see `firebaseConfigured` there). A hard compile-time
 * reference to it would break this project's established invariant that the
 * app compiles and runs with no `google-services.json` present at all
 * (FirebaseAvailability.kt's own doc comment). Looking it up by name mirrors
 * that same "Firebase might not be configured" tolerance applied to Google
 * Sign-In specifically — see AUTH_SETUP.md. Lint's `DiscouragedApi` warning
 * on `getIdentifier` is expected and suppressed here — resolving by name is
 * the whole point (there is no `R.string` reference to use instead when the
 * resource may not exist at all).
 */
@Suppress("DiscouragedApi")
fun resolveGoogleWebClientId(context: Context): String? {
    if (!BuildConfig.FIREBASE_CONFIGURED) return null
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName,
    )
    if (resId == 0) return null
    return context.getString(resId)
}
