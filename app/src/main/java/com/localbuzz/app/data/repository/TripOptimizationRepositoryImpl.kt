package com.localbuzz.app.data.repository

import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.data.datasource.tripoptimization.OptimizeTripCallableDataSource
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationProposal
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences
import javax.inject.Inject

class TripOptimizationRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val dataSource: OptimizeTripCallableDataSource,
    private val dispatcherProvider: DispatcherProvider,
) : TripOptimizationRepository {

    override suspend fun optimizeTrip(
        tripId: String,
        preferences: TripOptimizationPreferences,
        clientItemsVersion: String?,
    ): DomainResult<GeminiTripOptimizationProposal> = functionsCall(firebaseAvailability, dispatcherProvider) {
        dataSource.optimizeTrip(tripId, preferences, clientItemsVersion)
    }
}
