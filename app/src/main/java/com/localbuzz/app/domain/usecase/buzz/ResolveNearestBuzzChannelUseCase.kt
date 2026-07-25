package com.localbuzz.app.domain.usecase.buzz

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzChannel
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.repository.BuzzRepository
import javax.inject.Inject

/**
 * Resolves the nearest existing `buzzChannels` document to a user's
 * discovery location (BUZZ.md §1) — approximate city/area matching, never
 * an exact address. Channels are admin/server-created only; this never
 * fabricates one when none is found nearby.
 */
class ResolveNearestBuzzChannelUseCase @Inject constructor(
    private val buzzRepository: BuzzRepository,
) {
    suspend operator fun invoke(center: GeoLocation, radiusMiles: Double = DEFAULT_RADIUS_MILES): DomainResult<BuzzChannel> {
        val result = buzzRepository.findNearestChannels(center.latitude, center.longitude, radiusMiles, limit = 1)
        return when (result) {
            is DomainResult.Success -> result.value.firstOrNull()
                ?.let { DomainResult.Success(it) }
                ?: DomainResult.Failure(DomainError.NotFound)
            is DomainResult.Failure -> result
        }
    }

    private companion object {
        const val DEFAULT_RADIUS_MILES = 50.0
    }
}
