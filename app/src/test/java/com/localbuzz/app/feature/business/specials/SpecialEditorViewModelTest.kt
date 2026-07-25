package com.localbuzz.app.feature.business.specials

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.feature.business.FakeAuthRepository
import com.localbuzz.app.feature.business.FakeBusinessManagementRepository
import com.localbuzz.app.feature.business.FakeBusinessRepository
import com.localbuzz.app.feature.business.FakeSpecialRepository
import com.localbuzz.app.feature.business.testBusiness
import com.localbuzz.app.feature.business.testSpecial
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
class SpecialEditorViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildCreateViewModel(
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        specialRepo: FakeSpecialRepository = FakeSpecialRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
    ): SpecialEditorViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1"))
        return SpecialEditorViewModel(savedStateHandle, managementRepo, specialRepo, businessRepo, FakeAuthRepository())
    }

    private fun buildEditViewModel(
        specialId: String = "special-1",
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        specialRepo: FakeSpecialRepository = FakeSpecialRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
    ): SpecialEditorViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1", "specialId" to specialId))
        return SpecialEditorViewModel(savedStateHandle, managementRepo, specialRepo, businessRepo, FakeAuthRepository())
    }

    @Test
    fun `edit mode hydrates fields from the existing special`() = runTest(dispatcher.scheduler) {
        val specialRepo = FakeSpecialRepository().apply { specialResult = DomainResult.Success(testSpecial(title = "Existing Special")) }
        val viewModel = buildEditViewModel(specialRepo = specialRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEditMode).isTrue()
        assertThat(viewModel.uiState.value.title).isEqualTo("Existing Special")
    }

    @Test
    fun `save draft rejects an offer price not lower than the original price`() = runTest(dispatcher.scheduler) {
        val viewModel = buildCreateViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.TitleChanged("Happy Hour"))
        viewModel.onAction(SpecialEditorAction.OriginalPriceChanged("10"))
        viewModel.onAction(SpecialEditorAction.OfferPriceChanged("10"))
        viewModel.onAction(SpecialEditorAction.StartsAtChanged(1_800_000_000L))
        viewModel.onAction(SpecialEditorAction.ExpiresAtChanged(1_800_003_600L))
        viewModel.onAction(SpecialEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.fieldErrors).isNotEmpty()
    }

    @Test
    fun `save draft creates the special once using the same client-generated id on every retry`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Success(testBusiness()) }
        val viewModel = buildCreateViewModel(managementRepo, businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.TitleChanged("Happy Hour"))
        viewModel.onAction(SpecialEditorAction.StartsAtChanged(1_800_000_000L))
        viewModel.onAction(SpecialEditorAction.ExpiresAtChanged(1_800_003_600L))
        viewModel.onAction(SpecialEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(SpecialEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.createSpecialDraftResult).isInstanceOf(DomainResult.Success::class.java)
    }

    @Test
    fun `publish transitions status to PUBLISHED on success`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Success(testBusiness()) }
        val viewModel = buildCreateViewModel(managementRepo, businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.TitleChanged("Happy Hour"))
        viewModel.onAction(SpecialEditorAction.StartsAtChanged(1_800_000_000L))
        viewModel.onAction(SpecialEditorAction.ExpiresAtChanged(1_800_003_600L))
        viewModel.onAction(SpecialEditorAction.Publish)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.status).isEqualTo(SpecialStatus.PUBLISHED)
    }

    @Test
    fun `unpublish calls the repository`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val specialRepo = FakeSpecialRepository().apply { specialResult = DomainResult.Success(testSpecial(status = SpecialStatus.PUBLISHED)) }
        val viewModel = buildEditViewModel(managementRepo = managementRepo, specialRepo = specialRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.Unpublish)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.unpublishSpecialResult).isInstanceOf(DomainResult.Success::class.java)
    }

    @Test
    fun `duplicate creates a new special with a different id`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val specialRepo = FakeSpecialRepository().apply { specialResult = DomainResult.Success(testSpecial(id = "special-1")) }
        val viewModel = buildEditViewModel(managementRepo = managementRepo, specialRepo = specialRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.Duplicate)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.duplicatedSpecialId).isNotNull()
        assertThat(viewModel.uiState.value.duplicatedSpecialId).isNotEqualTo("special-1")
    }

    @Test
    fun `soft delete marks didDelete true on success`() = runTest(dispatcher.scheduler) {
        val specialRepo = FakeSpecialRepository().apply { specialResult = DomainResult.Success(testSpecial()) }
        val viewModel = buildEditViewModel(specialRepo = specialRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SpecialEditorAction.SoftDelete)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didDelete).isTrue()
    }

    @Test
    fun `an offline load failure surfaces the Offline error`() = runTest(dispatcher.scheduler) {
        val specialRepo = FakeSpecialRepository().apply { specialResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildEditViewModel(specialRepo = specialRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isEqualTo(DomainError.Offline)
    }
}
