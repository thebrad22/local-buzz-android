package com.localbuzz.app.feature.buzz

data class BuzzUiState(
    val channelName: String = "Your area — The Buzz",
    val isProActive: Boolean = false,
    val isGuidelinesBannerDismissed: Boolean = false,
)

sealed interface BuzzUiAction {
    data object DismissGuidelines : BuzzUiAction
}
