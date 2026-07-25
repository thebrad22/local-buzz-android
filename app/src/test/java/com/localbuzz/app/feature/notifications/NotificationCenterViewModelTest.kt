package com.localbuzz.app.feature.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.NotificationRepository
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
import java.time.Instant

private fun testNotification(id: String, readAt: Instant? = null, createdAt: Instant = Instant.parse("2026-07-24T18:00:00Z")) =
    AppNotification(
        id = id, uid = "user-1", schemaVersion = 1, type = "event_reminder", title = "Title $id",
        body = "Body $id", imageUrl = null, deepLink = null, data = mapOf("eventId" to "event-$id"),
        readAt = readAt, createdAt = createdAt, expiresAt = null,
    )

private class FakeAuthRepository(private val user: AuthUser?) : AuthRepository {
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

private class FakeNotificationRepository : NotificationRepository {
    var backingList: List<AppNotification> = emptyList()
    var shouldFail: Boolean = false
    val markReadCalls = mutableListOf<String>()
    var markReadResult: DomainResult<Unit> = DomainResult.Success(Unit)

    override fun observeNotifications(uid: String, limit: Int): Flow<DomainResult<List<AppNotification>>> =
        flowOf(if (shouldFail) DomainResult.Failure(DomainError.Network) else DomainResult.Success(backingList.take(limit)))

    override suspend fun markNotificationRead(uid: String, notificationId: String): DomainResult<Unit> {
        markReadCalls += notificationId
        return markReadResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationCenterViewModelTest {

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

    private fun buildViewModel(repository: FakeNotificationRepository, uid: String? = "user-1") =
        NotificationCenterViewModel(repository, FakeAuthRepository(if (uid != null) authUser else null))

    @Test
    fun `loads notifications successfully`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply { backingList = listOf(testNotification("1"), testNotification("2")) }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.entries).hasSize(2)
    }

    @Test
    fun `empty backing list resolves to an empty, non-loading state`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository()
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.entries).isEmpty()
    }

    @Test
    fun `a repository failure surfaces an error message`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply { shouldFail = true }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    @Test
    fun `signed-out state shows a sign-in prompt without calling the repository`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository()
        val viewModel = buildViewModel(repository, uid = null)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(repository.markReadCalls).isEmpty()
    }

    @Test
    fun `MarkRead calls the repository and flips the entry to read optimistically`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply { backingList = listOf(testNotification("1")) }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationCenterUiAction.MarkRead("1"))
        assertThat(viewModel.uiState.value.entries.first { it.notification.id == "1" }.isRead).isTrue()
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(repository.markReadCalls).contains("1")
    }

    @Test
    fun `MarkUnread never calls the repository (client-side-only override)`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply {
            backingList = listOf(testNotification("1", readAt = Instant.parse("2026-07-24T10:00:00Z")))
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.entries.first().isRead).isTrue()

        viewModel.onAction(NotificationCenterUiAction.MarkUnread("1"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.entries.first().isRead).isFalse()
        assertThat(repository.markReadCalls).isEmpty()
    }

    @Test
    fun `Dismiss removes the entry from the visible list without calling the repository`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply { backingList = listOf(testNotification("1"), testNotification("2")) }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationCenterUiAction.Dismiss("1"))

        assertThat(viewModel.uiState.value.entries.map { it.notification.id }).containsExactly("2")
    }

    @Test
    fun `MarkAllRead marks every currently-unread entry read`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply {
            backingList = listOf(testNotification("1"), testNotification("2"), testNotification("3", readAt = Instant.now()))
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(NotificationCenterUiAction.MarkAllRead)
        assertThat(viewModel.uiState.value.entries.all { it.isRead }).isTrue()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repository.markReadCalls).containsExactly("1", "2")
    }

    @Test
    fun `LoadMore bumps the limit and resolves canLoadMore based on the new fetch size`() = runTest(dispatcher.scheduler) {
        val repository = FakeNotificationRepository().apply {
            backingList = (1..25).map { testNotification(it.toString()) }
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        // Initial limit is 20 and the backing list has 25 -> more available.
        assertThat(viewModel.uiState.value.entries).hasSize(20)
        assertThat(viewModel.uiState.value.canLoadMore).isTrue()

        viewModel.onAction(NotificationCenterUiAction.LoadMore)
        dispatcher.scheduler.advanceUntilIdle()

        // New limit is 40, but only 25 exist -> no more available.
        assertThat(viewModel.uiState.value.entries).hasSize(25)
        assertThat(viewModel.uiState.value.canLoadMore).isFalse()
    }
}
