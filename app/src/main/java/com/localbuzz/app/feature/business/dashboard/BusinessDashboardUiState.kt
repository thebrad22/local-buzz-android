package com.localbuzz.app.feature.business.dashboard

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.Special

enum class ContentTab { DRAFT, PUBLISHED, EXPIRED }

data class BusinessDashboardUiState(
    val isLoading: Boolean = true,
    val business: Business? = null,
    val error: DomainError? = null,
    val profileCompleteness: Int = 0,
    val selectedTab: ContentTab = ContentTab.DRAFT,
    val isContentLoading: Boolean = false,
    val events: List<Event> = emptyList(),
    val specials: List<Special> = emptyList(),
    val transientMessage: String? = null,
)

sealed interface BusinessDashboardAction {
    data object Retry : BusinessDashboardAction
    data class SelectTab(val tab: ContentTab) : BusinessDashboardAction
    data class PublishEvent(val eventId: String) : BusinessDashboardAction
    data class UnpublishEvent(val eventId: String) : BusinessDashboardAction
    data class DuplicateEvent(val event: Event) : BusinessDashboardAction
    data class DeleteEvent(val eventId: String) : BusinessDashboardAction
    data class PublishSpecial(val specialId: String) : BusinessDashboardAction
    data class UnpublishSpecial(val specialId: String) : BusinessDashboardAction
    data class DuplicateSpecial(val special: Special) : BusinessDashboardAction
    data class DeleteSpecial(val specialId: String) : BusinessDashboardAction
    data object TransientMessageShown : BusinessDashboardAction
}
