package com.localbuzz.app.data.repository

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.navigation.AppStartDestination
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

private class FakeAuthRepository : AuthRepository {
    val authState = MutableStateFlow<AuthState>(AuthState.Initializing)
    override fun observeAuthState(): Flow<AuthState> = authState
    override suspend fun registerWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithGoogle(googleIdToken: String) = error("not needed")
    override suspend fun sendEmailVerification() = error("not needed")
    override suspend fun reloadCurrentUser() = error("not needed")
    override suspend fun sendPasswordReset(email: String) = error("not needed")
    override suspend fun signOut() = error("not needed")
    override suspend fun deleteAccount() = error("not needed")
    override suspend fun reauthenticateWithEmail(email: String, password: String) = error("not needed")
    override suspend fun reauthenticateWithGoogle(googleIdToken: String) = error("not needed")
    override fun currentUser(): AuthUser? = null
}

private class FakeUserRepository : UserRepository {
    val accountResults = MutableStateFlow<DomainResult<UserAccount>>(DomainResult.Failure(DomainError.NotFound))
    override suspend fun getUserAccount(uid: String) = accountResults.value
    override fun observeUserAccount(uid: String): Flow<DomainResult<UserAccount>> = accountResults
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) =
        error("not needed")
    override suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Boolean?,
    ) = error("not needed")
    override suspend fun provisionUserIfMissing(displayName: String?) = error("not needed")
    override suspend fun updateLastActive(uid: String) = error("not needed")
    override suspend fun getPrivateProfile(uid: String) = error("not needed")
    override fun observePrivateProfile(uid: String): Flow<DomainResult<PrivateProfile>> = error("not needed")
    override suspend fun createPrivateProfile(uid: String) = error("not needed")
    override suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: com.localbuzz.app.domain.model.GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: com.localbuzz.app.domain.model.NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ) = error("not needed")

    override suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: com.localbuzz.app.domain.model.GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: com.localbuzz.app.domain.model.NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ) = error("not needed")
}

private fun testAuthUser(uid: String = "uid-1") = AuthUser(
    uid = uid,
    email = "person@example.com",
    isEmailVerified = true,
    displayName = "Jordan",
    photoUrl = null,
    signInMethods = setOf(SignInMethod.EMAIL),
)

private fun testAccount(
    uid: String = "uid-1",
    onboardingComplete: Boolean = true,
    accountStatus: AccountStatus = AccountStatus.ACTIVE,
) = UserAccount(
    uid = uid,
    schemaVersion = 1,
    email = "person@example.com",
    displayName = "Jordan",
    photoUrl = null,
    roles = emptySet(),
    onboardingComplete = onboardingComplete,
    accountStatus = accountStatus,
    isBusinessOwner = false,
    createdAt = null,
    updatedAt = null,
    lastActiveAt = null,
)

class AppStartStateRepositoryTest {

    @Test
    fun `starts in Loading state before initialize is called`() {
        val repository = AuthAppStartStateRepository(FakeAuthRepository(), FakeUserRepository(), FakeDispatcherProvider())
        assertThat(repository.state.value).isEqualTo(AppStartState.Loading)
    }

