package com.localbuzz.app.data.datasource.admin

import com.google.firebase.auth.FirebaseAuth
import com.localbuzz.app.core.firebase.FirebaseAvailability
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

/**
 * Reads the signed-in user's ID token custom claims to answer "is this
 * account an admin/moderator?" client-side — purely for deciding whether
 * to *show* admin affordances (the admin section's own gate). The actual
 * mutating action is still authorized server-side: `firestore.rules`'
 * `isAdmin()`/`isModerator()` for direct writes, or the `admin`/`moderator`
 * claim check inside each `functions/src/functions/admin/` callable — never
 * this check. Mirrors `data/datasource/buzz/BuzzModeratorStatusDataSource.kt`'s
 * exact shape/claim-key convention rather than introducing a new one.
 *
 * [forceRefresh] must be passed `true` right after
 * `scripts/admin/assign-admin.ts` grants a claim to the *currently signed
 * in* account (or after a Firebase Console change) — an already-cached ID
 * token won't reflect a brand new claim otherwise (that script's own doc
 * comment repeats this same reminder).
 */
class AdminClaimsDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firebaseAuthLazy: Lazy<FirebaseAuth>,
) {
    suspend fun isAdmin(forceRefresh: Boolean = false): Boolean = claim("admin", forceRefresh)

    suspend fun isModerator(forceRefresh: Boolean = false): Boolean =
        claim("admin", forceRefresh) || claim("moderator", forceRefresh)

    private suspend fun claim(key: String, forceRefresh: Boolean): Boolean {
        if (!firebaseAvailability.isConfigured) return false
        val user = firebaseAuthLazy.get().currentUser ?: return false
        return runCatching {
            user.getIdToken(forceRefresh).await().claims[key] as? Boolean ?: false
        }.getOrDefault(false)
    }
}
