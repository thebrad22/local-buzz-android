package com.localbuzz.app.data.datasource.buzz

import com.google.firebase.auth.FirebaseAuth
import com.localbuzz.app.core.firebase.FirebaseAvailability
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

/**
 * Reads the signed-in user's ID token custom claims to answer "is this
 * account a moderator?" client-side (BUZZ.md §5) — purely for deciding
 * whether to *show* moderator affordances; the moderator action itself is
 * still authorized server-side by `firestore.rules`'s `isModerator()`, not
 * by this check. Nothing in this repo grants the `moderator` claim yet
 * (SECURITY.md §9) — this reads a real token, it just won't be `true` for
 * any account in this environment until an admin sets it via the Admin SDK
 * or Firebase Console.
 */
class BuzzModeratorStatusDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firebaseAuthLazy: Lazy<FirebaseAuth>,
) {
    suspend fun isModerator(forceRefresh: Boolean = false): Boolean {
        if (!firebaseAvailability.isConfigured) return false
        val user = firebaseAuthLazy.get().currentUser ?: return false
        return runCatching {
            user.getIdToken(forceRefresh).await().claims["moderator"] as? Boolean ?: false
        }.getOrDefault(false)
    }
}
