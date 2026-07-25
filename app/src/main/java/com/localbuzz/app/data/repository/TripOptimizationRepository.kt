package com.localbuzz.app.data.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationProposal
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences

/**
 * Deliberately lives in `data/repository/` rather than `domain/repository/`
 * (every other repository interface's home in this codebase, e.g.
 * `TripRepository`) — this chunk's file-ownership boundary grants write
 * access to `data/repository/TripOptimizationRepository*` only, not
 * `domain/repository/`. `GenerateGeminiOptimizationProposalUseCase` imports
 * this directly as a documented, deliberate deviation; see
 * `FEATURE_STATUS.md`.
 */
interface TripOptimizationRepository {
    suspend fun optimizeTrip(
        tripId: String,
        preferences: TripOptimizationPreferences,
        clientItemsVersion: String?,
    ): DomainResult<GeminiTripOptimizationProposal>
}
