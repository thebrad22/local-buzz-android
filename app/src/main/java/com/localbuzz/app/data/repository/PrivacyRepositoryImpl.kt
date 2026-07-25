package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.FeedbackCategory
import com.localbuzz.app.domain.repository.PrivacyRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class PrivacyRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : PrivacyRepository {

    override suspend fun submitFeedback(
        uid: String,
        category: FeedbackCategory,
        subject: String,
        details: String,
        includeDiagnosticConsent: Boolean,
        appVersion: String,
        buildNumber: String,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        require(subject.isNotBlank()) { "subject must not be blank" }
        require(details.isNotBlank()) { "details must not be blank" }

        // `firestore.rules`' feedback/{id} create rule only validates a
        // single `message` field (1..2000 chars) — combine subject+details
        // into it so this collection's existing rule needs no change, while
        // still storing the structured fields for a human reviewer.
        val message = "$subject\n\n$details".take(2000)

        val reference = firestoreLazy.get().collection(FirestorePaths.FEEDBACK).document()
        val data = buildMap<String, Any?> {
            put("uid", uid)
            put("message", message)
            put("category", category.value)
            put("subject", subject.take(200))
            put("details", details.take(2000))
            put("createdAt", FieldValue.serverTimestamp())
            if (includeDiagnosticConsent) {
                put(
                    "diagnostics",
                    mapOf(
                        "appVersion" to appVersion,
                        "buildNumber" to buildNumber,
                    ),
                )
            }
        }
        reference.set(data).await()
    }
}
