package com.localbuzz.app.core.billing.revenuecat

import android.content.Context
import com.localbuzz.app.core.billing.revenuecat.di.RevenueCatPublicApiKey
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.repository.AuthRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps RevenueCat's App User ID in lockstep with Firebase Auth so
 * entitlement state never leaks between users: configures on first sign-in,
 * `logIn`s on account switch, `logOut`s on sign-out. Firebase UID is always
 * the App User ID — email is never used as identity (APP_SPEC.md §7).
 *
 * This app has no anonymous-Firebase-Auth mode (see AUTH_SETUP.md — only
 * email/password and Google Sign-In), so the "anonymous-to-identified
 * migration" case from the chunk spec does not apply; every sign-in already
 * carries a stable, permanent Firebase UID.
 */
@Singleton
class RevenueCatIdentityCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: RevenueCatClient,
    private val authRepository: AuthRepository,
    @RevenueCatPublicApiKey private val publicApiKey: String,
    dispatcherProvider: DispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.io)
    private var currentUid: String? = null

    @Volatile
    private var started = false

    /**
     * Idempotent; safe to call from multiple entry points. Hilt builds
     * singletons lazily on first injection, and nothing in this chunk's
     * owned files runs early enough at process start to guarantee that
     * happens before the first paywall/gate check — [RevenueCatEntitlementRepository]
     * calls this from its own `init` as a best-effort trigger, but a root
     * `Application.onCreate()` (or Hilt `@AndroidEntryPoint` early hook,
     * outside this chunk's ownership) calling it explicitly is the more
     * reliable fix — see `feature/subscription/INTEGRATION_REQUIREMENTS.md`.
     */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            authRepository.observeAuthState()
                .distinctUntilChangedBy { it.uidOrNull() }
                .collect { state -> onAuthStateChanged(state) }
        }
    }

    private suspend fun onAuthStateChanged(state: AuthState) {
        if (publicApiKey.isBlank()) return // Surfaced as NotConfigured by the repository, not this coordinator's job.

        val uid = state.uidOrNull()
        when {
            uid == null -> {
                if (client.isConfigured && currentUid != null) {
                    client.logOut()
                }
                currentUid = null
            }
            !client.isConfigured -> {
                client.configure(context, publicApiKey, uid)
                currentUid = uid
            }
            uid != currentUid -> {
                // A different Firebase user signed in without an intervening
                // sign-out (account switch) — logIn swaps RevenueCat's whole
                // customer identity so no Pro state leaks across accounts.
                client.logIn(uid)
                currentUid = uid
            }
        }
    }

    private fun AuthState.uidOrNull(): String? = when (this) {
        is AuthState.SignedInUnverified -> user.uid
        is AuthState.SignedInVerified -> user.uid
        else -> null
    }
}
