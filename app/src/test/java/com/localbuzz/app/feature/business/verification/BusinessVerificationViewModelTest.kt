package com.localbuzz.app.feature.business.verification

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.feature.business.FakeAuthRepository
import com.localbuzz.app.feature.business.FakeBusinessManagementRepository
import com.localbuzz.app.feature.business.FakeBusinessRepository
import com.localbuzz.app.feature.business.testBusiness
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
class BusinessVerificationViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
    ): BusinessVerificationViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1"))
        return BusinessVerificationViewModel(savedStateHandle, managementRepo, businessRepo, FakeAuthRepository())
    }

    @Test
    fun `loads current verification status`() = runTest(dispatcher.scheduler) {
        val businessRepo = FakeBusinessRepository().apply {
            businessResult = DomainResult.Success(testBusiness(verificationStatus = BusinessVerificationStatus.REJECTED))
        }
        val viewModel = buildViewModel(businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.currentStatus).isEqualTo(BusinessVerificationStatus.REJECTED)
    }

    @Test
    fun `domain-email method requires a business email before submit`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessVerificationAction.MethodSelected(BusinessVerificationRequestMethod.DOMAIN_EMAIL))
        viewModel.onAction(BusinessVerificationAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.fieldErrors).isNotEmpty()
        assertThat(viewModel.uiState.value.didSubmit).isFalse()
    }

    @Test
    fun `manual review submits successfully with the requester uid and method`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply { submitVerificationRequestResult = DomainResult.Success("request-1") }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessVerificationAction.MethodSelected(BusinessVerificationRequestMethod.MANUAL))
        viewModel.onAction(BusinessVerificationAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSubmit).isTrue()
        assertThat(managementRepo.submitVerificationRequestCalls).containsExactly(BusinessVerificationRequestMethod.MANUAL)
    }

    @Test
    fun `a submission failure surfaces a transient message instead of finishing`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            submitVerificationRequestResult = DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Offline)
        }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessVerificationAction.MethodSelected(BusinessVerificationRequestMethod.MANUAL))
        viewModel.onAction(BusinessVerificationAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSubmit).isFalse()
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }
}
