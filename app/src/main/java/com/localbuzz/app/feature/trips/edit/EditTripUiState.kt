package com.localbuzz.app.feature.trips.edit

import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import java.time.LocalDate

data class EditTripUiState(
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    val name: String = "",
    val destinationLabel: String = "",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val interests: Set<String> = emptySet(),
    val travelerType: String? = null,
    val budget: String? = null,
    val pace: TripPace = TripPace.BALANCED,
    val transportMode: TransportMode = TransportMode.MIXED,
    val status: TripStatus = TripStatus.ACTIVE,
    val fieldErrors: Map<String, String> = emptyMap(),
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val didSave: Boolean = false,
    val pendingDelete: Boolean = false,
    val didDelete: Boolean = false,
) {
    // Fields we don't currently let the user re-geocode from this screen — kept from the original trip.
}

sealed interface EditTripUiAction {
    data class NameChanged(val value: String) : EditTripUiAction
    data class StartDateChanged(val value: LocalDate) : EditTripUiAction
    data class EndDateChanged(val value: LocalDate) : EditTripUiAction
    data class InterestToggled(val id: String) : EditTripUiAction
    data class PaceChanged(val value: TripPace) : EditTripUiAction
    data class TransportModeChanged(val value: TransportMode) : EditTripUiAction
    data object ArchiveToggled : EditTripUiAction
    data object Save : EditTripUiAction
    data object SaveErrorShown : EditTripUiAction
    data object RequestDelete : EditTripUiAction
    data object ConfirmDelete : EditTripUiAction
    data object DismissDelete : EditTripUiAction
}
