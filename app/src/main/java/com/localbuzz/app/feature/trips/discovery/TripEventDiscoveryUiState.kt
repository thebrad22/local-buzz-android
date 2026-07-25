package com.localbuzz.app.feature.trips.discovery

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import java.time.LocalDate

/** Meaningful phases of a single, non-streaming search call — an honest sequence of what's actually happening, timed by elapsed wall-clock (never a fabricated percentage; see `TripEventDiscoveryViewModel`'s doc comment). */
enum class EventDiscoverySearchPhase {
    CHECKING_CACHE, SEARCHING_SOURCES, STRUCTURING_DETAILS, VALIDATING_RESULTS
}

data class TripEventDiscoveryUiState(
    val isLoadingTrip: Boolean = true,
    val tripNotFound: Boolean = false,
    val destinationLabel: String = "",
    val destinationGeo: GeoLocation? = null,
    val destinationTimezone: String? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val selectedCategories: Set<EventCategory> = emptySet(),
    val freeOnly: Boolean = false,
    val familyFriendly: Boolean = false,
    val radiusMiles: Double = 25.0,
    val quota: EventDiscoveryQuotaState? = null,
    /** `null` until a search has actually been attempted — this screen never claims to know backend availability before asking. */
    val backendAvailable: Boolean? = null,
    val searchPhase: EventDiscoverySearchPhase? = null,
    val hasSearched: Boolean = false,
    val resultStatus: EventDiscoveryResultStatus? = null,
    val resultMessage: String? = null,
    val candidates: List<DiscoveredEventCandidate> = emptyList(),
    val searchError: DomainError? = null,
    val savingCandidateId: String? = null,
    val savedCandidateIds: Set<String> = emptySet(),
    val transientMessage: String? = null,
) {
    val isSearching: Boolean get() = searchPhase != null
    val canSearch: Boolean get() = destinationGeo != null && startDate != null && endDate != null && quota?.remaining != 0
}

sealed interface TripEventDiscoveryUiAction {
    data object Search : TripEventDiscoveryUiAction
    data object RetryLoadTrip : TripEventDiscoveryUiAction
    data class ToggleCategory(val category: EventCategory) : TripEventDiscoveryUiAction
    data class SetFreeOnly(val value: Boolean) : TripEventDiscoveryUiAction
    data class SetFamilyFriendly(val value: Boolean) : TripEventDiscoveryUiAction
    data class SetRadiusMiles(val value: Double) : TripEventDiscoveryUiAction
    data class SaveCandidate(val candidate: DiscoveredEventCandidate) : TripEventDiscoveryUiAction
    data object TransientMessageShown : TripEventDiscoveryUiAction
}
