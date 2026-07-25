package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult

enum class FeedbackCategory(val value: String) {
    BUG_REPORT("bug_report"),
    FEATURE_REQUEST("feature_request"),
    ACCOUNT_ISSUE("account_issue"),
    CONTENT_CONCERN("content_concern"),
    OTHER("other"),
}

/**
 * Owner-write-only `feedback/{feedbackId}` collection (DATA_MODEL.md,
 * `firestore.rules`). No diagnostic data (logs, location, account
 * identifiers, device identifiers) is ever attached unless
 * [includeDiagnosticConsent] is true — even then, only [appVersion]/
 * [buildNumber]/[androidVersion] are included, never a device identifier or
 * account data (Chunk J spec: "do not attach logs, location, account data,
 * or device identifiers without explicit consent" — read literally as never
 * attaching identifiers at all, consent only broadens to coarse
 * version/build info).
 */
interface PrivacyRepository {
    suspend fun submitFeedback(
        uid: String,
        category: FeedbackCategory,
        subject: String,
        details: String,
        includeDiagnosticConsent: Boolean,
        appVersion: String,
        buildNumber: String,
    ): DomainResult<Unit>
}
