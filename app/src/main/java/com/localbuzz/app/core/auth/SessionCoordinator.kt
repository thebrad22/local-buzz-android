package com.localbuzz.app.core.auth

import com.localbuzz.app.data.local.OnboardingDraftStore
import com.localbuzz.app.domain.repository.AuthRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single place sign-out logic lives — every "Sign out" action in the
 * app (Account screen, Verify Email's "Change account", Account Status
 * screen) calls this rather than `AuthRepository.signOut()` directly, so
 * the full cleanup sequence (Firebase sign-out, clearing the onboarding
 * draft) never drifts out of sync between call sites. Navigation reset
 * itself is the caller's job (each call site follows this with
 * `navController.navigateToSplashAndResolve()`), since this class has no
 * NavController to reset.
 */
@Singleton
class SessionCoordinator @Inject constructor(
    private val authRepository: AuthRepository,
    private val onboardingDraftStore: OnboardingDraftStore,
) {
    suspend fun signOut() {
        val uid = authRepository.currentUser()?.uid
        authRepository.signOut()
        if (uid != null) {
            onboardingDraftStore.clear(uid)
        }
    }
}
