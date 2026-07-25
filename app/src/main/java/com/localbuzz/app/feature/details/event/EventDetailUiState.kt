package com.localbuzz.app.feature.details.event

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.feature.details.component.ReportSheetState
import com.localbuzz.app.feature.details.model.SimilarContentState

/**
 * Event detail's full, typed, immutable UI state (`DETAIL_SCREENS.md`).
 * Supports **partial content**: [similarEvents] failing/being empty never
 * blanks the rest of the screen, and [business] is simply `null` (not an
 * error) whenever [Event.businessId] is absent — mirrors
 * `feature.home.HomeUiState`'s per-section independence.
 */
data class EventDetailUiState(
    val isLoading: Boolean = true,
    val event: Event? = null,
    val business: Business? = null,
    val isSaved: Boolean = false,
    val isSavePending: Boolean = false,
    val similarEvents: SimilarContentState<NearbyMatch<Event>> = SimilarContentState.Loading,
    val distanceMiles: Double? = null,
    /** True only when the main document read came back from Firestore's
     * local cache (`showing saved information`, never claimed fresh). */
    val isShowingCachedData: Boolean = false,
    val error: DomainError? = null,
    val reportSheet: ReportSheetState? = null,
    val transientMessage: String? = null,
) {
    val isUnavailable: Boolean get() = error != null && event == null

    val availability: EventAvailability
        get() = when (event?.status) {
            EventStatus.CANCELLED -> EventAvailability.CANCELLED
            EventStatus.EXPIRED -> EventAvailability.EXPIRED
            EventStatus.UNPUBLISHED, EventStatus.REMOVED, EventStatus.DRAFT -> EventAvailability.UNPUBLISHED
            EventStatus.PUBLISHED -> EventAvailability.ACTIVE
            null, EventStatus.UNKNOWN -> EventAvailability.ACTIVE
        }
}

enum class EventAvailability { ACTIVE, CANCELLED, EXPIRED, UNPUBLISHED }

sealed interface EventDetailAction {
    data object Back : EventDetailAction
    data object ToggleSave : EventDetailAction
    data object Share : EventDetailAction
    data object AddToCalendar : EventDetailAction
    data object OpenDirections : EventDetailAction
    data object OpenTicket : EventDetailAction
    data object OpenSource : EventDetailAction
    data object OpenBusiness : EventDetailAction
    data class OpenSimilarEvent(val eventId: String) : EventDetailAction
    data object OpenReportSheet : EventDetailAction
    data object DismissReportSheet : EventDetailAction
    data class ReportReasonSelected(val reason: String) : EventDetailAction
    data class ReportDetailsChanged(val value: String) : EventDetailAction
    data object SubmitReport : EventDetailAction
    data object Retry : EventDetailAction
    data object TransientMessageShown : EventDetailAction
}
