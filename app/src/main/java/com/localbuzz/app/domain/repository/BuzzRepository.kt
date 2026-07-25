package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.model.BuzzModerationCheckResult
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface BuzzRepository {
    suspend fun getChannel(channelId: String): DomainResult<BuzzChannel>

    /**
     * Nearest channel(s) to [centerLatitude]/[centerLongitude] within
     * [radiusMiles], nearest-first — backs channel *resolution*, not
     * creation (BuzzChannel has no client create path). Empty on no match,
     * never a fabricated channel.
     */
    suspend fun findNearestChannels(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int = 5,
    ): DomainResult<List<BuzzChannel>>

    /**
     * Newest-last, real-time — see APP_SPEC.md §4.3. [BuzzMessagePage.isFromCache]
     * is Firestore's own cache-vs-server signal, backing the offline/
     * reconnecting banner (BUZZ.md §7) — never a separately-tracked
     * connectivity flag.
     */
    fun observeMessages(channelId: String, limit: Int = 50): Flow<DomainResult<BuzzMessagePage>>

    /**
     * One-shot, older-than-[beforeCreatedAt] page — deliberately not part
     * of the real-time listener (BUZZ.md §7, matching Home's bounded
     * re-slicing pattern rather than a live-paginated listener).
     */
    suspend fun getOlderMessages(channelId: String, beforeCreatedAt: Instant, limit: Int = 50): DomainResult<List<BuzzMessage>>

    /** One-shot — a reply thread is its own screen (`BuzzRoutes.Thread`), not part of the live tail listener. */
    suspend fun getReplies(channelId: String, rootMessageId: String): DomainResult<List<BuzzMessage>>

    /** Single-document fetch for a thread's root message, which may have already scrolled out of the live tail. */
    suspend fun getMessage(channelId: String, messageId: String): DomainResult<BuzzMessage>

    suspend fun sendMessage(
        channelId: String,
        authorUid: String,
        text: String?,
        imageUrl: String?,
        replyToMessageId: String?,
    ): DomainResult<String>

    /**
     * Composer-facing send: uploads [localImageUri] (an on-device Photo
     * Picker URI, if any) to `buzz/{channelId}/{uid}/{messageId}/{fileName}`
     * (BUZZ.md §8) *before* creating the message doc, using the same
     * client-generated Firestore document ID for both — so the image's
     * Storage path always matches its message's real ID, with no separate
     * "reserve an ID" step. If the upload fails, no message doc is created.
     */
    suspend fun sendMessageWithOptionalImage(
        channelId: String,
        authorUid: String,
        text: String?,
        localImageUri: android.net.Uri?,
        replyToMessageId: String?,
        onUploadProgress: (Float) -> Unit = {},
    ): DomainResult<String>

    suspend fun editMessage(channelId: String, messageId: String, text: String): DomainResult<Unit>
    suspend fun softDeleteMessage(channelId: String, messageId: String): DomainResult<Unit>

    /** Real-time — BUZZ.md §2. Counts are always derived from these live documents, never a stored field. */
    fun observeReactions(channelId: String, messageId: String): Flow<DomainResult<List<BuzzReaction>>>

    /** Upsert — overwrites the caller's previous reaction on this message, if any (doc ID == uid). */
    suspend fun setReaction(channelId: String, messageId: String, uid: String, emoji: BuzzReactionEmoji): DomainResult<Unit>
    suspend fun removeReaction(channelId: String, messageId: String, uid: String): DomainResult<Unit>

    /**
     * Calls the `moderateBuzzMessage` callable (BUZZ.md §4). Expected to
     * fail with [com.localbuzz.app.domain.error.DomainError.BackendUnavailable]
     * in this environment (Spark plan, function not exported from
     * `functions/src/index.ts` yet — see INTEGRATION_REQUIREMENTS.md) —
     * every call site must treat that as non-fatal.
     */
    suspend fun requestModerationCheck(channelId: String, messageId: String): DomainResult<BuzzModerationCheckResult>

    /** Moderator-only per `firestore.rules`'s `isModerator()` gate — enforced server-side, not just by hiding the UI action. */
    suspend fun setModerationStatus(channelId: String, messageId: String, status: ModerationStatus): DomainResult<Unit>

    /** Additive `moderationLabels` tag, e.g. "escalated"/"suspend_recommended" (BUZZ.md §5) — never a status change by itself. */
    suspend fun addModerationLabel(channelId: String, messageId: String, label: String): DomainResult<Unit>
}
