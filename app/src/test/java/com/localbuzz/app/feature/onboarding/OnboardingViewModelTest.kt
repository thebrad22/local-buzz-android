package com.localbuzz.app.feature.onboarding

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.model.Category
import org.junit.Test

class OnboardingViewModelTest {

    @Test
    fun `continue advances to the next step`() {
        val viewModel = OnboardingViewModel()
        viewModel.onAction(OnboardingUiAction.LocationQueryChanged("Austin"))
        // NAME_PHOTO -> LOCATION requires no data; advance once first.
        viewModel.onAction(OnboardingUiAction.Continue)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.LOCATION)
    }

    @Test
    fun `back does not go before the first step`() {
        val viewModel = OnboardingViewModel()
        viewModel.onAction(OnboardingUiAction.Back)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.NAME_PHOTO)
    }

    @Test
    fun `location step cannot continue until a location is entered`() {
        val state = OnboardingUiState(currentStep = OnboardingStep.LOCATION, locationQuery = "")
        assertThat(state.canContinue).isFalse()

        val filled = state.copy(locationQuery = "Austin, TX")
        assertThat(filled.canContinue).isTrue()
    }

    @Test
    fun `every other step can always continue or be skipped`() {
        val step = OnboardingUiState(currentStep = OnboardingStep.INTERESTS)
        assertThat(step.canContinue).isTrue()
    }

    @Test
    fun `toggling an interest twice returns to unselected`() {
        val viewModel = OnboardingViewModel()
        viewModel.onAction(OnboardingUiAction.InterestToggled(Category.LIVE_MUSIC))
        assertThat(viewModel.uiState.value.selectedInterests).contains(Category.LIVE_MUSIC)

        viewModel.onAction(OnboardingUiAction.InterestToggled(Category.LIVE_MUSIC))
        assertThat(viewModel.uiState.value.selectedInterests).doesNotContain(Category.LIVE_MUSIC)
    }
}
