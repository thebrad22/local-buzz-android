package com.localbuzz.app.feature.business.list

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Business

enum class BusinessRole { OWNER, MANAGER }

data class BusinessSummary(
    val business: Business,
    val role: BusinessRole,
    val activeContentCount: Int,
    val draftContentCount: Int,
)

data class MyBusinessesUiState(
    val isLoading: Boolean = true,
    val businesses: List<BusinessSummary> = emptyList(),
    val isShowingCachedData: Boolean = false,
    val error: DomainError? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && businesses.isEmpty()
}

sealed interface MyBusinessesAction {
    data object Retry : MyBusinessesAction
    data object RegisterBusiness : MyBusinessesAction
    data class ManageBusiness(val businessId: String) : MyBusinessesAction
}
