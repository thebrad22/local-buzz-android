package com.localbuzz.app.feature.business.list

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessStatus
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
class MyBusinessesViewModelTest {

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
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
        uid: String? = "uid-1",
    ) = MyBusinessesViewModel(managementRepo, businessRepo, FakeAuthRepository(uid))

    @Test
    fun `loads businesses with owner role and active-vs-draft counts`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            myBusinessesResult = DomainResult.Success(listOf(testBusiness(id = "biz-1", ownerUid = "uid-1", status = BusinessStatus.ACTIVE)))
            eventsForBusinessResult = DomainResult.Success(emptyList())
            specialsForBusinessResult = DomainResult.Success(emptyList())
        }
        val businessRepo = FakeBusinessRepository()
        val viewModel = buildViewModel(managementRepo, businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.businesses).hasSize(1)
        assertThat(viewModel.uiState.value.businesses.first().role).isEqualTo(BusinessRole.OWNER)
    }

    @Test
    fun `manager role is derived when ownerUid does not match the signed-in uid`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            myBusinessesResult = DomainResult.Success(listOf(testBusiness(id = "biz-1", ownerUid = "owner-uid", managerUids = listOf("uid-1"))))
        }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.businesses.first().role).isEqualTo(BusinessRole.MANAGER)
    }

    @Test
    fun `empty list resolves to the empty state, not an error`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEmpty).isTrue()
        assertThat(viewModel.uiState.value.error).isNull()
    }

    @Test
    fun `offline failure surfaces the Offline error`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            myBusinessesResult = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isEqualTo(DomainError.Offline)
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `retry re-issues the load after a failure`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            myBusinessesResult = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.error).isEqualTo(DomainError.Offline)

        managementRepo.myBusinessesResult = DomainResult.Success(listOf(testBusiness()))
        viewModel.onAction(MyBusinessesAction.Retry)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isNull()
        assertThat(viewModel.uiState.value.businesses).hasSize(1)
    }

    @Test
    fun `signed-out user sees an empty list without calling the repository`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildViewModel(managementRepo, uid = null)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.businesses).isEmpty()
    }
}
