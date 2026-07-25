package com.localbuzz.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.data.dto.BuzzChannelDto
import com.localbuzz.app.data.dto.BuzzMessageDto
import com.localbuzz.app.data.mapper.buzzMessageCreateMap
import com.localbuzz.app.data.mapper.buzzMessageEditMap
import com.localbuzz.app.data.mapper.buzzMessageSoftDeleteMap
import com.localbuzz.app.data.mapper.buzzReactionCreateMap
import com.localbuzz.app.data.mapper.toBuzzReactionOrNull
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.model.BuzzModerationCheckResult
import com.localbuzz.app.domain.model.BuzzReaction
import com.localbuzz.app.domain.model.BuzzReactionEmoji
import com.localbuzz.app.domain.model.ModerationStatus
import com.localbuzz.app.domain.repository.BuzzRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BuzzRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val storageLazy: Lazy<FirebaseStorage>,
    private val dispatcherProvider: DispatcherProvider,
) : BuzzRepository {

    override suspend fun getChannel(channelId: String): DomainResult<BuzzChannel> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.buzzChannelDoc(channelId)).get().await()
            snapshot.toObject(BuzzChannelDto::class.java)!!.toDomain()
        }

    override suspend fun findNearestChannels(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<List<BuzzChannel>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.BUZZ_CHANNELS)
        val applyFilters: (Query) -> Query = { query -> query.whereEqualTo("status", "active") }
        // BuzzChannelDto's GeoPoint field is named `center`, not GeoQueryExecutor's `geo` default.
        val page = GeoQueryExecutor.queryWithinRadius(
            collection, applyFilters, centerLatitude, centerLongitude, radiusMiles, limit, geoFieldName = "center",
        )
        page.matches
            .sortedBy { it.distanceMiles }
            .mapNotNull { it.document.toObject(BuzzChannelDto::class.java)?.toDomain() }
    }

    override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<BuzzMessagePage>> =
        firestoreObserve(firebaseAvailability) {
            messagesCollection(channelId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .snapshotFlow()
                .map { snapshot ->
                    val messages = snapshot.documents
                        .mapNotNull { it.toObject(BuzzMessageDto::class.java)?.toDomain(channelId) }
                        .reversed() // oldest-first for display, per APP_SPEC.md §4.3
                    BuzzMessagePage(messages, snapshot.metadata.isFromCache)
                }
        }

    override suspend fun getOlderMessages(
        channelId: String,
        beforeCreatedAt: Instant,
        limit: Int,
    ): DomainResult<List<BuzzMessage>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val snapshot = messagesCollection(channelId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .startAfter(Date.from(beforeCreatedAt))
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents
            .mapNotNull { it.toObject(BuzzMessageDto::class.java)?.toDomain(channelId) }
            .reversed() // oldest-first, consistent with observeMessages
    }

    override suspend fun getReplies(channelId: String, rootMessageId: String): DomainResult<List<BuzzMessage>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = messagesCollection(channelId).whereEqualTo("replyToMessageId", rootMessageId).get().await()
            snapshot.documents
                .mapNotNull { it.toObject(BuzzMessageDto::class.java)?.toDomain(channelId) }
                .sortedBy { it.createdAt }
        }

    override suspend fun getMessage(channelId: String, messageId: String): DomainResult<BuzzMessage> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.buzzMessageDoc(channelId, messageId)).get().await()
            snapshot.toObject(BuzzMessageDto::class.java)!!.toDomain(channelId)
        }

    override suspend fun sendMessage(
        channelId: String,
        authorUid: String,
        text: String?,
        imageUrl: String?,
        replyToMessageId: String?,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = buzzMessageCreateMap(authorUid, text, imageUrl, replyToMessageId)
        val reference = messagesCollection(channelId).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun sendMessageWithOptionalImage(
        channelId: String,
        authorUid: String,
        text: String?,
        localImageUri: Uri?,
        replyToMessageId: String?,
        onUploadProgress: (Float) -> Unit,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val reference = messagesCollection(channelId).document()
        val imageUrl = localImageUri?.let { uri ->
            val compressed = compressImage(uri)
            val fileName = "${reference.id}.jpg"
            val storageRef = storageLazy.get().reference.child("buzz/$channelId/$authorUid/${reference.id}/$fileName")
            val uploadTask = storageRef.putBytes(compressed)
            uploadTask.addOnProgressListener { snapshot ->
                if (snapshot.totalByteCount > 0) onUploadProgress(snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount)
            }
            uploadTask.await()
            storageRef.downloadUrl.await().toString()
        }
        reference.set(buzzMessageCreateMap(authorUid, text, imageUrl, replyToMessageId)).await()
        reference.id
    }

    /** Same two-pass sampled decode + iterative JPEG-quality reduction as `FirebaseProfileImageRepositoryImpl` — kept as a
     * separate copy here since that class's compression is profile-path-specific, not a shared util in this codebase. */
    private fun compressImage(uri: Uri): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not a valid image." }

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION_PX)
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalArgumentException("Could not decode image.")

        var quality = INITIAL_JPEG_QUALITY
        var bytes = bitmap.toJpegBytes(quality)
        while (bytes.size > MAX_IMAGE_UPLOAD_BYTES && quality > MIN_JPEG_QUALITY) {
            quality -= JPEG_QUALITY_STEP
            bytes = bitmap.toJpegBytes(quality)
        }
        return bytes
    }

    private fun Bitmap.toJpegBytes(quality: Int): ByteArray =
        ByteArrayOutputStream().use { output ->
            compress(Bitmap.CompressFormat.JPEG, quality, output)
            output.toByteArray()
        }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        var largestSide = maxOf(width, height)
        while (largestSide / 2 >= maxDimension) {
            inSampleSize *= 2
            largestSide /= 2
        }
        return inSampleSize
    }

    override suspend fun editMessage(channelId: String, messageId: String, text: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .update(buzzMessageEditMap(text))
                .await()
        }

    override suspend fun softDeleteMessage(channelId: String, messageId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .update(buzzMessageSoftDeleteMap())
                .await()
        }

    override fun observeReactions(channelId: String, messageId: String): Flow<DomainResult<List<BuzzReaction>>> =
        firestoreObserve(firebaseAvailability) {
            reactionsCollection(channelId, messageId)
                .snapshotFlow()
                .map { snapshot -> snapshot.documents.mapNotNull { it.toBuzzReactionOrNull() } }
        }

    // Not yet permitted by firestore.rules for this new subcollection — expected to fail with
    // PermissionDenied until INTEGRATION_REQUIREMENTS.md's rule change ships. See BUZZ.md §2.
    override suspend fun setReaction(
        channelId: String,
        messageId: String,
        uid: String,
        emoji: BuzzReactionEmoji,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        reactionsCollection(channelId, messageId).document(uid).set(buzzReactionCreateMap(emoji)).await()
    }

    override suspend fun removeReaction(channelId: String, messageId: String, uid: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            reactionsCollection(channelId, messageId).document(uid).delete().await()
        }

    // Expected to fail with BackendUnavailable in this environment until the function is exported
    // and the project is on the Blaze plan — see BUZZ.md §4 / INTEGRATION_REQUIREMENTS.md.
    override suspend fun requestModerationCheck(channelId: String, messageId: String): DomainResult<BuzzModerationCheckResult> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val payload = mapOf("channelId" to channelId, "messageId" to messageId)
            val result = functionsLazy.get().getHttpsCallable("moderateBuzzMessage").call(payload).await()
            @Suppress("UNCHECKED_CAST")
            val data = result.data as? Map<String, Any?> ?: emptyMap()
            BuzzModerationCheckResult(
                status = ModerationStatus.fromValue(data["status"] as? String),
                labels = (data["labels"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                rejectionReason = data["rejectionReason"] as? String,
            )
        }

    override suspend fun setModerationStatus(channelId: String, messageId: String, status: ModerationStatus): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .update(mapOf("moderationStatus" to status.value))
                .await()
        }

    override suspend fun addModerationLabel(channelId: String, messageId: String, label: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .update(mapOf("moderationLabels" to FieldValue.arrayUnion(label)))
                .await()
        }

    private fun messagesCollection(channelId: String) =
        firestoreLazy.get().collection("${FirestorePaths.BUZZ_CHANNELS}/$channelId/${FirestorePaths.BUZZ_MESSAGES_SUBCOLLECTION}")

    private fun reactionsCollection(channelId: String, messageId: String) =
        firestoreLazy.get().collection(
            "${FirestorePaths.BUZZ_CHANNELS}/$channelId/${FirestorePaths.BUZZ_MESSAGES_SUBCOLLECTION}/$messageId/reactions",
        )

    private companion object {
        const val MAX_IMAGE_DIMENSION_PX = 1600
        const val INITIAL_JPEG_QUALITY = 85
        const val MIN_JPEG_QUALITY = 50
        const val JPEG_QUALITY_STEP = 10
        const val MAX_IMAGE_UPLOAD_BYTES = 8 * 1024 * 1024L // storage.rules' 8 MB cap for buzz/ (DATA_MODEL.md §10)
    }
}
