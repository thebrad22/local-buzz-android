package com.localbuzz.app.domain.usecase.notifications

import com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.FcmTokenRepository
import javax.inject.Inject

/**
 * Deletes this device's `fcmTokens/{uid}/tokens/{tokenId}` document — should
 * be called from `core.auth.SessionCoordinator.signOut()` (off-limits to
 * this chunk) with the *pre*-sign-out uid, before `AuthRepository.signOut()`
 * clears the session, mirroring the ordering `SessionCoordinator` already
 * uses for `onboardingDraftStore.clear(uid)`. See
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md` for the exact diff.
 */
class RemoveFcmTokenUseCase @Inject constructor(
    private val deviceIdentifierStore: DeviceIdentifierStore,
    private val fcmTokenRepository: FcmTokenRepository,
) {
    suspend operator fun invoke(uid: String): DomainResult<Unit> {
        val tokenId = deriveFcmTokenId(deviceIdentifierStore.getOrCreateDeviceId())
        return fcmTokenRepository.deleteToken(uid, tokenId)
    }
}
