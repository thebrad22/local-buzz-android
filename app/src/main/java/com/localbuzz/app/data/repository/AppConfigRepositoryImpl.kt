package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.mapper.appConfigFromRawData
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppConfig
import com.localbuzz.app.domain.repository.AppConfigRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class AppConfigRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : AppConfigRepository {

    override suspend fun getAppConfig(documentId: String): DomainResult<AppConfig> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.appConfigDoc(documentId)).get().await()
            appConfigFromRawData(documentId, snapshot.data ?: emptyMap())
        }
}
