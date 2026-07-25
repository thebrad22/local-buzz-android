package com.localbuzz.app.feature.buzz.thread

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.model.BuzzModerationCheckResult
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric-backed (matching `FirebaseAvailabilityTest`'s precedent,
 * `@Config(sdk = [34])` for the same Robolectric-lag reason documented
 * there) — plain-JVM `SavedStateHandle(mapOf(...))` doesn't correctly
 * back `toRoute<BuzzRoutes.Thread>()` (confirmed while writing this test:
 * both fields decoded to `null` under the no-op Android stub jar despite
 * their non-nullable `String` type). Robolectric's real `Bundle`
 * implementation fixes it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BuzzThreadViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun message(id: String, authorUid: String = "me", text: String? = "hi") = BuzzMessage(
        id = id, channelId = "chan-1", schemaVersion = 1, authorUid = authorUid, text = text,
        imageUrl = null, replyToMessageId = null, reactionCounts = emptyMap(),
        moderationStatus = ModerationStatus.APPROVED, moderationLabels = emptyList(),
        createdAt = Instant.EPOCH, editedAt = null, deletedAt = null,
    )

    private class FakeAuthRepository : AuthRepository {
        override fun observeAuthState(): Flow<AuthState> = error("not needed")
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
        override fun currentUser(): AuthUser = AuthUser("me", null, true, null, null, emptySet())
    }

    private class FakeBuzzRepository(
        private val root: DomainResult<BuzzMessage>,
        private val replies: DomainResult<List<BuzzMessage>>,
    ) : BuzzRepository {
        var sendResult: DomainResult<String> = DomainResult.Success("reply-1")
        var lastReplyToMessageId: String? = null
        override suspend fun getChannel(channelId: String) = error("not needed")
        override suspend fun findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not needed")
        override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<BuzzMessagePage>> = error("not needed")
        override suspend fun getOlderMessages(channelId: String, beforeCreatedAt: Instant, limit: Int) = error("not needed")
        override suspend fun getReplies(channelId: String, rootMessageId: String) = replies
        override suspend fun getMessage(channelId: String, messageId: String) = root
        override suspend fun sendMessage(channelId: String, authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?): DomainResult<String> {
            lastReplyToMessageId = replyToMessageId
            return sendResult
        }
        override suspend fun sendMessageWithOptionalImage(channelId: String, authorUid: String, text: String?, localImageUri: android.net.Uri?, replyToMessageId: String?, onUploadProgress: (Float) -> Unit) = error("not needed")
        override suspend fun editMessage(channelId: String, messageId: String, text: String) = error("not needed")
        override suspend fun softDeleteMessage(channelId: String, messageId: String) = error("not needed")
        override fun observeReactions(channelId: String, messageId: String): Flow<DomainResult<List<BuzzReaction>>> = error("not needed")
        override suspend fun setReaction(channelId: String, messageId: String, uid: String, emoji: BuzzReactionEmoji) = error("not needed")
        override suspend fun removeReaction(channelId: String, messageId: String, uid: String) = error("not needed")
        override suspend fun requestModerationCheck(channelId: String, messageId: String): DomainResult<BuzzModerationCheckResult> = error("not needed")
        override suspend fun setModerationStatus(channelId: String, messageId: String, status: ModerationStatus) = error("not needed")
        override suspend fun addModerationLabel(channelId: String, messageId: String, label: String) = error("not needed")
    }

    // Matches the exact `SavedStateHandle(mapOf(...))` convention already used by
    // `EventDetailViewModelTest`'s `toRoute<EventDetailRoute>()`-backed ViewModel — this project's
    // established (if imperfect) way to construct a typed-route SavedStateHandle in a plain JVM
    // unit test. `androidx.navigation`'s route decoding needs real `Bundle` behavior that the
    // no-op Android stub jar (`unitTests.returnDefaultValues = true`) doesn't fully provide, so
    // `toRoute()`'s decoded field values are not reliably assertable here — see the note on the
    // "sending a reply" test below and `feature/buzz/FEATURE_STATUS.md`'s known limitations.
    private fun handle() = SavedStateHandle(mapOf("channelId" to "chan-1", "messageId" to "root-msg"))

    @Test
    fun `loads the root message and its replies, oldest first`() = runTest {
        val repository = FakeBuzzRepository(
            root = DomainResult.Success(message("root-msg")),
            replies = DomainResult.Success(listOf(message("reply-1"), message("reply-2"))),
        )
        val viewModel = BuzzThreadViewModel(handle(), repository, FakeAuthRepository())
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.rootMessage?.id).isEqualTo("root-msg")
        assertThat(state.replies.map { it.id }).containsExactly("reply-1", "reply-2")
    }

    @Test
    fun `a load failure surfaces an error instead of an empty silent screen`() = runTest {
        val repository = FakeBuzzRepository(
            root = DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.NotFound),
            replies = DomainResult.Success(emptyList()),
        )
        val viewModel = BuzzThreadViewModel(handle(), repository, FakeAuthRepository())
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    @Test
    fun `sending a reply targets the thread's root message id and reloads`() = runTest {
        val repository = FakeBuzzRepository(
            root = DomainResult.Success(message("root-msg")),
            replies = DomainResult.Success(emptyList()),
        )
        val viewModel = BuzzThreadViewModel(handle(), repository, FakeAuthRepository())
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReplyTextChanged("a reply")
        viewModel.sendReply()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(repository.lastReplyToMessageId).isEqualTo("root-msg")
        assertThat(viewModel.uiState.value.replyText).isEmpty()
        assertThat(viewModel.uiState.value.isSending).isFalse()
    }

    @Test
    fun `a blank reply cannot be sent`() = runTest {
        val repository = FakeBuzzRepository(
            root = DomainResult.Success(message("root-msg")),
            replies = DomainResult.Success(emptyList()),
        )
        val viewModel = BuzzThreadViewModel(handle(), repository, FakeAuthRepository())
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReplyTextChanged("   ")
        assertThat(viewModel.uiState.value.canSend).isFalse()
    }
}
