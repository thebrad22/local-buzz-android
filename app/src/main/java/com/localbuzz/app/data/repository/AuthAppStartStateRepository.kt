package com.localbuzz.app.data.repository

import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.navigation.AppStartDestination
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.UserRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The real, Firebase-driven replacement for Chunk 1's
 * `DefaultAppStartStateRepository`. Composes [AuthRepository.observeAuthState]
 * with [UserRepository.observeUserAccount] (only while signed in and
 * verified) into one [AppStartDestination] — see that sealed enum's doc
 * comment for the full routing table.
 *
 * Every top-level transition in this app — cold start, sign-in success,
 * registration success, "I Have Verified" confirmation, onboarding
 * completion, sign-out — routes by navigating back to `SplashRoute` and
 * letting *this* resolution run again, rather than each screen re-deriving
 * "where do I go next" itself. That keeps the routing table in exactly one
 * place and makes "no navigation loops" trivial to reason about: Splash is
 * the only screen that ever chooses among these destinations.
 *
 * Because [AuthRepository.observeAuthState] and
 * [UserRepository.observeUserAccount] are both live Flows, an account that
 * gets suspended/disabled by an admin while the app is already sitting on
 * Splash-resolved content will re-resolve on the next emission — but since
 * nothing currently re-collects this repository's [state] outside of a
 * live Splash screen, this only actually re-routes the *next* time the user
 * revisits Splash (e.g. after backgrounding/resuming the app), not
 * instantly mid-session on some other screen. Documented as a deliberate,
 * proportionate scope boundary for this chunk rather than building a
 * continuously-active global router — see PROJECT_STATE.md.
 */
@Singleton
class AuthAppStartStateRepository @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    dispatcherProvider: DispatcherProvider,
) : AppStartStateRepository {

    // Injected (not hard-coded to Dispatchers.Default) so tests can supply
    // Dispatchers.Unconfined and observe resolution deterministically —
    // see AppStartStateRepositoryTest.
    private val repositoryScope = CoroutineScope(SupervisorJob() + dispatcherProvider.default)
    private val _state = MutableStateFlow<AppStartState>(AppStartState.Loading)
    override val state: StateFlow<AppStartState> = _state.asStateFlow()

    @Volatile
    private var debugOverride: AppStartDestination? = null

    @Volatile
    private var lastRealResolution: AppStartState = AppStartState.Loading

    @Volatile
    private var started = false

    override suspend fun initialize() {
        if (started) return
        started = true
        repositoryScope.launch {
            resolveFromAuthState().collect { resolved ->
                lastRealResolution = resolved
                emitCurrent()
            }
        }
    }

    override fun setDebugOverride(destination: AppStartDestination?) {
        if (!BuildConfig.IS_DEBUG_MENU_ENABLED) return
        debugOverride = destination
        emitCurrent()
    }

    private fun emitCurrent() {
        _state.value = debugOverride?.let { AppStartState.Resolved(it) } ?: lastRealResolution
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun resolveFromAuthState(): Flow<AppStartState> =
        authRepository.observeAuthState().flatMapLatest { authState ->
            when (authState) {
                AuthState.Initializing -> flowOf(AppStartState.Loading)
                AuthState.SignedOut -> flowOf(AppStartState.Resolved(AppStartDestination.AUTHENTICATION))
                is AuthState.SignedInUnverified -> flowOf(AppStartState.Resolved(AppStartDestination.VERIFY_EMAIL))
                is AuthState.SignedInVerified ->
                    userRepository.observeUserAccount(authState.user.uid).map { it.toAppStartState() }
                is AuthState.Disabled -> flowOf(AppStartState.Resolved(AppStartDestination.ACCOUNT_STATUS))
                // Fail open to the Authentication graph rather than hang on
                // Loading forever — the user can always retry sign-in, and
                // an indefinite spinner is worse than a safe default.
                is AuthState.Error -> flowOf(AppStartState.Resolved(AppStartDestination.AUTHENTICATION))
            }
        }

    private fun DomainResult<UserAccount>.toAppStartState(): AppStartState = when (this) {
        is DomainResult.Success -> AppStartState.Resolved(value.resolveDestination())
        // The account doc may not exist yet for a brief window right after
        // registration, before provisionUserProfile's callable completes —
        // Onboarding is the safe default either way (a real account with
        // onboardingComplete=true never routes here again once the doc
        // exists and is read successfully).
        is DomainResult.Failure -> AppStartState.Resolved(AppStartDestination.ONBOARDING)
    }

    private fun UserAccount.resolveDestination(): AppStartDestination = when (accountStatus) {
        AccountStatus.SUSPENDED, AccountStatus.DISABLED -> AppStartDestination.ACCOUNT_STATUS
        AccountStatus.DELETION_PENDING -> AppStartDestination.DELETION_PENDING
        AccountStatus.DELETED, AccountStatus.UNKNOWN, AccountStatus.ACTIVE ->
            if (onboardingComplete) AppStartDestination.MAIN else AppStartDestination.ONBOARDING
    }
}
