package com.localbuzz.app.feature.business.register

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.feature.business.FakeAuthRepository
import com.localbuzz.app.feature.business.FakeBusinessManagementRepository
import com.localbuzz.app.feature.business.FakeBusinessRegistrationPointerStore
import com.localbuzz.app.feature.business.FakeBusinessRepository
import com.localbuzz.app.feature.business.FakeGeocodingRepository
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
class RegisterBusinessViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
        pointerStore: FakeBusinessRegistrationPointerStore = FakeBusinessRegistrationPointerStore(),
        geocodingRepo: FakeGeocodingRepository = FakeGeocodingRepository(),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = RegisterBusinessViewModel(savedStateHandle, managementRepo, businessRepo, geocodingRepo, FakeAuthRepository(), pointerStore)

    @Test
    fun `identity step requires name, category, and description`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_IDENTITY)
        assertThat(viewModel.uiState.value.stepErrors).isNotEmpty()
    }

    @Test
    fun `completing the identity step creates the draft business and advances to contact`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply { registerBusinessResult = DomainResult.Success("new-biz-id") }
        val pointerStore = FakeBusinessRegistrationPointerStore()
        val viewModel = buildViewModel(managementRepo, pointerStore = pointerStore)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.NameChanged("Joe's Diner"))
        viewModel.onAction(RegisterBusinessAction.CategorySelected(BusinessCategory.FOOD))
        viewModel.onAction(RegisterBusinessAction.DescriptionChanged("Great food."))
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_CONTACT)
        assertThat(viewModel.uiState.value.businessId).isEqualTo("new-biz-id")
        assertThat(pointerStore.stored?.businessId).isEqualTo("new-biz-id")
        assertThat(pointerStore.stored?.step).isEqualTo(RegisterBusinessUiState.STEP_CONTACT)
    }

    @Test
    fun `location step resolves geocoding and advances to hours`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply { registerBusinessResult = DomainResult.Success("biz-1") }
        val geocodingRepo = FakeGeocodingRepository().apply {
            resolveManualResult = LocationSelection(
                label = "Denver, CO", geo = com.localbuzz.app.domain.model.GeoLocation(39.7, -104.9), geohash = "9xj",
                city = "Denver", state = "CO", country = "US", postalCode = "80202", timezone = "America/Denver",
                source = LocationSource.MANUAL, accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
            )
        }
        val viewModel = buildViewModel(managementRepo, geocodingRepo = geocodingRepo)
        dispatcher.scheduler.advanceUntilIdle()

        // Fast-forward through identity + contact first.
        viewModel.onAction(RegisterBusinessAction.NameChanged("Joe's Diner"))
        viewModel.onAction(RegisterBusinessAction.CategorySelected(BusinessCategory.FOOD))
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.AddressLine1Changed("123 Main St"))
        viewModel.onAction(RegisterBusinessAction.CityChanged("Denver"))
        viewModel.onAction(RegisterBusinessAction.StateChanged("CO"))
        viewModel.onAction(RegisterBusinessAction.PostalCodeChanged("80202"))
        viewModel.onAction(RegisterBusinessAction.CountryChanged("US"))
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_HOURS)
        assertThat(viewModel.uiState.value.timezone).isEqualTo("America/Denver")
        assertThat(viewModel.uiState.value.geohash).isEqualTo("9xj")
    }

    @Test
    fun `hours step rejects an open day with no intervals`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel(FakeBusinessManagementRepository().apply { registerBusinessResult = DomainResult.Success("biz-1") })
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(RegisterBusinessAction.ToggleDayClosed("monday"))

        // Jump straight to the Hours step for this test via EditStep.
        viewModel.onAction(RegisterBusinessAction.EditStep(RegisterBusinessUiState.STEP_HOURS))
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.stepErrors).isNotEmpty()
        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_HOURS)
    }

    @Test
    fun `resuming a draft hydrates fields from the existing business and last saved step`() = runTest(dispatcher.scheduler) {
        val pointerStore = FakeBusinessRegistrationPointerStore().apply {
            stored = BusinessRegistrationPointer("biz-1", RegisterBusinessUiState.STEP_CONTACT)
        }
        val businessRepo = FakeBusinessRepository().apply {
            businessResult = DomainResult.Success(testBusiness(id = "biz-1", name = "Resumed Biz"))
        }
        val viewModel = buildViewModel(businessRepo = businessRepo, pointerStore = pointerStore)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoadingDraft).isFalse()
        assertThat(viewModel.uiState.value.businessId).isEqualTo("biz-1")
        assertThat(viewModel.uiState.value.name).isEqualTo("Resumed Biz")
        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_CONTACT)
    }

    @Test
    fun `save draft and exit persists the pointer and marks the flow finished`() = runTest(dispatcher.scheduler) {
        val pointerStore = FakeBusinessRegistrationPointerStore().apply {
            stored = BusinessRegistrationPointer("biz-1", RegisterBusinessUiState.STEP_REVIEW)
        }
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Success(testBusiness(id = "biz-1")) }
        val viewModel = buildViewModel(businessRepo = businessRepo, pointerStore = pointerStore)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.SaveDraftAndExit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSubmit).isTrue()
        assertThat(pointerStore.stored).isNotNull() // draft kept for later resumption
    }

    @Test
    fun `submit clears the pointer and marks the flow finished`() = runTest(dispatcher.scheduler) {
        val pointerStore = FakeBusinessRegistrationPointerStore().apply {
            stored = BusinessRegistrationPointer("biz-1", RegisterBusinessUiState.STEP_REVIEW)
        }
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Success(testBusiness(id = "biz-1")) }
        val viewModel = buildViewModel(businessRepo = businessRepo, pointerStore = pointerStore)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSubmit).isTrue()
        assertThat(pointerStore.stored).isNull()
    }

    @Test
    fun `a save failure surfaces a transient message and does not advance`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply {
            registerBusinessResult = DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Offline)
        }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(RegisterBusinessAction.NameChanged("Joe's Diner"))
        viewModel.onAction(RegisterBusinessAction.CategorySelected(BusinessCategory.FOOD))
        viewModel.onAction(RegisterBusinessAction.NextStep)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.step).isEqualTo(RegisterBusinessUiState.STEP_IDENTITY)
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `a claimed business-discovery candidate prefills the wizard's fields`() = runTest(dispatcher.scheduler) {
        val savedStateHandle = SavedStateHandle(
            mapOf(
                "prefillName" to "Main Street Cafe",
                "prefillCategory" to "food",
                "prefillDescription" to "A neighborhood cafe.",
                "prefillPhone" to "555-0100",
                "prefillAddressLine1" to "123 Main St, Denver, CO",
                "prefillLatitude" to 39.7392,
                "prefillLongitude" to -104.9903,
            ),
        )
        val viewModel = buildViewModel(savedStateHandle = savedStateHandle)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.name).isEqualTo("Main Street Cafe")
        assertThat(state.category).isEqualTo(BusinessCategory.FOOD)
        assertThat(state.description).isEqualTo("A neighborhood cafe.")
        assertThat(state.phone).isEqualTo("555-0100")
        assertThat(state.addressLine1).isEqualTo("123 Main St, Denver, CO")
        assertThat(state.geo).isEqualTo(GeoLocation(39.7392, -104.9903))
    }

    @Test
    fun `no prefill leaves the wizard's fields blank`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.name).isEmpty()
        assertThat(viewModel.uiState.value.category).isNull()
    }
}
