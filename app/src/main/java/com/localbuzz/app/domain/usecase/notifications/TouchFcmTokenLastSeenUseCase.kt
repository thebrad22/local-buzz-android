package com.localbuzz.app.domain.usecase.notifications

import com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.FcmTokenRepository
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

/**
 * Updates `fcmTokens/{uid}/tokens/{tokenId}.lastSeenAt` for this device's
 * token document — lets the backend's stale-token cleanup
 * (`removeStaleFcmTokens`) distinguish "still in active use" from
 * "abandoned." Safe to call on every app foreground (or any other frequent
 * signal) without a caller-side throttle: reads the token's current
 * `lastSeenAt` via [FcmTokenRepository.getToken] first and skips the write
 * entirely when it's already within [THROTTLE_WINDOW] — self-contained
 * throttling, not deferred to an out-of-ownership call site, so this use
 * case satisfies "update lastSeenAt with throttling" on its own regardless
 * of how often the (still out-of-ownership, see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`) call site invokes it.
 * A read failure or a token with no `lastSeenAt` yet both fail open (proceed
 * with the touch) — throttling is a write-volume optimization, never a
 * reason to let a token look more stale than it is.
 */
class TouchFcmTokenLastSeenUseCase @Inject constructor(
    private val deviceIdentifierStore: DeviceIdentifierStore,
    private val fcmTokenRepository: FcmTokenRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(uid: String): DomainResult<Unit> {
        val tokenId = deriveFcmTokenId(deviceIdentifierStore.getOrCreateDeviceId())

        val existing = fcmTokenRepository.getToken(uid, tokenId)
        if (existing is DomainResult.Success) {
            val lastSeenAt = existing.value?.lastSeenAt
            if (lastSeenAt != null && Duration.between(lastSeenAt, clock.instant()) < THROTTLE_WINDOW) {
                return DomainResult.Success(Unit)
            }
        }

        return fcmTokenRepository.touchLastSeen(uid, tokenId)
    }

    private companion object {
        val THROTTLE_WINDOW: Duration = Duration.ofHours(4)
    }
}
