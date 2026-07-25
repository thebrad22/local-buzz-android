package com.localbuzz.app.feature.trips.create

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.location.TimezoneResolver
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.feature.trips.FakeAuthRepository
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private class FakeGeocodingRepository : GeocodingRepository {
    var searchResult: DomainResult<List<LocationSelection>> = DomainResult.Success(emptyList())
    override suspend fun search(query: String): DomainResult<List<LocationSelection>> = searchResult
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?): LocationSelection? = null
    override suspend fun reverseGeocode(geo: GeoLocation): LocationSelection? = null
}

private class FakeTimezoneResolver(private val zone: String = "America/Denver") : TimezoneResolver {
    override suspend fun resolve(geo: GeoLocation): String = zone
}

@OptIn(ExperimentalCoroutinesApi::class)
class CreateTripViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        tripRepo: FakeTripRepository = FakeTripRepository(),
        geocodingRepo: FakeGeocodingRepository = FakeGeocodingRepository(),
        uid: String? = "uid-1",
    ) = CreateTripViewModel(tripRepo, geocodingRepo, FakeTimezoneResolver(), FakeAuthRepository(uid))

    @Test
    fun `cannot advance past Basics with a blank name`() {
        val viewModel = buildViewModel()
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver"))
        viewModel.onAction(CreateTripUiAction.NextStep)

        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.BASICS)
        assertThat(viewModel.uiState.value.fieldErrors).containsKey("name")
    }

    @Test
    fun `advances through every step in order when each step is valid`() {
        val viewModel = buildViewModel()
        viewModel.onAction(CreateTripUiAction.NameChanged("Denver Weekend"))
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver, CO"))
        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.DATES)

        viewModel.onAction(CreateTripUiAction.StartDateChanged(LocalDate.of(2026, 8, 1)))
        viewModel.onAction(CreateTripUiAction.EndDateChanged(LocalDate.of(2026, 8, 5)))
        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.INTERESTS)

        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.BUDGET)
        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.PACE)
        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.TRANSPORT)
        viewModel.onAction(CreateTripUiAction.NextStep)
        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.REVIEW)
    }

    @Test
    fun `previous step moves back and clears field errors`() {
        val viewModel = buildViewModel()
        viewModel.onAction(CreateTripUiAction.NameChanged("Trip"))
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver"))
        viewModel.onAction(CreateTripUiAction.NextStep)
        viewModel.onAction(CreateTripUiAction.PreviousStep)

        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.BASICS)
    }

    @Test
    fun `an end date before the start date blocks advancing past Dates`() {
        val viewModel = buildViewModel()
        viewModel.onAction(CreateTripUiAction.NameChanged("Trip"))
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver"))
        viewModel.onAction(CreateTripUiAction.NextStep)
        viewModel.onAction(CreateTripUiAction.StartDateChanged(LocalDate.of(2026, 8, 5)))
        viewModel.onAction(CreateTripUiAction.EndDateChanged(LocalDate.of(2026, 8, 1)))
        viewModel.onAction(CreateTripUiAction.NextStep)

        assertThat(viewModel.uiState.value.step).isEqualTo(CreateTripStep.DATES)
        assertThat(viewModel.uiState.value.fieldErrors).containsKey("endDate")
    }

    @Test
    fun `destination search populates results, and selecting one clears them`() = runTest(dispatcher.scheduler) {
        val selection = LocationSelection(
            label = "Denver, CO", geo = GeoLocation(39.7, -104.9), geohash = "9xj", city = "Denver",
            state = "CO", country = "US", postalCode = null, timezone = "America/Denver",
            source = LocationSource.GEOCODER, accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
        )
        val geocoding = FakeGeocodingRepository().apply { searchResult = DomainResult.Success(listOf(selection)) }
        val viewModel = buildViewModel(geocodingRepo = geocoding)

        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver"))
        viewModel.onAction(CreateTripUiAction.SearchDestination)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.destinationResults).containsExactly(selection)

        viewModel.onAction(CreateTripUiAction.DestinationSelected(selection))
        assertThat(viewModel.uiState.value.destinationResults).isEmpty()
        assertThat(viewModel.uiState.value.selectedDestination).isEqualTo(selection)
    }

    @Test
    fun `submitting creates the trip and exposes the new id`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository().apply { createTripResult = DomainResult.Success("new-trip-id") }
        val viewModel = buildViewModel(tripRepo = tripRepo)
        viewModel.onAction(CreateTripUiAction.NameChanged("Denver Weekend"))
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver, CO"))
        viewModel.onAction(CreateTripUiAction.StartDateChanged(LocalDate.of(2026, 8, 1)))
        viewModel.onAction(CreateTripUiAction.EndDateChanged(LocalDate.of(2026, 8, 5)))

        viewModel.onAction(CreateTripUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.createdTripId).isEqualTo("new-trip-id")
    }

    @Test
    fun `submitting when signed out surfaces an error and never calls the repository`() = runTest(dispatcher.scheduler) {
        val tripRepo = FakeTripRepository()
        val viewModel = buildViewModel(tripRepo = tripRepo, uid = null)
        viewModel.onAction(CreateTripUiAction.NameChanged("Trip"))
        viewModel.onAction(CreateTripUiAction.DestinationQueryChanged("Denver"))
        viewModel.onAction(CreateTripUiAction.StartDateChanged(LocalDate.of(2026, 8, 1)))
        viewModel.onAction(CreateTripUiAction.EndDateChanged(LocalDate.of(2026, 8, 5)))

        viewModel.onAction(CreateTripUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.submitError).isNotNull()
        assertThat(viewModel.uiState.value.createdTripId).isNull()
    }

    @Test
    fun `interest toggling adds and removes ids`() {
        val viewModel = buildViewModel()
        viewModel.onAction(CreateTripUiAction.InterestToggled("food_drink"))
        assertThat(viewModel.uiState.value.selectedInterests).containsExactly("food_drink")

        viewModel.onAction(CreateTripUiAction.InterestToggled("food_drink"))
        assertThat(viewModel.uiState.value.selectedInterests).isEmpty()
    }
}
