package com.localbuzz.app.feature.business.events

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.GeoLocation

data class EventEditorUiState(
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val isEditMode: Boolean = false,
    val eventId: String? = null,
    val status: EventStatus = EventStatus.DRAFT,

    val title: String = "",
    val category: EventCategory = EventCategory.OTHER,
    val description: String = "",
    val imageLocalUri: String? = null,
    val imageRemoteUrl: String? = null,
    val imageUploadProgress: Float? = null,

    val venueName: String = "",
    val addressLine1: String = "",
    val city: String = "",
    val state: String = "",
    val postalCode: String = "",
    val country: String = "",
    val geo: GeoLocation? = null,
    val geohash: String? = null,
    val timezone: String = "",

    val startAtEpochSeconds: Long? = null,
    val endAtEpochSeconds: Long? = null,
    val recurrence: String = "",

    val costType: CostType = CostType.FREE,
    val minPrice: String = "",
    val maxPrice: String = "",
    val currency: String = "",
    val ticketUrl: String = "",
    val capacity: String = "",
    val ageRestriction: String = "",
    val familyFriendly: Boolean = true,

    val isSaving: Boolean = false,
    val fieldErrors: List<String> = emptyList(),
    val transientMessage: String? = null,
    val didDelete: Boolean = false,
    val duplicatedEventId: String? = null,
    val showPreview: Boolean = false,
)

sealed interface EventEditorAction {
    data object Retry : EventEditorAction
    data class TitleChanged(val value: String) : EventEditorAction
    data class CategorySelected(val value: EventCategory) : EventEditorAction
    data class DescriptionChanged(val value: String) : EventEditorAction
    data class ImageSelected(val localUri: String) : EventEditorAction
    data object RemoveImage : EventEditorAction
    data class VenueChanged(val value: String) : EventEditorAction
    data class AddressLine1Changed(val value: String) : EventEditorAction
    data class CityChanged(val value: String) : EventEditorAction
    data class StateChanged(val value: String) : EventEditorAction
    data class PostalCodeChanged(val value: String) : EventEditorAction
    data class CountryChanged(val value: String) : EventEditorAction
    data class TimezoneChanged(val value: String) : EventEditorAction
    data class StartAtChanged(val epochSeconds: Long) : EventEditorAction
    data class EndAtChanged(val epochSeconds: Long?) : EventEditorAction
    data class RecurrenceChanged(val value: String) : EventEditorAction
    data class CostTypeSelected(val value: CostType) : EventEditorAction
    data class MinPriceChanged(val value: String) : EventEditorAction
    data class MaxPriceChanged(val value: String) : EventEditorAction
    data class CurrencyChanged(val value: String) : EventEditorAction
    data class TicketUrlChanged(val value: String) : EventEditorAction
    data class CapacityChanged(val value: String) : EventEditorAction
    data class AgeRestrictionChanged(val value: String) : EventEditorAction
    data class FamilyFriendlyChanged(val value: Boolean) : EventEditorAction
    data object TogglePreview : EventEditorAction
    data object SaveDraft : EventEditorAction
    data object Publish : EventEditorAction
    data object Unpublish : EventEditorAction
    data object Duplicate : EventEditorAction
    data object SoftDelete : EventEditorAction
    data object TransientMessageShown : EventEditorAction
}
