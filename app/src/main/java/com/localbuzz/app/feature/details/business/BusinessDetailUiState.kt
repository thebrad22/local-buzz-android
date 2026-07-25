package com.localbuzz.app.feature.details.business

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.feature.details.component.ReportSheetState
import com.localbuzz.app.feature.home.format.BusinessOpenState

data class BusinessDetailUiState(
    val isLoading: Boolean = true,
    val business: Business? = null,
    val isSaved: Boolean = false,
    val isSavePending: Boolean = false,
    val openState: BusinessOpenState = BusinessOpenState.HOURS_UNAVAILABLE,
    val openStatusText: String = "Hours unavailable",
    val activeEvents: List<Event> = emptyList(),
    val activeSpecials: List<Special> = emptyList(),
    val isContentLoading: Boolean = true,
    val distanceMiles: Double? = null,
    val isShowingCachedData: Boolean = false,
    val error: DomainError? = null,
    val reportSheet: ReportSheetState? = null,
    val transientMessage: String? = null,
    val showVerificationExplanation: Boolean = false,
) {
    val isUnavailable: Boolean get() = error != null && business == null
}

sealed interface BusinessDetailAction {
    data object Back : BusinessDetailAction
    data object ToggleSave : BusinessDetailAction
    data object Share : BusinessDetailAction
    data object Call : BusinessDetailAction
    data object OpenWebsite : BusinessDetailAction
    data object OpenDirections : BusinessDetailAction
    data class OpenSocial(val url: String) : BusinessDetailAction
    data class OpenEvent(val eventId: String) : BusinessDetailAction
    data class OpenSpecial(val specialId: String) : BusinessDetailAction
    data object ShowVerificationExplanation : BusinessDetailAction
    data object DismissVerificationExplanation : BusinessDetailAction
    data object OpenReportSheet : BusinessDetailAction
    data object DismissReportSheet : BusinessDetailAction
    data class ReportReasonSelected(val reason: String) : BusinessDetailAction
    data class ReportDetailsChanged(val value: String) : BusinessDetailAction
    data object SubmitReport : BusinessDetailAction
    data object Retry : BusinessDetailAction
    data object TransientMessageShown : BusinessDetailAction
}
