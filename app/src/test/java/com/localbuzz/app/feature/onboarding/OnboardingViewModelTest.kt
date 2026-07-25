package com.localbuzz.app.feature.onboarding

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.local.OnboardingDraftStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.OnboardingProgress
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeAuthRepository(private val uid: String? = "uid-1") : AuthRepository {
    override fun observeAuthState(): Flow<AuthState> = flowOf(AuthState.Initializing)
    override suspend fun registerWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithGoogle(googleIdToken: String) = error("not needed")
    override suspend fun sendEmailVerification() = error("not needed")
    override suspend fun reloadCurrentUser() = error("not needed")
    override suspend fun sendPasswordReset(email: String) = error("not needed")
    override suspend fun signOut() = error("not needed")
    override suspend fun deleteAccount() = error("not needed")
    override suspend fun reauthenticateWithEmail(email: String, password: String) = error("not needed")
    override suspend fun reauthenticateWithGoogle(googleIdToken: String) = error("not needed")
    override fun currentUser(): AuthUser? = uid?.let {
        AuthUser(uid = it, email = "a@b.com", isEmailVerified = true, displayName = null, photoUrl = null, signInMethods = setOf(SignInMethod.EMAIL))
    }
}

private class FakeUserRepository : UserRepository {
    var completeOnboardingResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var completeOnboardingCallCount = 0

    override suspend fun getUserAccount(uid: String) = error("not needed")
    override fun observeUserAccount(uid: String) = error("not needed")
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) =
        error("not needed")
    override suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Boolean?,
    ) = error("not needed")
    override suspend fun provisionUserIfMissing(displayName: String?): DomainResult<Unit> = DomainResult.Success(Unit)
    override suspend fun updateLastActive(uid: String) = error("not needed")
    override suspend fun getPrivateProfile(uid: String) = error("not needed")
    override fun observePrivateProfile(uid: String) = error("not needed")
    override suspend fun createPrivateProfile(uid: String) = error("not needed")
    override suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ) = error("not needed")

    override suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit> {
        completeOnboardingCallCount++
        return completeOnboardingResult
    }
}

private class FakeLocationRepository : LocationRepository {
    var deviceLocationResult: LocationFetchResult = LocationFetchResult.PermissionDenied
    override suspend fun getCurrentDeviceLocation(): LocationFetchResult = deviceLocationResult
    override suspend fun searchByQuery(query: String): DomainResult<List<LocationSelection>> =
        DomainResult.Success(emptyList())
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) =
        LocationSelection(
            label = "$city, $country",
            geo = null,
            geohash = null,
            city = city,
            state = state,
            country = country,
            postalCode = postalCode,
            timezone = null,
            source = LocationSource.MANUAL,
            accuracyCategory = LocationAccuracyCategory.UNKNOWN,
        )
    override fun currentPermissionState(): LocationPermissionState = LocationPermissionState.DENIED
}

private class FakeProfileImageRepository : ProfileImageRepository {
    override suspend fun uploadProfileImage(uid: String, localImageUri: Uri, onProgress: (Float) -> Unit) =
        DomainResult.Success("https://example.com/photo.jpg")
    override suspend fun deleteProfileImage(uid: String, downloadUrl: String) = error("not needed")
}

private class FakeOnboardingDraftStore : OnboardingDraftStore {
    var stored: OnboardingProgress? = null
    var cleared = false
    override suspend fun save(uid: String, progress: OnboardingProgress) {
        stored = progress
    }
    override suspend fun load(uid: String): OnboardingProgress? = stored
    override suspend fun clear(uid: String) {
        cleared = true
        stored = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        authRepository: AuthRepository = FakeAuthRepository(),
        userRepository: FakeUserRepository = FakeUserRepository(),
        locationRepository: FakeLocationRepository = FakeLocationRepository(),
        profileImageRepository: ProfileImageRepository = FakeProfileImageRepository(),
        draftStore: OnboardingDraftStore = FakeOnboardingDraftStore(),
    ) = OnboardingViewModel(authRepository, userRepository, locationRepository, profileImageRepository, draftStore)

