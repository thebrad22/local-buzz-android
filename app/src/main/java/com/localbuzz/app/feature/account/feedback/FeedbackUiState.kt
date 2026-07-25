package com.localbuzz.app.feature.account.feedback

import com.localbuzz.app.domain.repository.FeedbackCategory

data class FeedbackUiState(
    val category: FeedbackCategory = FeedbackCategory.OTHER,
    val subject: String = "",
    val details: String = "",
    val includeDiagnosticConsent: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val submitSucceeded: Boolean = false,
) {
    val canSubmit: Boolean get() = !isSubmitting && subject.isNotBlank() && details.isNotBlank()
}

sealed interface FeedbackUiAction {
    data class CategorySelected(val category: FeedbackCategory) : FeedbackUiAction
    data class SubjectChanged(val value: String) : FeedbackUiAction
    data class DetailsChanged(val value: String) : FeedbackUiAction
    data class DiagnosticConsentChanged(val value: Boolean) : FeedbackUiAction
    data object Submit : FeedbackUiAction
    data object ErrorShown : FeedbackUiAction
}