    @Test
    fun `signed out resolves to Authentication`() = runTest {
        val auth = FakeAuthRepository()
        val repository = AuthAppStartStateRepository(auth, FakeUserRepository(), FakeDispatcherProvider())
        repository.initialize()
        auth.authState.value = AuthState.SignedOut

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.AUTHENTICATION)
    }

    @Test
    fun `signed in unverified resolves to VerifyEmail`() = runTest {
        val auth = FakeAuthRepository()
        val repository = AuthAppStartStateRepository(auth, FakeUserRepository(), FakeDispatcherProvider())
        repository.initialize()
        auth.authState.value = AuthState.SignedInUnverified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.VERIFY_EMAIL)
    }

    @Test
    fun `verified with incomplete onboarding resolves to Onboarding`() = runTest {
        val auth = FakeAuthRepository()
        val users = FakeUserRepository()
        val repository = AuthAppStartStateRepository(auth, users, FakeDispatcherProvider())
        repository.initialize()
        users.accountResults.value = DomainResult.Success(testAccount(onboardingComplete = false))
        auth.authState.value = AuthState.SignedInVerified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.ONBOARDING)
    }

    @Test
    fun `verified with complete onboarding and active status resolves to Main`() = runTest {
        val auth = FakeAuthRepository()
        val users = FakeUserRepository()
        val repository = AuthAppStartStateRepository(auth, users, FakeDispatcherProvider())
        repository.initialize()
        users.accountResults.value = DomainResult.Success(testAccount(onboardingComplete = true))
        auth.authState.value = AuthState.SignedInVerified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.MAIN)
    }

    @Test
    fun `suspended account resolves to AccountStatus regardless of onboarding`() = runTest {
        val auth = FakeAuthRepository()
        val users = FakeUserRepository()
        val repository = AuthAppStartStateRepository(auth, users, FakeDispatcherProvider())
        repository.initialize()
        users.accountResults.value =
            DomainResult.Success(testAccount(onboardingComplete = true, accountStatus = AccountStatus.SUSPENDED))
        auth.authState.value = AuthState.SignedInVerified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.ACCOUNT_STATUS)
    }

    @Test
    fun `deletion-pending account resolves to DeletionPending`() = runTest {
        val auth = FakeAuthRepository()
        val users = FakeUserRepository()
        val repository = AuthAppStartStateRepository(auth, users, FakeDispatcherProvider())
        repository.initialize()
        users.accountResults.value = DomainResult.Success(
            testAccount(onboardingComplete = true, accountStatus = AccountStatus.DELETION_PENDING),
        )
        auth.authState.value = AuthState.SignedInVerified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.DELETION_PENDING)
    }

    @Test
    fun `missing account document conservatively resolves to Onboarding`() = runTest {
        val auth = FakeAuthRepository()
        val users = FakeUserRepository()
        val repository = AuthAppStartStateRepository(auth, users, FakeDispatcherProvider())
        repository.initialize()
        users.accountResults.value = DomainResult.Failure(DomainError.NotFound)
        auth.authState.value = AuthState.SignedInVerified(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.ONBOARDING)
    }

    @Test
    fun `Firebase Auth reporting the account disabled resolves to AccountStatus`() = runTest {
        val auth = FakeAuthRepository()
        val repository = AuthAppStartStateRepository(auth, FakeUserRepository(), FakeDispatcherProvider())
        repository.initialize()
        auth.authState.value = AuthState.Disabled(testAuthUser())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.ACCOUNT_STATUS)
    }

    @Test
    fun `auth error fails open to Authentication rather than hanging`() = runTest {
        val auth = FakeAuthRepository()
        val repository = AuthAppStartStateRepository(auth, FakeUserRepository(), FakeDispatcherProvider())
        repository.initialize()
        auth.authState.value = AuthState.Error(DomainError.Unknown())

        assertThat((repository.state.value as AppStartState.Resolved).destination)
            .isEqualTo(AppStartDestination.AUTHENTICATION)
    }

    @Test
    fun `debug override only applies when the debug menu is enabled for this build`() = runTest {
        val auth = FakeAuthRepository()
        val repository = AuthAppStartStateRepository(auth, FakeUserRepository(), FakeDispatcherProvider())
        repository.initialize()
        auth.authState.value = AuthState.SignedOut
        repository.setDebugOverride(AppStartDestination.ONBOARDING)

        val resolved = (repository.state.value as AppStartState.Resolved).destination
        val expected = if (BuildConfig.IS_DEBUG_MENU_ENABLED) {
            AppStartDestination.ONBOARDING
        } else {
            AppStartDestination.AUTHENTICATION
        }
        assertThat(resolved).isEqualTo(expected)
    }
}
