package com.localbuzz.app.domain.usecase.notifications

import com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.FcmTokenRepository
import javax.inject.Inject

/**
 * Updates `fcmTokens/{uid}/tokens/{tokenId}.lastSeenAt` for this device's
 * token document — lets the backend's stale-token cleanup distinguish "still
 * in active use" from "abandoned." Should be called with app-level
 * throttling (e.g. once per app foreground session, at most every few
 * hours) from a call site outside this chunk's ownership (e.g.
 * `MainActivity`/a process-lifecycle observer) — see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
 */
class TouchFcmTokenLastSeenUseCase @Inject constructor(
    private val deviceIdentifierStore: DeviceIdentifierStore,
    private val fcmTokenRepository: FcmTokenRepository,
) {
    suspend operator fun invoke(uid: String): DomainResult<Unit> {
        val tokenId = deriveFcmTokenId(deviceIdentifierStore.getOrCreateDeviceId())
        return fcmTokenRepository.touchLastSeen(uid, tokenId)
    }
}
