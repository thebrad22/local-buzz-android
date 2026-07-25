package com.localbuzz.app.feature.trips.addevent

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryResult
import java.time.LocalDate

/**
 * This screen doubles as both `APP_SPEC.md`'s "Add LocalBuzz event" flow and
 * this chunk's brief's "Find Events preparation screen" — the brief's own
 * navigation route list has one route for this
 * (`trips/{tripId}/find-events`, no separate add-event route), and both
 * features need the same saved/nearby-events list plus an "Add to trip"
 * action, so one screen serves both rather than duplicating that list.
 */
data class AddEventUiState(
    val isLoading: Boolean = true,
    val destinationLabel: String? = null,
    val destinationConfigured: Boolean = false,
    val tripStartDate: LocalDate? = null,
    val tripEndDate: LocalDate? = null,
    val tripInterests: List<String> = emptyList(),
    val discoveryResult: ExternalEventDiscoveryResult? = null,
    val savedEvents: List<Event> = emptyList(),
    val nearbyEvents: List<Event> = emptyList(),
    /** [Event.id]s already present in this trip's itinerary — shown as "Added" and disabled rather than allowing a duplicate ("Duplicate event" is a flagged conflict, but preventing it up front is a better experience). */
    val addedEventIds: Set<String> = emptySet(),
    val error: DomainError? = null,
    val addingEventId: String? = null,
    val transientMessage: String? = null,
)

sealed interface AddEventUiAction {
    data class AddEvent(val event: Event) : AddEventUiAction
    data object Retry : AddEventUiAction
    data object TransientMessageShown : AddEventUiAction
}
