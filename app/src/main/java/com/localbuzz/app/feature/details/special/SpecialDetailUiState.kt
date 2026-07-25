package com.localbuzz.app.feature.details.special

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.feature.details.component.ReportSheetState
import com.localbuzz.app.feature.details.model.SimilarContentState
import java.time.Instant

data class SpecialDetailUiState(
    val isLoading: Boolean = true,
    val special: Special? = null,
    val business: Business? = null,
    val isSaved: Boolean = false,
    val isSavePending: Boolean = false,
    val similarSpecials: SimilarContentState<NearbyMatch<Special>> = SimilarContentState.Loading,
    val distanceMiles: Double? = null,
    val isShowingCachedData: Boolean = false,
    val error: DomainError? = null,
    val reportSheet: ReportSheetState? = null,
    val transientMessage: String? = null,
    val couponCopiedMessage: String? = null,
) {
    val isUnavailable: Boolean get() = error != null && special == null

    fun availability(now: Instant): SpecialAvailability {
        val s = special ?: return SpecialAvailability.ACTIVE
        return when {
            s.status == SpecialStatus.REMOVED || s.status == SpecialStatus.UNPUBLISHED || s.status == SpecialStatus.DRAFT ->
                SpecialAvailability.UNPUBLISHED
            s.status == SpecialStatus.EXPIRED || !s.expiresAt.isAfter(now) -> SpecialAvailability.EXPIRED
            s.startsAt.isAfter(now) -> SpecialAvailability.STARTS_SOON
            else -> SpecialAvailability.ACTIVE
        }
    }
}

enum class SpecialAvailability { ACTIVE, STARTS_SOON, EXPIRED, UNPUBLISHED }

sealed interface SpecialDetailAction {
    data object Back : SpecialDetailAction
    data object ToggleSave : SpecialDetailAction
    data object Share : SpecialDetailAction
    data object CopyCoupon : SpecialDetailAction
    data object OpenOffer : SpecialDetailAction
    data object OpenDirections : SpecialDetailAction
    data object OpenBusiness : SpecialDetailAction
    data class OpenSimilarSpecial(val specialId: String) : SpecialDetailAction
    data object OpenReportSheet : SpecialDetailAction
    data object DismissReportSheet : SpecialDetailAction
    data class ReportReasonSelected(val reason: String) : SpecialDetailAction
    data class ReportDetailsChanged(val value: String) : SpecialDetailAction
    data object SubmitReport : SpecialDetailAction
    data object Retry : SpecialDetailAction
    data object TransientMessageShown : SpecialDetailAction
    data object CouponCopiedMessageShown : SpecialDetailAction
}
