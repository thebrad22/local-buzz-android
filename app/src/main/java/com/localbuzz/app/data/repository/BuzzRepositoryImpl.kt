package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.BuzzChannelDto
import com.localbuzz.app.data.dto.BuzzMessageDto
import com.localbuzz.app.data.mapper.buzzMessageCreateMap
import com.localbuzz.app.data.mapper.buzzMessageEditMap
import com.localbuzz.app.data.mapper.buzzMessageSoftDeleteMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.BuzzMessage
import com.localbuzz.app.domain.repository.BuzzRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class BuzzRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : BuzzRepository {

    override suspend fun getChannel(channelId: String): DomainResult<BuzzChannel> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.buzzChannelDoc(channelId)).get().await()
            snapshot.toObject(BuzzChannelDto::class.java)!!.toDomain()
        }

    override fun observeMessages(channelId: String, limit: Int): Flow<DomainResult<List<BuzzMessage>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get()
                .collection("${FirestorePaths.BUZZ_CHANNELS}/$channelId/${FirestorePaths.BUZZ_MESSAGES_SUBCOLLECTION}")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .snapshotFlow()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(BuzzMessageDto::class.java)?.toDomain(channelId) }
                        .reversed() // oldest-first for display, per APP_SPEC.md §4.3
                }
        }

    override suspend fun sendMessage(
        channelId: String,
        authorUid: String,
        text: String?,
        imageUrl: String?,
        replyToMessageId: String?,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = buzzMessageCreateMap(authorUid, text, imageUrl, replyToMessageId)
        val reference = firestoreLazy.get()
            .collection("${FirestorePaths.BUZZ_CHANNELS}/$channelId/${FirestorePaths.BUZZ_MESSAGES_SUBCOLLECTION}")
            .document()
        reference.set(map).await()
        reference.id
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
}
