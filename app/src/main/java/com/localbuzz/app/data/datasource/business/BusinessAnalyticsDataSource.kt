package com.localbuzz.app.data.datasource.business

import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.mapper.runCatchingFirestore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** One entity's (event/special/business) summed engagement counters over a date window — never a per-user log, matching `analyticsDaily`'s aggregate-only shape. */
data class BusinessContentAnalyticsSummary(
    val entityType: String,
    val entityId: String,
    val detailViews: Long = 0,
    val saves: Long = 0,
    val unsaves: Long = 0,
    val shares: Long = 0,
    val directions: Long = 0,
    val calendarOpens: Long = 0,
    val ticketOpens: Long = 0,
    val sourceOpens: Long = 0,
    val offerOpens: Long = 0,
    val couponCopies: Long = 0,
    val phoneOpens: Long = 0,
    val websiteOpens: Long = 0,
    val socialOpens: Long = 0,
    val reports: Long = 0,
    val daysWithData: Int = 0,
)

/**
 * Reads the protected `analyticsDaily` aggregate collection for the
 * dashboard's "basic analytics" cards (views, saves, directions, offer/
 * ticket opens — never a raw per-user log; APP_SPEC.md §4.5). Each document
 * ID is `{entityType}_{entityId}_{yyyyMMdd}` (UTC calendar day,
 * `functions/src/types/backendCollections.ts`'s `AnalyticsDailyDoc`
 * convention) — this queries a *document-ID range* for one entity across
 * the last [days] days rather than fetching the whole collection, the same
 * prefix-range trick `Geohash.kt`'s query bounds use.
 *
 * **Known limitation** (see `feature/business/INTEGRATION_REQUIREMENTS.md`):
 * `firestore.rules` currently gates every `analyticsDaily` read to
 * `isAdmin()` only — a business owner/manager reading their own entity's
 * analytics needs a rules addition this chunk cannot make itself. This
 * method is correct and ready for the moment that rule is added; today it
 * returns [DomainError.PermissionDenied] for a real (non-admin) owner.
 */
class BusinessAnalyticsDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun getSummary(
        entityType: String,
        entityId: String,
        now: Instant,
        days: Int = DEFAULT_WINDOW_DAYS,
    ): DomainResult<BusinessContentAnalyticsSummary> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)

        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                val formatter = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
                val endDateExclusive = formatter.format(now.plusSeconds(SECONDS_PER_DAY))
                val startDate = formatter.format(now.minusSeconds((days - 1).toLong() * SECONDS_PER_DAY))
                val prefix = "${entityType}_$entityId"

                val snapshot = firestoreLazy.get().collection(FirestorePaths.ANALYTICS_DAILY)
                    .orderBy(FieldPath.documentId())
                    .startAt("${prefix}_$startDate")
                    .endBefore("${prefix}_$endDateExclusive")
                    .get()
                    .await()

                var summary = BusinessContentAnalyticsSummary(entityType, entityId)
                snapshot.documents.forEach { document ->
                    summary = summary.copy(
                        detailViews = summary.detailViews + (document.getLong("detailViews") ?: 0),
                        saves = summary.saves + (document.getLong("saves") ?: 0),
                        unsaves = summary.unsaves + (document.getLong("unsaves") ?: 0),
                        shares = summary.shares + (document.getLong("shares") ?: 0),
                        directions = summary.directions + (document.getLong("directions") ?: 0),
                        calendarOpens = summary.calendarOpens + (document.getLong("calendarOpens") ?: 0),
                        ticketOpens = summary.ticketOpens + (document.getLong("ticketOpens") ?: 0),
                        sourceOpens = summary.sourceOpens + (document.getLong("sourceOpens") ?: 0),
                        offerOpens = summary.offerOpens + (document.getLong("offerOpens") ?: 0),
                        couponCopies = summary.couponCopies + (document.getLong("couponCopies") ?: 0),
                        phoneOpens = summary.phoneOpens + (document.getLong("phoneOpens") ?: 0),
                        websiteOpens = summary.websiteOpens + (document.getLong("websiteOpens") ?: 0),
                        socialOpens = summary.socialOpens + (document.getLong("socialOpens") ?: 0),
                        reports = summary.reports + (document.getLong("reports") ?: 0),
                        daysWithData = summary.daysWithData + 1,
                    )
                }
                summary
            }
        }
    }

    private companion object {
        const val DEFAULT_WINDOW_DAYS = 30
        const val SECONDS_PER_DAY = 86_400L
    }
}
