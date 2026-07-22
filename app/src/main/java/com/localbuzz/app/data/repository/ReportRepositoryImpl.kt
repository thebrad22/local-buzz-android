package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.ReportDto
import com.localbuzz.app.data.mapper.reportCreateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.repository.ReportRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ReportRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : ReportRepository {

    override suspend fun createReport(
        reporterUid: String,
        entityType: ReportEntityType,
        entityId: String,
        reason: String,
        details: String?,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = reportCreateMap(reporterUid, entityType, entityId, reason, details)
        val reference = firestoreLazy.get().collection(FirestorePaths.REPORTS).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun getMyReport(reportId: String): DomainResult<Report> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.reportDoc(reportId)).get().await()
            snapshot.toObject(ReportDto::class.java)!!.toDomain()
        }
}
