package com.localbuzz.app.feature.account.editprofile

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.usecase.account.UpdateProfileImageUseCase
import com.localbuzz.app.feature.account.FakeAccountRepository
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakeProfileImageRepository
import com.localbuzz.app.feature.account.FakePublicProfileRepository
import com.localbuzz.app.feature.account.FakeUserRepository
import com.localbuzz.app.feature.account.testPrivateProfile
import com.localbuzz.app.feature.account.testPublicProfile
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
class EditProfileViewModelTest {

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
        authRepository: FakeAuthRepository = FakeAuthRepository(),
        publicProfileRepository: FakePublicProfileRepository = FakePublicProfileRepository(),
        userRepository: FakeUserRepository = FakeUserRepository(),
        accountRepository: FakeAccountRepository = FakeAccountRepository(),
        profileImageRepository: FakeProfileImageRepository = FakeProfileImageRepository(),
    ) = EditProfileViewModel(
        authRepository = authRepository,
        publicProfileRepository = publicProfileRepository,
        userRepository = userRepository,
        accountRepository = accountRepository,
        profileImageRepository = profileImageRepository,
        updateProfileImageUseCase = UpdateProfileImageUseCase(profileImageRepository, publicProfileRepository, accountRepository),
    )

    @Test
    fun `loads existing profile fields including known gender`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(testPrivateProfile(gender = "woman", dateOfBirth = "1990-01-01"))
        }
        val viewModel = buildViewModel(userRepository = userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.displayName).isEqualTo("Jordan")
        assertThat(viewModel.uiState.value.gender).isEqualTo(GenderOption.WOMAN)
        assertThat(viewModel.uiState.value.dateOfBirth).isEqualTo("1990-01-01")
    }

    @Test
    fun `unrecognized gender string loads as custom`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(testPrivateProfile(gender = "genderfluid"))
        }
        val viewModel = buildViewModel(userRepository = userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.gender).isEqualTo(GenderOption.CUSTOM)
        assertThat(viewModel.uiState.value.customGenderText).isEqualTo("genderfluid")
    }

    @Test
    fun `display name over the limit blocks save`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditProfileUiAction.DisplayNameChanged("x".repeat(61)))
        assertThat(viewModel.uiState.value.displayNameError).isNotNull()
        assertThat(viewModel.uiState.value.canSave).isFalse()
    }

    @Test
    fun `save persists public and private fields and marks success`() = runTest(dispatcher.scheduler) {
        val accountRepository = FakeAccountRepository()
        val viewModel = buildViewModel(accountRepository = accountRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditProfileUiAction.DisplayNameChanged("New Name"))
        viewModel.onAction(EditProfileUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.saveSucceeded).isTrue()
        assertThat(viewModel.uiState.value.isSaving).isFalse()
    }

    @Test
    fun `failed save restores the previously loaded state`() = runTest(dispatcher.scheduler) {
        val accountRepository = FakeAccountRepository().apply {
            updatePublicProfileDetailsResult = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(accountRepository = accountRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditProfileUiAction.DisplayNameChanged("Changed"))
        viewModel.onAction(EditProfileUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.displayName).isEqualTo("Jordan")
        assertThat(viewModel.uiState.value.saveSucceeded).isFalse()
    }

    @Test
    fun `removing photo clears state and deletes the old image`() = runTest(dispatcher.scheduler) {
        val publicProfileRepository = FakePublicProfileRepository().apply {
            publicProfileResult = DomainResult.Success(testPublicProfile().copy(photoUrl = "https://example.com/old.jpg"))
        }
        val profileImageRepository = FakeProfileImageRepository()
        val viewModel = buildViewModel(publicProfileRepository = publicProfileRepository, profileImageRepository = profileImageRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.photoUrl).isEqualTo("https://example.com/old.jpg")

        viewModel.onAction(EditProfileUiAction.PhotoRemoved)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.photoUrl).isNull()
        assertThat(profileImageRepository.deletedUrls).contains("https://example.com/old.jpg")
    }

    @Test
    fun `uploading a new photo updates photoUrl on save`() = runTest(dispatcher.scheduler) {
        val profileImageRepository = FakeProfileImageRepository().apply {
            uploadResult = DomainResult.Success("https://example.com/uploaded.jpg")
        }
        val viewModel = buildViewModel(profileImageRepository = profileImageRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditProfileUiAction.PhotoSelected("content://fake/uri"))
        viewModel.onAction(EditProfileUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.photoUrl).isEqualTo("https://example.com/uploaded.jpg")
        assertThat(viewModel.uiState.value.pendingLocalPhotoUri).isNull()
    }
}
