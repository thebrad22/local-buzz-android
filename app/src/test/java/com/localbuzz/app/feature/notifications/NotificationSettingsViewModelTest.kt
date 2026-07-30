package com.localbuzz.app.feature.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.notifications.NotificationPermissionState
import com.localbuzz.app.data.datasource.notifications.NotificationPreferencesDataSource
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class SettingsFakeAuthRepository(private val user: AuthUser?) : AuthRepository {
    override fun observeAuthState() = error("not needed")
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
    override fun currentUser(): AuthUser? = user
}

private class FakeNotificationPreferencesDataSource(initial: NotificationPreferences = NotificationPreferences()) : NotificationPreferencesDataSource {
    var current: NotificationPreferences = initial
    var shouldFailObserve: Boolean = false
    var updateResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val updateCalls = mutableListOf<NotificationPreferences>()

    override fun observePreferences(uid: String): Flow<DomainResult<NotificationPreferences>> =
        flowOf(if (shouldFailObserve) DomainResult.Failure(DomainError.Network) else DomainResult.Success(current))

    override suspend fun updatePreferences(uid: String, preferences: NotificationPreferences): DomainResult<Unit> {
        updateCalls += preferences
        if (updateResult is DomainResult.Success) current = preferences
        return updateResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val authUser = AuthUser(uid = "user-1", email = null, isEmailVerified = true, displayName = null, photoUrl = null, signInMethods = emptySet<SignInMethod>())

    private fun buildViewModel(
        dataSource: FakeNotificationPreferencesDataSource = FakeNotificationPreferencesDataSource(),
        uid: String? = "user-1",
    ) = NotificationSettingsViewModel(dataSource, SettingsFakeAuthRepository(if (uid != null) authUser else null))

    @Test
    fun `loads preferences successfully`() = runTest(dispatcher.scheduler) {
        val dataSource = FakeNotificationPreferencesDataSource(NotificationPreferences(marketing = true))
        val viewModel = buildViewModel(dataSource)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.preferences.marketing).isTrue()
    }

    @Test
    fun `a load failure surfaces an error message`() = runTest(dispatcher.scheduler) {
        val dataSource = FakeNotificationPreferencesDataSource().apply { shouldFailObserve = true }
        val viewModel = buildViewModel(dataSource)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    @Test
    fun `signed-out state shows a sign-in prompt without touching the data source`() = runTest(dispatcher.scheduler) {
        val dataSource = FakeNotificationPreferencesDataSource()
        val viewModel = buildViewModel(dataSource, uid = null)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(dataSource.updateCalls).isEmpty()
    }

    @Test
    fun `toggling a preference updates optimistically and persists`() = runTest(dispatcher.scheduler) {
        val dataSource = FakeNotificationPreferencesDataSource(NotificationPreferences(marketing = false))
        val viewModel = buildViewModel(dataSource)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationSettingsUiAction.TogglePreference { it.copy(marketing = true) })
        assertThat(viewModel.uiState.value.preferences.marketing).isTrue()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(dataSource.updateCalls).hasSize(1)
        assertThat(dataSource.updateCalls.first().marketing).isTrue()
    }

    @Test
    fun `a failed toggle rolls back to the previous value and shows a transient message`() = runTest(dispatcher.scheduler) {
        val dataSource = FakeNotificationPreferencesDataSource(NotificationPreferences(marketing = false)).apply {
            updateResult = DomainResult.Failure(DomainError.Network)
        }
        val viewModel = buildViewModel(dataSource)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationSettingsUiAction.TogglePreference { it.copy(marketing = true) })
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.preferences.marketing).isFalse()
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `PermissionStateChanged updates the reflected permission state`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationSettingsUiAction.PermissionStateChanged(NotificationPermissionState.GRANTED))

        assertThat(viewModel.uiState.value.permissionState).isEqualTo(NotificationPermissionState.GRANTED)
    }
}
