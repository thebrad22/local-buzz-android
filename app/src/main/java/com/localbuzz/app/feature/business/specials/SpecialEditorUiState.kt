package com.localbuzz.app.feature.business.specials

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.SpecialStatus

data class SpecialEditorUiState(
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val isEditMode: Boolean = false,
    val specialId: String? = null,
    val status: SpecialStatus = SpecialStatus.DRAFT,

    val title: String = "",
    val description: String = "",
    val imageLocalUri: String? = null,
    val imageRemoteUrl: String? = null,
    val imageUploadProgress: Float? = null,

    val originalPrice: String = "",
    val offerPrice: String = "",
    val currency: String = "",
    val couponCode: String = "",
    val terms: String = "",

    val startsAtEpochSeconds: Long? = null,
    val expiresAtEpochSeconds: Long? = null,

    val redemptionUrl: String = "",
    val redemptionInstructions: String = "",
    val inStore: Boolean = true,
    val online: Boolean = false,
    val quantityCap: String = "",

    val isSaving: Boolean = false,
    val fieldErrors: List<String> = emptyList(),
    val transientMessage: String? = null,
    val didDelete: Boolean = false,
    val duplicatedSpecialId: String? = null,
    val showPreview: Boolean = false,
)

sealed interface SpecialEditorAction {
    data object Retry : SpecialEditorAction
    data class TitleChanged(val value: String) : SpecialEditorAction
    data class DescriptionChanged(val value: String) : SpecialEditorAction
    data class ImageSelected(val localUri: String) : SpecialEditorAction
    data object RemoveImage : SpecialEditorAction
    data class OriginalPriceChanged(val value: String) : SpecialEditorAction
    data class OfferPriceChanged(val value: String) : SpecialEditorAction
    data class CurrencyChanged(val value: String) : SpecialEditorAction
    data class CouponCodeChanged(val value: String) : SpecialEditorAction
    data class TermsChanged(val value: String) : SpecialEditorAction
    data class StartsAtChanged(val epochSeconds: Long) : SpecialEditorAction
    data class ExpiresAtChanged(val epochSeconds: Long) : SpecialEditorAction
    data class RedemptionUrlChanged(val value: String) : SpecialEditorAction
    data class RedemptionInstructionsChanged(val value: String) : SpecialEditorAction
    data class InStoreChanged(val value: Boolean) : SpecialEditorAction
    data class OnlineChanged(val value: Boolean) : SpecialEditorAction
    data class QuantityCapChanged(val value: String) : SpecialEditorAction
    data object TogglePreview : SpecialEditorAction
    data object SaveDraft : SpecialEditorAction
    data object Publish : SpecialEditorAction
    data object Unpublish : SpecialEditorAction
    data object Duplicate : SpecialEditorAction
    data object SoftDelete : SpecialEditorAction
    data object TransientMessageShown : SpecialEditorAction
}
