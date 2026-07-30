package com.localbuzz.app.feature.admin.component

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.feature.admin.FakeAdminRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Covers the required "no claims denied / moderator limited access / admin
 * access" test cases from `ADMIN_OPERATIONS.md`'s test list for the client-
 * side UI-visibility gate — this only tests [AdminAccessViewModel]'s own
 * state machine (which is deliberately re-checked, not cached, per its doc
 * comment), not the server-side enforcement that's the real security
 * boundary. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminAccessViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `starts in the checking state before checkAccess resolves`() {
        val repo = FakeAdminRepository()
        val viewModel = AdminAccessViewModel(repo)

        assertThat(viewModel.uiState.value.isChecking).isTrue()
        assertThat(viewModel.uiState.value.isAdmin).isFalse()
        assertThat(viewModel.uiState.value.isModerator).isFalse()
    }

    @Test
    fun `a caller with no admin or moderator claim is denied both gates`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { isAdmin = false; isModerator = false }
        val viewModel = AdminAccessViewModel(repo)

        viewModel.checkAccess()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isChecking).isFalse()
        assertThat(viewModel.uiState.value.isAdmin).isFalse()
        assertThat(viewModel.uiState.value.isModerator).isFalse()
    }

    @Test
    fun `a moderator-only caller passes the moderator gate but not the admin-only gate`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { isAdmin = false; isModerator = true }
        val viewModel = AdminAccessViewModel(repo)

        viewModel.checkAccess()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isAdmin).isFalse()
        assertThat(viewModel.uiState.value.isModerator).isTrue()
    }

    @Test
    fun `an admin caller passes both the admin-only and moderator-or-admin gates`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { isAdmin = true; isModerator = false }
        val viewModel = AdminAccessViewModel(repo)

        viewModel.checkAccess()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isAdmin).isTrue()
        // An admin is implicitly a moderator too, even if the backend claim
        // itself only ever sets `admin` — mirrors `services/admin/roleChecks.ts`'s
        // `actorRolesFromClaims` (`isModerator = isAdmin || claims?.moderator`).
        assertThat(viewModel.uiState.value.isModerator).isTrue()
    }

    @Test
    fun `checkAccess forces a token refresh for the admin check so a revoked claim is observed immediately`() = runTest(dispatcher.scheduler) {
        var lastAdminForceRefresh: Boolean? = null
        val repo = object : FakeAdminRepository() {
            override suspend fun isCurrentUserAdmin(forceRefresh: Boolean): Boolean {
                lastAdminForceRefresh = forceRefresh
                return super.isCurrentUserAdmin(forceRefresh)
            }
        }
        val viewModel = AdminAccessViewModel(repo)

        viewModel.checkAccess()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(lastAdminForceRefresh).isTrue()
    }
}