    @Test
    fun `continue is blocked from NamePhoto until a display name is entered`() = runTest {
        val viewModel = viewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.Continue)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.NAME_PHOTO)

        viewModel.onAction(OnboardingUiAction.DisplayNameChanged("Alex"))
        viewModel.onAction(OnboardingUiAction.Continue)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.LOCATION)
    }

    @Test
    fun `back does not go before the first step`() = runTest {
        val viewModel = viewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.Back)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.NAME_PHOTO)
    }

    @Test
    fun `location step cannot continue until a location is resolved`() {
        val state = OnboardingUiState(currentStep = OnboardingStep.LOCATION, locationSelection = null)
        assertThat(state.canContinue).isFalse()

        val resolved = state.copy(
            locationSelection = LocationSelection(
                label = "Austin, TX", geo = GeoLocation(30.27, -97.74), geohash = "9v6",
                city = "Austin", state = "TX", country = "US", postalCode = null, timezone = null,
                source = LocationSource.GEOCODER, accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
            ),
        )
        assertThat(resolved.canContinue).isTrue()
    }

    @Test
    fun `set location later resolves the location step`() = runTest {
        val viewModel = viewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.EditStep(OnboardingStep.LOCATION))
        viewModel.onAction(OnboardingUiAction.SetLocationLater)
        assertThat(viewModel.uiState.value.isLocationDeferred).isTrue()
        assertThat(viewModel.uiState.value.canContinue).isTrue()
    }

    @Test
    fun `a denied location permission surfaces an honest error, not a crash`() = runTest {
        val locationRepository = FakeLocationRepository().apply {
            deviceLocationResult = LocationFetchResult.PermissionDenied
        }
        val viewModel = viewModel(locationRepository = locationRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.UseCurrentLocationTapped)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.locationErrorMessage).isNotNull()
        assertThat(viewModel.uiState.value.locationSelection).isNull()
    }

    @Test
    fun `a successful device location fetch populates the selection`() = runTest {
        val selection = LocationSelection(
            label = "Denver, CO", geo = GeoLocation(39.74, -104.99), geohash = "9xj",
            city = "Denver", state = "CO", country = "US", postalCode = null, timezone = "America/Denver",
            source = LocationSource.DEVICE, accuracyCategory = LocationAccuracyCategory.APPROXIMATE,
        )
        val locationRepository = FakeLocationRepository().apply {
            deviceLocationResult = LocationFetchResult.Success(selection)
        }
        val viewModel = viewModel(locationRepository = locationRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.UseCurrentLocationTapped)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.locationSelection).isEqualTo(selection)
    }

    @Test
    fun `toggling an interest twice returns to unselected`() = runTest {
        val viewModel = viewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.InterestToggled("live_music"))
        assertThat(viewModel.uiState.value.selectedInterestIds).contains("live_music")

        viewModel.onAction(OnboardingUiAction.InterestToggled("live_music"))
        assertThat(viewModel.uiState.value.selectedInterestIds).doesNotContain("live_music")
    }

    @Test
    fun `optional details step can always continue when left blank`() {
        val state = OnboardingUiState(currentStep = OnboardingStep.OPTIONAL_DETAILS)
        assertThat(state.canContinue).isTrue()
    }

    @Test
    fun `optional details rejects an invalid date of birth`() {
        val state = OnboardingUiState(currentStep = OnboardingStep.OPTIONAL_DETAILS, dateOfBirth = "not-a-date")
        assertThat(state.canContinue).isFalse()
    }

    @Test
    fun `notification permission denied does not block continuing`() = runTest {
        val viewModel = viewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.EditStep(OnboardingStep.NOTIFICATIONS))
        viewModel.onAction(OnboardingUiAction.NotificationPermissionResult(granted = false))
        assertThat(viewModel.uiState.value.notificationPermissionState).isEqualTo(NotificationPermissionState.DENIED)
        assertThat(viewModel.uiState.value.canContinue).isTrue()
    }

    @Test
    fun `completion succeeds and clears the draft`() = runTest {
        val userRepository = FakeUserRepository()
        val draftStore = FakeOnboardingDraftStore()
        val viewModel = viewModel(userRepository = userRepository, draftStore = draftStore)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.CompleteOnboarding)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didComplete).isTrue()
        assertThat(viewModel.uiState.value.isSaving).isFalse()
        assertThat(draftStore.cleared).isTrue()
        assertThat(userRepository.completeOnboardingCallCount).isEqualTo(1)
    }

    @Test
    fun `completion failure surfaces an error and retry re-attempts the same write`() = runTest {
        val userRepository = FakeUserRepository().apply {
            completeOnboardingResult = DomainResult.Failure(DomainError.Network)
        }
        val viewModel = viewModel(userRepository = userRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OnboardingUiAction.CompleteOnboarding)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didComplete).isFalse()
        assertThat(viewModel.uiState.value.completionError).isNotNull()
        assertThat(userRepository.completeOnboardingCallCount).isEqualTo(1)

        userRepository.completeOnboardingResult = DomainResult.Success(Unit)
        viewModel.onAction(OnboardingUiAction.RetryCompleteOnboarding)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didComplete).isTrue()
        assertThat(userRepository.completeOnboardingCallCount).isEqualTo(2)
    }

    @Test
    fun `a saved draft is restored on init`() = runTest {
        val draftStore = FakeOnboardingDraftStore().apply {
            stored = OnboardingProgress(currentStepIndex = OnboardingStep.INTERESTS.index, displayName = "Alex")
        }
        val viewModel = viewModel(draftStore = draftStore)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(OnboardingStep.INTERESTS)
        assertThat(viewModel.uiState.value.displayName).isEqualTo("Alex")
    }
}
