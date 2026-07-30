package com.localbuzz.app.feature.business.discovery

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate

/** Meaningful phases of a single, non-streaming search call — an honest sequence of what's actually happening, timed by elapsed wall-clock, mirroring `EventDiscoverySearchPhase`'s own reasoning (never a fabricated percentage). */
enum class BusinessDiscoverySearchPhase {
    CHECKING_CACHE, SEARCHING_SOURCES, STRUCTURING_DETAILS, VALIDATING_RESULTS
}

data class BusinessDiscoveryUiState(
    val destinationLabel: String = "",
    val destinationGeo: GeoLocation? = null,
    val selectedCategories: Set<String> = emptySet(),
    val radiusMiles: Double = 25.0,
    val quota: BusinessDiscoveryQuotaState? = null,
    /** `null` until a search has actually been attempted — this screen never claims to know backend availability before asking. */
    val backendAvailable: Boolean? = null,
    val searchPhase: BusinessDiscoverySearchPhase? = null,
    val hasSearched: Boolean = false,
    val resultStatus: BusinessDiscoveryResultStatus? = null,
    val resultMessage: String? = null,
    val candidates: List<DiscoveredBusinessCandidate> = emptyList(),
    val searchError: DomainError? = null,
    val transientMessage: String? = null,
) {
    val isSearching: Boolean get() = searchPhase != null
    val canSearch: Boolean get() = destinationGeo != null && quota?.remaining != 0
}

sealed interface BusinessDiscoveryUiAction {
    data object Search : BusinessDiscoveryUiAction
    data class ToggleCategory(val category: String) : BusinessDiscoveryUiAction
    data class SetRadiusMiles(val value: Double) : BusinessDiscoveryUiAction
    data object TransientMessageShown : BusinessDiscoveryUiAction
}
