package com.localbuzz.app.domain.usecase.trips.optimization

import com.localbuzz.app.data.repository.TripOptimizationRepository
import com.localbuzz.app.domain.error.DomainResult
import javax.inject.Inject

/**
 * Thin pass-through to [TripOptimizationRepository] — kept as its own
 * use-case class (rather than the ViewModel calling the repository
 * directly) only so [ApplyGeminiOptimizationProposalUseCase]'s
 * [ApplyGeminiOptimizationProposalUseCase.computeItemsVersion] has an
 * obvious sibling to sit next to for computing the `clientItemsVersion` a
 * caller should pass in.
 */
class GenerateGeminiOptimizationProposalUseCase @Inject constructor(
    private val repository: TripOptimizationRepository,
) {
    suspend operator fun invoke(
        tripId: String,
        preferences: TripOptimizationPreferences,
        clientItemsVersion: String? = null,
    ): DomainResult<GeminiTripOptimizationProposal> = repository.optimizeTrip(tripId, preferences, clientItemsVersion)
}
