package com.localbuzz.app.feature.business.analytics

import com.localbuzz.app.data.datasource.business.BusinessContentAnalyticsSummary
import com.localbuzz.app.domain.error.DomainError

enum class AnalyticsEntityType { EVENT, SPECIAL }

data class AnalyticsRow(
    val entityType: AnalyticsEntityType,
    val entityId: String,
    val title: String,
    val summary: BusinessContentAnalyticsSummary?,
)

data class BusinessAnalyticsUiState(
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val rows: List<AnalyticsRow> = emptyList(),
)

sealed interface BusinessAnalyticsAction {
    data object Retry : BusinessAnalyticsAction
}
