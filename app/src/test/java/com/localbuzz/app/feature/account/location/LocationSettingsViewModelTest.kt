package com.localbuzz.app.feature.account.location

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.feature.account.FakeAccountRepository
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakeLocationRepository
import com.localbuzz.app.feature.account.FakeUserRepository
import com.localbuzz.app.feature.account.testLocationSelection
import com.localbuzz.app.feature.account.testPrivateProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationSettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        userRepository: FakeUserRepository = FakeUserRepository(),
        locationRepository: FakeLocationRepository = FakeLocationRepository(),
        accountRepository: FakeAccountRepository = FakeAccountRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = LocationSettingsViewModel(authRepository, userRepository, locationRepository, accountRepository)

    @Test
    fun `loads the current default location, radius, and recent history`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(
                testPrivateProfile(searchRadiusMiles = 10, recentLocationLabels = listOf("Boulder, CO")),
            )
        }
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.defaultLocationLabel).isEqualTo("Denver, CO")
        assertThat(viewModel.uiState.value.searchRadiusMiles).isEqualTo(10)
        assertThat(viewModel.uiState.value.recentLocationLabels).containsExactly("Boulder, CO")
    }

    @Test
    fun `using current location saves the resolved selection as the new default`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository()
        val locationRepository = FakeLocationRepository().apply {
            currentDeviceLocationResult = LocationFetchResult.Success(testLocationSelection(label = "Austin, TX"))
        }
        val viewModel = buildViewModel(userRepository, locationRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(LocationSettingsUiAction.UseCurrentLocationTapped)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(userRepository.updatePrivateProfileCalls).hasSize(1)
        assertThat(viewModel.uiState.value.defaultLocationLabel).isEqualTo("Austin, TX")
        assertThat(viewModel.uiState.value.savedMessage).isNotNull()
    }

    @Test
    fun `permission denial surfaces the denied state instead of a generic error`() = runTest(dispatcher.scheduler) {
        val locationRepository = FakeLocationRepository().apply {
            currentDeviceLocationResult = LocationFetchResult.PermissionDenied
        }
        val viewModel = buildViewModel(locationRepository = locationRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(LocationSettingsUiAction.UseCurrentLocationTapped)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.locationPermissionState)
            .isEqualTo(com.localbuzz.app.domain.model.LocationPermissionState.DENIED)
        assertThat(viewModel.uiState.value.isFetchingDeviceLocation).isFalse()
    }

    @Test
    fun `clearing the default location requires confirmation first`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository()
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(LocationSettingsUiAction.ClearDefaultLocationRequested)
        assertThat(viewModel.uiState.value.showClearDefaultConfirmation).isTrue()
        assertThat(userRepository.updatePrivateProfileCalls).isEmpty()

        viewModel.onAction(LocationSettingsUiAction.ClearDefaultLocationDismissed)
        assertThat(viewModel.uiState.value.showClearDefaultConfirmation).isFalse()
        assertThat(userRepository.updatePrivateProfileCalls).isEmpty()

        viewModel.onAction(LocationSettingsUiAction.ClearDefaultLocationRequested)
        viewModel.onAction(LocationSettingsUiAction.ClearDefaultLocationConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(userRepository.updatePrivateProfileCalls).isNotEmpty()
    }

    @Test
    fun `clearing recent location history does not touch the saved default location`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(
                testPrivateProfile(recentLocationLabels = listOf("Boulder, CO", "Fort Collins, CO")),
            )
        }
        val accountRepository = FakeAccountRepository()
        val viewModel = buildViewModel(userRepository, accountRepository = accountRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(LocationSettingsUiAction.ClearHistoryRequested)
        assertThat(viewModel.uiState.value.showClearHistoryConfirmation).isTrue()

        viewModel.onAction(LocationSettingsUiAction.ClearHistoryConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.recentLocationLabels).isEmpty()
        assertThat(viewModel.uiState.value.defaultLocationLabel).isEqualTo("Denver, CO")
        assertThat(accountRepository.recentLocationLabelUpdates.last()).isEmpty()
        // Clearing history must never touch the profile update path (which
        // could otherwise blow away the default location or interests).
        assertThat(userRepository.updatePrivateProfileCalls).isEmpty()
    }

    @Test
    fun `changing the radius clamps to the allowed range`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository()
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(LocationSettingsUiAction.RadiusChanged(500))
        assertThat(viewModel.uiState.value.searchRadiusMiles).isEqualTo(100)

        viewModel.onAction(LocationSettingsUiAction.RadiusChanged(0))
        assertThat(viewModel.uiState.value.searchRadiusMiles).isEqualTo(1)
    }
}
