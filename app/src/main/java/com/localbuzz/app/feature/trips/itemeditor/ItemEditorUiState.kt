package com.localbuzz.app.feature.trips.itemeditor

import com.localbuzz.app.domain.model.TripItemType
import java.time.LocalDate

/** Item types a user can hand-create/edit from this screen — [TripItemType.LOCAL_EVENT]/[TripItemType.EXTERNAL_EVENT] are added via "Add LocalBuzz event"/Find Events instead. */
val EDITABLE_ITEM_TYPES = listOf(TripItemType.CUSTOM, TripItemType.MEAL, TripItemType.TRAVEL, TripItemType.LODGING)

data class ItemEditorUiState(
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    val isEditMode: Boolean = false,
    /** `true` when editing a [TripItemType.LOCAL_EVENT]/[TripItemType.EXTERNAL_EVENT] item — title/venue/address/cost are then read-only ("preserve... source status", `TRIPS.md`), only schedule/notes/fixed are editable. */
    val isFactLocked: Boolean = false,
    val itemType: TripItemType = TripItemType.CUSTOM,
    val title: String = "",
    val date: LocalDate? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val venueName: String = "",
    val addressLine1: String = "",
    val city: String = "",
    val state: String = "",
    val postalCode: String = "",
    val country: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val costLabel: String = "",
    val notes: String = "",
    val isFixed: Boolean = false,
    val tripStartDate: LocalDate = LocalDate.now(),
    val tripEndDate: LocalDate = LocalDate.now(),
    val fieldErrors: Map<String, String> = emptyMap(),
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val didSave: Boolean = false,
    val pendingDelete: Boolean = false,
    val didDelete: Boolean = false,
)

sealed interface ItemEditorUiAction {
    data class TypeChanged(val value: TripItemType) : ItemEditorUiAction
    data class TitleChanged(val value: String) : ItemEditorUiAction
    data class DateChanged(val value: LocalDate) : ItemEditorUiAction
    data object DateCleared : ItemEditorUiAction
    data class StartTimeChanged(val value: String) : ItemEditorUiAction
    data class EndTimeChanged(val value: String) : ItemEditorUiAction
    data class VenueChanged(val value: String) : ItemEditorUiAction
    data class AddressLine1Changed(val value: String) : ItemEditorUiAction
    data class CityChanged(val value: String) : ItemEditorUiAction
    data class StateChanged(val value: String) : ItemEditorUiAction
    data class PostalCodeChanged(val value: String) : ItemEditorUiAction
    data class CountryChanged(val value: String) : ItemEditorUiAction
    data class LatitudeChanged(val value: String) : ItemEditorUiAction
    data class LongitudeChanged(val value: String) : ItemEditorUiAction
    data class CostLabelChanged(val value: String) : ItemEditorUiAction
    data class NotesChanged(val value: String) : ItemEditorUiAction
    data class IsFixedChanged(val value: Boolean) : ItemEditorUiAction
    data object Save : ItemEditorUiAction
    data object SaveErrorShown : ItemEditorUiAction
    data object RequestDelete : ItemEditorUiAction
    data object ConfirmDelete : ItemEditorUiAction
    data object DismissDelete : ItemEditorUiAction
}
